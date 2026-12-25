package net.milchmann77.milifi.compat.ir;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import cam72cam.immersiverailroading.entity.EntityCoupleableRollingStock;
import cam72cam.immersiverailroading.entity.EntityMoveableRollingStock;
import cam72cam.immersiverailroading.entity.EntityRollingStock;
import cam72cam.immersiverailroading.entity.Locomotive;
import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import cam72cam.immersiverailroading.entity.physics.Simulation;
import cam72cam.immersiverailroading.physics.MovementTrack;
import cam72cam.immersiverailroading.library.SwitchState;
import cam72cam.immersiverailroading.library.TrackItems;
import cam72cam.immersiverailroading.registry.EntityRollingStockDefinition;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.thirdparty.trackapi.ITrack;
import cam72cam.immersiverailroading.tile.TileRailBase;
import cam72cam.immersiverailroading.util.Speed;
import cam72cam.immersiverailroading.util.VecUtil;
import cam72cam.mod.entity.CustomEntity;
import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.ModdedEntity;
import cam72cam.mod.entity.SeatEntity;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.CurveRadius;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

/**
 * Entgleisungen fuer Immersive Railroading (1.10).
 *
 * Faehrt ein Wagen schneller durch einen Bogen als die Hoechstgeschwindigkeit, die das
 * Gleisbogenmessgeraet empfiehlt (v = sqrt(a * r), a = trackGaugeLateralAcceleration, r = Radius
 * unter einem seiner Drehgestelle), plus irDerailTolerancePercent, entgleist er:
 * - Er verlaesst den Zug (Kupplungen weg) und rutscht in Fahrtrichtung weiter und nach aussen
 *   aus dem Bogen, so weit die Reibung ihn traegt (v^2 / (2 mu g), hoechstens MAX_SLIDE) und kein
 *   Block im Weg ist. Dabei kippt er nach aussen auf die Seite und bleibt als Wrack liegen.
 * - Das Wrack ist weiter der Wagen von Immersive Railroading: Schleichen und Schlagen hebt ihn
 *   auf wie jeden Wagen. IR rechnet ihn nicht mehr (Simulation.withoutWrecks), er faehrt nicht.
 * - Explosion je nach Tempo (irDerailExplosion..., Blockschaden abschaltbar); andere Wagen und die
 *   eigenen Fahrgaeste trifft sie nie. Die fliegen heraus und nehmen nur den Schaden aus
 *   irDerailPassengerDamage. Der Rest des Zuges bekommt eine Zwangsbremsung wie bei einer Zugtrennung.
 *
 * Gleisende (seit 17.12.2026, irDerailTrackEnd): Kommt ein Drehgestell nicht weiter, haelt Immersive Railroading
 * den Wagen einfach an (SimulationState.next: Lage unveraendert, Tempo 0). Steht ein Wagen so ploetzlich, der bei
 * der letzten Pruefung noch mindestens irDerailTrackEndSpeed fuhr, und geht das Gleis vor seinem vorderen
 * Drehgestell wirklich nicht weiter (IRs eigene Suche, MovementTrack.findTrack/getNextPosition, im geladenen
 * Gebiet), rollt er ueber das Ende hinaus und entgleist - geradeaus, nur wenig zur Seite. Ein fester Block gleich
 * vor dem Wagen (Prellbock, Wand) haelt ihn bis irDerailBufferStopSpeed auf.
 *
 * Das Wrack steht in den Forge-Daten der Entity (TAG, uebersteht Neustart und Dimensionswechsel)
 * und geht ueber DerailNetwork an die Clients, die es sehen. Server und Client stellen es jeden
 * Tick selbst hin (pose), der Client kippt das Modell beim Zeichnen (DerailClient).
 *
 * Haken aus core/IrDerailTransformer: tick (Ende von EntityMoveableRollingStock.onTick),
 * withoutWrecks (Simulation), DerailClient.transform (StockModel).
 */
public final class DerailTrains {

    static final String TAG = "milifiWreck";
    /** Name des Schadens; die Todesmeldung steht unter death.attack.milifi.derail. */
    static final String DAMAGE = "milifi.derail";
    /** So oft wird ein fahrender Wagen geprueft. */
    static final int CHECK_TICKS = 2;
    /** Langsamer prueft niemand. */
    static final double MIN_KMH = 5;
    /** Reibung beim Rutschen neben dem Gleis. */
    static final double MU = 0.5;
    static final double G = 9.81;
    /** So weit rutscht ein Wrack hoechstens (Bloecke). */
    static final double MAX_SLIDE = 16;
    /** So weit darf ein Drehgestell neben der Kurve liegen, damit sie fuer es zaehlt. */
    static final double ON_CURVE = 1.5;
    /** So weit hoeren Spieler die Meldung. */
    static final double ANNOUNCE = 128;
    /** Entgleist ein ganzer Zug Wagen fuer Wagen, kommt hoechstens alle so viele Ticks eine Meldung. */
    static final long ANNOUNCE_TICKS = 40;
    /** Darunter gilt ein Wagen als stehend (km/h). */
    static final double STOPPED_KMH = 0.5;
    /**
     * So probiert es am Gleisende, ob das Gleis weitergeht: END_STEPS Schritte von END_PROBE Bloecken (bis 2 voraus);
     * weniger Weg als END_STUCK heisst: kommt nicht weiter.
     */
    static final double END_PROBE = 0.5;
    static final int END_STEPS = 4;
    static final double END_STUCK = 0.1;
    /** Prellbock: ab so weit hinter dem Drehgestell (Bloecke) zaehlt ein fester Block (der Wagen ragt darueber). */
    static final double BUFFER_BEHIND = 2;
    /** So weit hinter dem Ende muss alles geladen sein (an einer Grenze haelt IR an, ohne dass das Gleis endet). */
    static final int END_LOADED = 3;
    /** Am Gleisende rutscht das Wrack nur so viel zur Seite wie im Bogen mal diesem Anteil. */
    static final double END_SIDE = 0.3;
    /** Prellbock: so weit vor der Wagenspitze (Bloecke) zaehlt ein fester Block noch. */
    static final double BUFFER_AHEAD = 1.5;

    /** Wie ein Wrack vom Gleis rutscht und liegen bleibt - Server und Client rechnen damit gleich. */
    public static final class Wreck {
        final double x0, y0, z0, x1, y1, z1;
        final float yaw0, yaw1;
        /** Endlage: so weit (Grad) um die Laengsachse gekippt, zur Seite (outX, outZ) hin. */
        final float roll;
        final float outX, outZ;
        /** Weltzeit, zu der er entgleist ist, und wie lange er rutscht (Ticks). */
        final long start;
        final int duration;

        Wreck(double x0, double y0, double z0, double x1, double y1, double z1, float yaw0, float yaw1, float roll,
              float outX, float outZ, long start, int duration) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.yaw0 = yaw0;
            this.yaw1 = yaw1;
            this.roll = roll;
            this.outX = outX;
            this.outZ = outZ;
            this.start = start;
            this.duration = duration;
        }

        /** 0..1, wie weit er schon gerutscht ist (wird langsamer). */
        double progress(double time) {
            if (duration <= 0) {
                return 1;
            }
            double p = Math.max(0, Math.min(1, (time - start) / duration));
            return 1 - (1 - p) * (1 - p);
        }

        /** Gekippt ist er schneller, als er ausrutscht. */
        double tilt(double progress) {
            return roll * Math.min(1, progress * 1.6);
        }

        double x(double p) {
            return x0 + (x1 - x0) * p;
        }

        double y(double p) {
            return y0 + (y1 - y0) * p;
        }

        double z(double p) {
            return z0 + (z1 - z0) * p;
        }

        float yaw(double p) {
            return (float) (yaw0 + (yaw1 - yaw0) * p);
        }

        boolean settled(double time) {
            return time >= start + duration;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setDouble("x0", x0);
            tag.setDouble("y0", y0);
            tag.setDouble("z0", z0);
            tag.setDouble("x1", x1);
            tag.setDouble("y1", y1);
            tag.setDouble("z1", z1);
            tag.setFloat("yaw0", yaw0);
            tag.setFloat("yaw1", yaw1);
            tag.setFloat("roll", roll);
            tag.setFloat("outX", outX);
            tag.setFloat("outZ", outZ);
            tag.setLong("start", start);
            tag.setInteger("duration", duration);
            return tag;
        }

        static Wreck read(NBTTagCompound tag) {
            if (!tag.hasKey("x1")) {
                return null;
            }
            return new Wreck(tag.getDouble("x0"), tag.getDouble("y0"), tag.getDouble("z0"), tag.getDouble("x1"),
                    tag.getDouble("y1"), tag.getDouble("z1"), tag.getFloat("yaw0"), tag.getFloat("yaw1"),
                    tag.getFloat("roll"), tag.getFloat("outX"), tag.getFloat("outZ"), tag.getLong("start"),
                    tag.getInteger("duration"));
        }

        void write(ByteBuf buf) {
            buf.writeDouble(x0);
            buf.writeDouble(y0);
            buf.writeDouble(z0);
            buf.writeDouble(x1);
            buf.writeDouble(y1);
            buf.writeDouble(z1);
            buf.writeFloat(yaw0);
            buf.writeFloat(yaw1);
            buf.writeFloat(roll);
            buf.writeFloat(outX);
            buf.writeFloat(outZ);
            buf.writeLong(start);
            buf.writeInt(duration);
        }

        static Wreck read(ByteBuf buf) {
            return new Wreck(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readLong(), buf.readInt());
        }
    }

    /** Ein Bogen unter einem Drehgestell: Radius dort, Richtung zum Mittelpunkt und Richtung der Kurve. */
    static final class Bend {
        final double radius;
        final double inX, inZ;

        Bend(double radius, double inX, double inZ) {
            this.radius = radius;
            this.inX = inX;
            this.inZ = inZ;
        }
    }

    private static final Map<EntityMoveableRollingStock, Wreck> SERVER = new WeakHashMap<EntityMoveableRollingStock, Wreck>();
    private static final Set<EntityMoveableRollingStock> LOOKED =
            Collections.newSetFromMap(new WeakHashMap<EntityMoveableRollingStock, Boolean>());
    /** Wracks, die der Server gemeldet hat, je Entity-Nummer (nur auf dem Client gefuellt). */
    public static final Map<Integer, Wreck> CLIENT = new ConcurrentHashMap<Integer, Wreck>();
    /** Laeuft gerade eine Explosion einer Entgleisung (ExplosionEvent.Detonate)? */
    private static boolean exploding;
    /** Wen diese Explosion verschont: die eben hinausgeworfenen Fahrgaeste. */
    private static List<net.minecraft.entity.Entity> spared = Collections.emptyList();
    private static final Map<net.minecraft.world.World, Long> LAST_ANNOUNCE = new WeakHashMap<net.minecraft.world.World, Long>();
    /** Je Wagen, was er bei der letzten Pruefung fuhr: {km/h mit Vorzeichen, Weltzeit} - fuers Gleisende. */
    private static final Map<EntityMoveableRollingStock, double[]> LAST =
            new WeakHashMap<EntityMoveableRollingStock, double[]>();
    private static Method clearPositionCache;
    private static boolean noClearPositionCache;

    private DerailTrains() {
    }

    // ------------------------------------------------------------------
    // Haken
    // ------------------------------------------------------------------

    /** Ende von EntityMoveableRollingStock.onTick (Server und Client). */
    public static void tick(EntityMoveableRollingStock stock) {
        try {
            World world = stock.getWorld();
            if (world == null) {
                return;
            }
            Wreck wreck = world.isClient ? CLIENT.get(stock.getId()) : serverWreck(stock);
            if (wreck != null) {
                pose(stock, wreck, world.internal.getTotalWorldTime());
                return;
            }
            if (world.isClient || !Milchmann77ConfigHandler.irDerail) {
                return;
            }
            if ((stock.getTickCount() + stock.getId()) % CHECK_TICKS != 0) {
                return;
            }
            check(stock);
        } catch (RuntimeException e) {
            TickGuard.fail("Entgleisung", e);
        }
    }

    /** Simulation.simulateTick: Wracks rechnet Immersive Railroading nicht. */
    public static List<EntityCoupleableRollingStock> withoutWrecks(List<EntityCoupleableRollingStock> loaded) {
        if (loaded == null || loaded.isEmpty()) {
            return loaded;
        }
        try {
            List<EntityCoupleableRollingStock> kept = null;
            int i = 0;
            for (EntityCoupleableRollingStock stock : loaded) {
                if (serverWreck(stock) != null) {
                    if (kept == null) {
                        kept = new ArrayList<EntityCoupleableRollingStock>(loaded.subList(0, i));
                    }
                } else if (kept != null) {
                    kept.add(stock);
                }
                i++;
            }
            return kept == null ? loaded : kept;
        } catch (RuntimeException e) {
            TickGuard.fail("Entgleisung", e);
            return loaded;
        }
    }

    /** Ist dieser Wagen ein Wrack? */
    public static boolean isWreck(EntityMoveableRollingStock stock) {
        World world = stock.getWorld();
        if (world == null) {
            return false;
        }
        return (world.isClient ? CLIENT.get(stock.getId()) : serverWreck(stock)) != null;
    }

    /** Das Wrack aus der Liste oder aus den Daten der Entity (nach dem Laden, nach einem Portal). */
    static Wreck serverWreck(EntityMoveableRollingStock stock) {
        Wreck wreck = SERVER.get(stock);
        if (wreck != null || LOOKED.contains(stock)) {
            return wreck;
        }
        LOOKED.add(stock);
        if (stock.internal != null) {
            NBTTagCompound data = stock.internal.getEntityData();
            if (data.hasKey(TAG, 10)) {
                wreck = Wreck.read(data.getCompoundTag(TAG));
                if (wreck != null) {
                    SERVER.put(stock, wreck);
                }
            }
        }
        return wreck;
    }

    // ------------------------------------------------------------------
    // Pruefen
    // ------------------------------------------------------------------

    static void check(EntityMoveableRollingStock stock) {
        double signed = stock.getCurrentSpeed().metric();
        double kmh = Math.abs(signed);
        if (trackEnd(stock, signed)) {
            return;
        }
        if (kmh < MIN_KMH) {
            return;
        }
        Bend bend = sharpestBend(stock);
        if (bend == null) {
            return;
        }
        double limit = limit(bend.radius);
        double v = kmh / 3.6;
        if (v > limit) {
            derail(stock, bend, v, limit);
        }
    }

    /** Ab dieser Geschwindigkeit (m/s) entgleist ein Wagen in einem Bogen mit diesem Radius. */
    static double limit(double radius) {
        return CurveRadius.speed(radius, Milchmann77ConfigHandler.trackGaugeLateralAcceleration)
                * (1 + Math.max(0, Milchmann77ConfigHandler.irDerailTolerancePercent) / 100.0);
    }

    // ------------------------------------------------------------------
    // Gleisende
    // ------------------------------------------------------------------

    /** Das Ende des Gleises vor einem Wagen: vorderes Drehgestell, Fahrtrichtung (waagerecht, Laenge 1). */
    static final class End {
        final Vec3d bogie;
        final double dirX, dirZ;
        /** Ein fester Block gleich vor dem Wagen (Prellbock, Wand). */
        final boolean buffer;

        End(Vec3d bogie, double dirX, double dirZ, boolean buffer) {
            this.bogie = bogie;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.buffer = buffer;
        }
    }

    /**
     * Haelt das Gleisende den Wagen gerade an (signed: km/h jetzt, mit Vorzeichen)? Dann entgleist er (true). Merkt
     * sich bei jeder Pruefung das Tempo.
     */
    static boolean trackEnd(EntityMoveableRollingStock stock, double signed) {
        long now = stock.getWorld().internal.getTotalWorldTime();
        double[] last = LAST.get(stock);
        if (last == null) {
            last = new double[2];
            LAST.put(stock, last);
        }
        double was = stoppedFrom(last, signed, now, Milchmann77ConfigHandler.irDerailTrackEndSpeed);
        last[0] = signed;
        last[1] = now;
        if (!Milchmann77ConfigHandler.irDerailTrackEnd || was == 0) {
            return false;
        }
        End end = endAhead(stock, was < 0 ? -1 : 1);
        if (end == null || end.buffer && Math.abs(was) <= Milchmann77ConfigHandler.irDerailBufferStopSpeed) {
            return false;
        }
        derailAtEnd(stock, end, Math.abs(was) / 3.6);
        return true;
    }

    /**
     * Ploetzlich stehen geblieben? Das Tempo (km/h mit Vorzeichen) der letzten Pruefung (last: {km/h, Weltzeit}), wenn
     * er damals mindestens minKmh fuhr, jetzt (signed) steht und dazwischen nur eine Pruefung lag; sonst 0. Bremsen
     * geht nie so schnell - so haelt nur Immersive Railroading einen Wagen an, der nicht weiterkommt.
     */
    static double stoppedFrom(double[] last, double signed, long now, double minKmh) {
        double was = last[0];
        long then = (long) last[1];
        if (Math.abs(signed) >= STOPPED_KMH || Math.abs(was) < Math.max(STOPPED_KMH, minKmh)) {
            return 0;
        }
        return now < then || now - then > 2 * CHECK_TICKS ? 0 : was;
    }

    /** Das Gleisende vor dem Wagen in Fahrtrichtung sign (1 vorwaerts, -1 rueckwaerts); null, wenn es weitergeht. */
    static End endAhead(EntityMoveableRollingStock stock, int sign) {
        EntityRollingStockDefinition def = stock.getDefinition();
        if (def == null) {
            return null;
        }
        float yaw = stock.getRotationYaw();
        float offset = sign > 0 ? def.getBogeyFront(stock.gauge) : def.getBogeyRear(stock.gauge);
        Vec3d bogie = stock.getPosition().add(VecUtil.fromWrongYaw(offset, yaw));
        double front = Math.max(0, def.getLength(stock.gauge) / 2 - Math.abs(offset));
        return endAhead(stock.getWorld(), bogie, yaw, sign, stock.gauge.value(), front);
    }

    /**
     * Endet das Gleis am Drehgestell bogie (Wagen mit Blickrichtung yaw, Fahrtrichtung sign)? Gefragt wie Immersive
     * Railroading einen Wagen bewegt (SimulationState.moveAlongTrack): Findet MovementTrack.findTrack am Drehgestell
     * kein Gleis mehr, bleibt er stehen - das tut es bis etwa 1,25 Bloecke hinter dem letzten Gleisblock. Deshalb von
     * bogie aus in Schritten bis 2 Bloecke voraus: kein Gleis oder kein Weiterkommen heisst Ende. Hinter dem Ende muss
     * alles geladen sein. front: so weit ragt der Wagen vor das Drehgestell.
     */
    static End endAhead(World world, Vec3d bogie, float yaw, int sign, double gauge, double front) {
        Vec3d ahead = VecUtil.fromWrongYaw(sign, yaw);
        double len = Math.sqrt(ahead.x * ahead.x + ahead.z * ahead.z);
        if (len < 1e-6) {
            return null;
        }
        double dx = ahead.x / len;
        double dz = ahead.z / len;
        for (int d = 1; d <= END_LOADED; d++) {
            if (!world.isBlockLoaded(new Vec3i(bogie.x + dx * d, bogie.y, bogie.z + dz * d))) {
                return null;
            }
        }
        Vec3d at = bogie;
        for (int i = 0; ; i++) {
            ITrack track = MovementTrack.findTrack(world, at, yaw, gauge);
            if (track == null) {
                break;
            }
            if (i == END_STEPS) {
                return null;
            }
            Vec3d next = track.getNextPosition(at, new Vec3d(dx * END_PROBE, 0, dz * END_PROBE));
            if (next == null || next.distanceTo(at) < END_STUCK) {
                break;
            }
            at = next;
        }
        return new End(bogie, dx, dz, solidAhead(world.internal, bogie, dx, dz, front + BUFFER_AHEAD));
    }

    /**
     * Steht vor dem Wagen auf Puffer-Hoehe ein fester Block, der kein Gleis ist - von BUFFER_BEHIND hinter dem
     * Drehgestell (dort ragt der Wagen schon darueber) bis reach davor?
     */
    static boolean solidAhead(net.minecraft.world.World mc, Vec3d bogie, double dx, double dz, double reach) {
        for (double d = -BUFFER_BEHIND; d <= reach + 1e-9; d += 0.5) {
            for (double up = 0.5; up <= 1.5; up += 1.0) {
                BlockPos p = new BlockPos(bogie.x + dx * d, bogie.y + up, bogie.z + dz * d);
                if (!mc.isBlockLoaded(p)) {
                    continue;
                }
                IBlockState state = mc.getBlockState(p);
                if (!CatenaryGrid.isRail(state.getBlock()) && state.getMaterial().blocksMovement()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ueber das Gleisende hinaus (oder auf den Prellbock): entgleist geradeaus, nur wenig zur Seite. */
    static void derailAtEnd(EntityMoveableRollingStock stock, End end, double v) {
        // zur Seite: links oder rechts, je Wagen immer gleich
        double side = frac(stock.getUUID().getMostSignificantBits() >>> 7) < 0.5 ? -1 : 1;
        Bend bend = new Bend(Double.POSITIVE_INFINITY, end.dirZ * side, -end.dirX * side);
        String kmh = Long.toString(Math.round(v * 3.6));
        TextComponentTranslation message = end.buffer
                ? new TextComponentTranslation("milifi.derail.message.buffer", name(stock), kmh,
                        Integer.toString(Milchmann77ConfigHandler.irDerailBufferStopSpeed))
                : new TextComponentTranslation("milifi.derail.message.end", name(stock), kmh);
        derail(stock, end.dirX, end.dirZ, bend, END_SIDE, v, message);
    }

    /** Der engere Bogen unter den beiden Drehgestellen; null auf geradem Gleis. */
    static Bend sharpestBend(EntityMoveableRollingStock stock) {
        EntityRollingStockDefinition def = stock.getDefinition();
        if (def == null) {
            return null;
        }
        World world = stock.getWorld();
        Vec3d center = stock.getPosition();
        float yaw = stock.getRotationYaw();
        Bend best = null;
        for (float offset : new float[] {def.getBogeyFront(stock.gauge), def.getBogeyRear(stock.gauge)}) {
            Bend bend = bendAt(world, center.add(VecUtil.fromWrongYaw(offset, yaw)));
            if (bend != null && (best == null || bend.radius < best.radius)) {
                best = bend;
            }
        }
        return best;
    }

    /** Der Bogen an dieser Stelle (ein Drehgestell); null ohne Bogen. */
    static Bend bendAt(World world, Vec3d at) {
        int x = (int) Math.floor(at.x);
        int y = (int) Math.floor(at.y);
        int z = (int) Math.floor(at.z);
        for (int dy = 0; dy >= -1; dy--) {
            Vec3i pos = new Vec3i(x, y + dy, z);
            if (!world.isBlockLoaded(pos)) {
                continue;
            }
            TileRailBase base = world.getBlockEntity(pos, TileRailBase.class);
            if (base == null) {
                continue;
            }
            TrackGeometry.Piece piece = activeCurve(world, base, at.x, at.z);
            if (piece == null) {
                return null;
            }
            double t = piece.curve.closest(at.x, at.z);
            if (piece.curve.distance(t, at.x, at.z) > ON_CURVE) {
                return null;
            }
            double r = piece.curve.radius(t);
            if (Double.isInfinite(r) || Double.isNaN(r)) {
                return null;
            }
            double[] in = piece.curve.inward(t);
            return new Bend(r, in[0], in[1]);
        }
        return null;
    }

    /**
     * Die Kurve, die ein Zug ueber diesem Gleisblock faehrt (bei (x, z)); null auf geradem Gleis und an
     * einer Weiche, die auf geradeaus steht.
     */
    static TrackGeometry.Piece activeCurve(World world, TileRailBase base, double x, double z) {
        TileRail seg = TrackGeometry.own(base);
        if (seg == null || seg.info == null) {
            return null;
        }
        TrackItems type = seg.info.settings.type;
        if (type == TrackItems.SWITCH) {
            if (seg.info.switchState != SwitchState.TURN) {
                return null;
            }
            // der Abzweig mit seinen eigenen Hauptbloecken - aus der gekuerzten Info der Weiche waere er zu eng
            return TrackGeometry.nearest(TrackGeometry.divergingPieces(world, seg), x, z);
        }
        if (type != TrackItems.TURN && type != TrackItems.CUSTOM) {
            return null;
        }
        // Abzweig einer Weiche (auch ein weiteres Stueck eines langen): zaehlt nur, wenn sie auf Abzweig steht
        TileRail sw = TrackGeometry.switchOf(world, seg);
        if (sw != null && sw.info.switchState != SwitchState.TURN) {
            return null;
        }
        return TrackGeometry.piece(world, seg);
    }

    // ------------------------------------------------------------------
    // Entgleisen
    // ------------------------------------------------------------------

    static void derail(EntityMoveableRollingStock stock, Bend bend, double v, double limit) {
        // Fahrtrichtung: wohin er sich zuletzt bewegt hat, sonst nach Blickrichtung und Vorzeichen
        Vec3d vel = stock.getVelocity();
        double dx = vel == null ? 0 : vel.x;
        double dz = vel == null ? 0 : vel.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len > 1e-4) {
            dx /= len;
            dz /= len;
        } else {
            Vec3d forward = VecUtil.fromWrongYaw(1, stock.getRotationYaw());
            double sign = stock.getCurrentSpeed().metric() < 0 ? -1 : 1;
            dx = forward.x * sign;
            dz = forward.z * sign;
        }
        TextComponentTranslation message = new TextComponentTranslation("milifi.derail.message", name(stock),
                Long.toString(Math.round(v * 3.6)), Long.toString(Math.round(bend.radius)),
                Long.toString(Math.round(limit * 3.6)));
        derail(stock, dx, dz, bend, 1, v, message);
    }

    /** Entgleisen in Fahrtrichtung (dx, dz), zur Seite side mal so weit wie im Bogen; message an alle in der Naehe. */
    static void derail(EntityMoveableRollingStock stock, double dx, double dz, Bend bend, double side, double v,
            TextComponentTranslation message) {
        World world = stock.getWorld();
        net.minecraft.world.World mc = world.internal;
        Vec3d pos = stock.getPosition();
        float yaw = stock.getRotationYaw();
        double kmh = v * 3.6;
        EntityRollingStockDefinition def = stock.getDefinition();
        Wreck wreck = plan(mc, pos, yaw, dx, dz, bend, v, def.getWidth(stock.gauge) / 2, stock.gauge.scale(), side,
                stock.getUUID(), mc.getTotalWorldTime());

        // 1. aus dem Zug: Kupplungen auf beiden Seiten weg
        List<EntityCoupleableRollingStock> train = new ArrayList<EntityCoupleableRollingStock>();
        if (stock instanceof EntityCoupleableRollingStock) {
            EntityCoupleableRollingStock self = (EntityCoupleableRollingStock) stock;
            for (EntityCoupleableRollingStock other : self.getTrain()) {
                if (other != self) {
                    train.add(other);
                }
            }
            for (EntityCoupleableRollingStock.CouplerType type : EntityCoupleableRollingStock.CouplerType.values()) {
                EntityCoupleableRollingStock other = self.getCoupled(type);
                if (other != null) {
                    EntityCoupleableRollingStock.CouplerType back = other.getCouplerFor(self);
                    if (back != null) {
                        other.setCoupledUUID(back, null);
                    }
                }
                self.setCoupledUUID(type, null);
            }
        }
        // 2. Immersive Railroading bewegt ihn nicht mehr
        stock.states = new ArrayList<cam72cam.immersiverailroading.entity.physics.SimulationState>();
        stock.positions = new ArrayList<cam72cam.immersiverailroading.physics.TickPos>();
        stock.setCurrentSpeed(Speed.ZERO);
        if (stock instanceof Locomotive) {
            ((Locomotive) stock).setThrottle(0);
            ((Locomotive) stock).setTrainBrake(1);
        }
        if (stock instanceof LocomotiveDiesel) {
            ((LocomotiveDiesel) stock).setTurnedOn(false);
        }
        Simulation.forceQuickUpdates = true;
        // 3. merken (uebersteht Neustart) und den Clients sagen
        SERVER.put(stock, wreck);
        LOOKED.add(stock);
        stock.internal.getEntityData().setTag(TAG, wreck.write());
        DerailNetwork.send(stock, wreck);
        // 4. Fahrgaeste fliegen heraus
        List<net.minecraft.entity.Entity> ejected = ejectPassengers(stock, kmh);
        // 5. Zwangsbremsung fuer den Rest des Zuges
        if (Milchmann77ConfigHandler.irDerailEmergencyBrake) {
            emergencyBrake(train);
        }
        // 6. Krach
        crash(stock, mc, pos, kmh, ejected);
        // 7. Meldung an alle in der Naehe
        announce(stock, message);
    }

    /**
     * Wie das Wrack rutscht: in Fahrtrichtung (dirX, dirZ) so weit, wie die Reibung es traegt
     * (hoechstens MAX_SLIDE), und nach aussen aus dem Bogen um halbe Breite plus einen Meter
     * (mal Spurweite), bis ein Block im Weg ist; liegen bleibt es auf dem Boden dort. Wie weit
     * es sich dabei dreht und kippt, kommt aus der UUID - jedes Wrack liegt immer gleich.
     */
    static Wreck plan(net.minecraft.world.World mc, Vec3d pos, float yaw, double dirX, double dirZ, Bend bend, double v,
                      double halfWidth, double scale, UUID id, long time) {
        return plan(mc, pos, yaw, dirX, dirZ, bend, v, halfWidth, scale, 1, id, time);
    }

    /** Wie oben; zur Seite nur sideShare mal so weit (am Gleisende rollt er geradeaus weiter). */
    static Wreck plan(net.minecraft.world.World mc, Vec3d pos, float yaw, double dirX, double dirZ, Bend bend, double v,
                      double halfWidth, double scale, double sideShare, UUID id, long time) {
        double ox = -bend.inX;
        double oz = -bend.inZ;
        if (ox == 0 && oz == 0) {
            ox = -dirZ;
            oz = dirX;
        }
        double slide = Math.min(MAX_SLIDE, v * v / (2 * MU * G));
        double side = (halfWidth + scale) * sideShare;
        Vec3d end = slideTo(mc, pos, dirX * slide + ox * side, dirZ * slide + oz * side);
        double r1 = frac(id.getLeastSignificantBits());
        double r2 = frac(id.getMostSignificantBits());
        float skew = (float) ((10 + 20 * r1) * (r2 < 0.5 ? -1 : 1));
        float roll = (float) (75 + 15 * r2);
        int duration = (int) Math.max(10, Math.min(50, v / (MU * G) * 20 * 0.5));
        return new Wreck(pos.x, pos.y, pos.z, end.x, end.y, end.z, yaw, yaw + skew, roll, (float) ox, (float) oz, time,
                duration);
    }

    /** Wie weit er auf dem Weg (dx, dz) kommt, bis ein Block im Weg ist; dazu der Boden dort. */
    static Vec3d slideTo(net.minecraft.world.World mc, Vec3d from, double dx, double dz) {
        double len = Math.sqrt(dx * dx + dz * dz);
        int steps = (int) Math.ceil(len / 0.5);
        double x = from.x;
        double z = from.z;
        for (int i = 1; i <= steps; i++) {
            double nx = from.x + dx * i / steps;
            double nz = from.z + dz * i / steps;
            if (blocked(mc, nx, from.y, nz)) {
                break;
            }
            x = nx;
            z = nz;
        }
        return new Vec3d(x, ground(mc, x, from.y, z), z);
    }

    /** Steht auf Hoehe des Wagenkastens (1 bis 2 Bloecke ueber dem Gleis) ein fester Block? */
    static boolean blocked(net.minecraft.world.World mc, double x, double y, double z) {
        for (int up = 1; up <= 2; up++) {
            BlockPos p = new BlockPos(x, y + up, z);
            if (!mc.isBlockLoaded(p)) {
                return true;
            }
            if (mc.getBlockState(p).getMaterial().blocksMovement()) {
                return true;
            }
        }
        return false;
    }

    /** Oberkante des Bodens unter (x, z), von knapp ueber dem Gleis bis 24 Bloecke tiefer; sonst y. */
    static double ground(net.minecraft.world.World mc, double x, double y, double z) {
        int top = (int) Math.floor(y) + 1;
        for (int by = top; by >= top - 24 && by >= 0; by--) {
            BlockPos p = new BlockPos(x, by, z);
            if (!mc.isBlockLoaded(p)) {
                return y;
            }
            IBlockState state = mc.getBlockState(p);
            if (state.getMaterial().blocksMovement()) {
                return by + 1;
            }
        }
        return y;
    }

    /** 0..1 aus einer Zahl (aus der UUID: jedes Wrack liegt immer gleich). */
    static double frac(long bits) {
        return ((bits ^ (bits >>> 29)) & 0xFFFFL) / 65536.0;
    }

    /** Wirft die Fahrgaeste hinaus (Schaden irDerailPassengerDamage mal km/h / 100); gibt sie zurueck. */
    static List<net.minecraft.entity.Entity> ejectPassengers(EntityMoveableRollingStock stock, double kmh) {
        double damage = Math.max(0, Milchmann77ConfigHandler.irDerailPassengerDamage) * kmh / 100.0;
        List<net.minecraft.entity.Entity> ejected = new ArrayList<net.minecraft.entity.Entity>();
        for (Entity passenger : new ArrayList<Entity>(stock.getPassengers())) {
            stock.removePassenger(passenger);
            if (passenger.internal != null) {
                ejected.add(passenger.internal);
            }
            if (damage > 0) {
                passenger.directDamage(DAMAGE, damage);
            }
        }
        return ejected;
    }

    static void emergencyBrake(List<EntityCoupleableRollingStock> train) {
        for (EntityCoupleableRollingStock stock : train) {
            if (stock instanceof Locomotive) {
                ((Locomotive) stock).setThrottle(0);
                ((Locomotive) stock).setTrainBrake(1);
            }
            stock.setIndependentBrake(1);
        }
    }

    /**
     * Explosion (Staerke mit dem Tempo) oder ohne sie ein Krachen. Die eben hinausgeworfenen
     * Fahrgaeste trifft sie nicht: deren Schaden regelt allein irDerailPassengerDamage.
     */
    static void crash(EntityMoveableRollingStock stock, net.minecraft.world.World mc, Vec3d pos, double kmh,
                      List<net.minecraft.entity.Entity> ejected) {
        double base = Math.max(0, Milchmann77ConfigHandler.irDerailExplosionStrength);
        float strength = (float) Math.min(3 * base, base * kmh / 100.0);
        if (Milchmann77ConfigHandler.irDerailExplosion && strength > 0.05f) {
            exploding = true;
            spared = ejected;
            try {
                mc.newExplosion(stock.internal, pos.x, pos.y + 1, pos.z, strength, false,
                        Milchmann77ConfigHandler.irDerailBlockDamage);
            } finally {
                exploding = false;
                spared = Collections.emptyList();
            }
        } else {
            mc.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 2.0F, 0.5F);
        }
    }

    /** Name des Fahrzeugs, wie Immersive Railroading ihn zeigt. */
    static String name(EntityMoveableRollingStock stock) {
        try {
            return stock.getDefinition().name();
        } catch (RuntimeException e) {
            return stock.getDefinitionID();
        }
    }

    static void announce(EntityMoveableRollingStock stock, TextComponentTranslation message) {
        net.minecraft.world.World mc = stock.getWorld().internal;
        Long last = LAST_ANNOUNCE.get(mc);
        long now = mc.getTotalWorldTime();
        if (last != null && now - last.longValue() < ANNOUNCE_TICKS && now >= last.longValue()) {
            return;
        }
        LAST_ANNOUNCE.put(mc, Long.valueOf(now));
        message.getStyle().setColor(TextFormatting.RED);
        Vec3d p = stock.getPosition();
        for (EntityPlayer player : new ArrayList<EntityPlayer>(stock.getWorld().internal.playerEntities)) {
            if (player.getDistanceSq(p.x, p.y, p.z) <= ANNOUNCE * ANNOUNCE) {
                player.sendMessage(message);
            }
        }
    }

    // ------------------------------------------------------------------
    // Das Wrack hinlegen (Server und Client, jeden Tick)
    // ------------------------------------------------------------------

    static void pose(EntityMoveableRollingStock stock, Wreck wreck, long time) {
        double p = wreck.progress(time);
        Vec3d at = new Vec3d(wreck.x(p), wreck.y(p), wreck.z(p));
        float yaw = wreck.yaw(p);
        Vec3d now = stock.getPosition();
        boolean moved = now == null || Math.abs(now.x - at.x) > 1e-6 || Math.abs(now.y - at.y) > 1e-6
                || Math.abs(now.z - at.z) > 1e-6 || Math.abs(stock.getRotationYaw() - yaw) > 1e-4;
        if (moved) {
            stock.setPosition(at);
            stock.setRotationYaw(yaw);
            stock.setRotationPitch(0);
            clearCache(stock);
        }
        stock.setVelocity(new Vec3d(0, 0, 0));
        if (!stock.positions.isEmpty()) {
            stock.positions = new ArrayList<cam72cam.immersiverailroading.physics.TickPos>();
        }
        if (!stock.states.isEmpty()) {
            stock.states = new ArrayList<cam72cam.immersiverailroading.entity.physics.SimulationState>();
        }
    }

    /** Huelle und Hoehenkarte neu (IR merkt sie sich fuer die alte Stelle). */
    static void clearCache(EntityMoveableRollingStock stock) {
        stock.clearHeightMap();
        if (noClearPositionCache) {
            return;
        }
        try {
            Method method = clearPositionCache;
            if (method == null) {
                method = EntityMoveableRollingStock.class.getDeclaredMethod("clearPositionCache");
                method.setAccessible(true);
                clearPositionCache = method;
            }
            method.invoke(stock);
        } catch (ReflectiveOperationException | RuntimeException e) {
            noClearPositionCache = true;
        }
    }

    // ------------------------------------------------------------------
    // Ereignisse
    // ------------------------------------------------------------------

    public static final class Events {

        /**
         * Die Explosion einer Entgleisung zerstoert keine Wagen, schiebt keine Sitze und trifft die
         * eben hinausgeworfenen Fahrgaeste nicht.
         */
        @SubscribeEvent
        public void onDetonate(ExplosionEvent.Detonate event) {
            if (!exploding) {
                return;
            }
            final List<net.minecraft.entity.Entity> skip = spared;
            event.getAffectedEntities().removeIf(e -> e instanceof SeatEntity || skip.contains(e)
                    || (e instanceof ModdedEntity && ((ModdedEntity) e).getSelf() instanceof EntityRollingStock));
        }

        /** Ein Spieler bekommt einen Wagen zu sehen: ist er ein Wrack, erfaehrt der Client es. */
        @SubscribeEvent
        public void onStartTracking(PlayerEvent.StartTracking event) {
            try {
                net.minecraft.entity.Entity target = event.getTarget();
                if (target.world.isRemote || !(target instanceof ModdedEntity)
                        || !(event.getEntityPlayer() instanceof EntityPlayerMP)) {
                    return;
                }
                CustomEntity self = ((ModdedEntity) target).getSelf();
                if (self instanceof EntityMoveableRollingStock) {
                    Wreck wreck = serverWreck((EntityMoveableRollingStock) self);
                    if (wreck != null) {
                        DerailNetwork.sendTo((EntityPlayerMP) event.getEntityPlayer(), target.getEntityId(), wreck);
                    }
                }
            } catch (RuntimeException e) {
                TickGuard.fail("Entgleisung", e);
            }
        }

        /** Vom Server getrennt: die gemerkten Wracks gelten nicht mehr. */
        @SubscribeEvent
        public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
            CLIENT.clear();
        }
    }
}
