package net.milchmann77.milifi.compat.cubic;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.atm.AtmPay;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

/**
 * Vor dem Betreten und Anlegen eigener Dimensionen (CubeBilling): Reicht das Guthaben
 * nicht fuer die Wuerfel, die bei der Ankunft voraussichtlich neu entstehen, geht es
 * nicht hinein - mit einer Meldung, was es kosten wuerde und was da ist.
 * <ul>
 * <li>Voraussage (CubeForecast): die Wuerfel, die Cubic Chunks um den Ankunftspunkt
 * laedt (Sichtweite des Servers, vertikale Sichtweite) samt dem, was der Generator
 * zum Bevoelkern braucht - nur, was es dort noch nicht gibt. Mal Preis: Euro
 * (Mystcraft) oder RF (RFTools).</li>
 * <li>Guthaben: bei Mystcraft, was der Besitzer an ganzen Wuerfeln bezahlen kann
 * (ForgeEssentials-Konto, EMC nur, wenn er online ist), bei RFTools der
 * Energiespeicher der Dimension. Ein Besucher kommt nur hinein, wenn der Besitzer
 * genug hat.</li>
 * <li>Mystcraft (core/CubeBillingTransformer): LinkListenerManager.isLinkPermitted - jeder
 * Link, ob Buch, Portal oder Riss, noch bevor das Buch fallen gelassen wird;
 * ItemAgebook.activate - ein neues Descriptive Book legt ohne Guthaben fuer die erste
 * Ankunft kein Zeitalter an, es bleibt unbenutzt.</li>
 * <li>RFTools: Materietransmitter und Charged Porter - direkt nach RFTools' eigener
 * Pruefung (checkValidTeleport), bevor Energie fliesst. Neue RFTools-Dimensionen
 * kosten wie bisher die Energie des Dimension Builders.</li>
 * </ul>
 * Andere Wege (Befehle, /home, andere Mods) prueft das nicht - dort haelt die
 * Abrechnung neue Wuerfel einfach an. Geht bei der Pruefung etwas schief, darf der
 * Spieler hinein (eine Zeile im Log). Dieselbe Entscheidung gilt 5 Sekunden lang
 * (Portale fragen jeden Tick), dieselbe Meldung kommt hoechstens alle 15 Sekunden.
 */
public final class DimensionEntry {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String LINK_INFO = "com.xcompwiz.mystcraft.api.linking.ILinkInfo";
    static final String LINK_OPTIONS = "com.xcompwiz.mystcraft.linking.LinkOptions";
    static final String RFTOOLS_TELEPORT = "mcjty.rftools.blocks.teleporter.TeleportationTools";

    /** So lange gilt eine Entscheidung fuer denselben Spieler und dieselbe Ankunft. */
    static final long DECISION_MILLIS = 5000L;
    /** So oft hoechstens dieselbe Meldung an denselben Spieler. */
    static final long TELL_MILLIS = 15000L;
    /** Ankunftshoehe, wenn sie noch nicht feststeht (neues Zeitalter). */
    static final int SEA_LEVEL = 64;

    /** Zuletzt entschieden, je Spieler. */
    private static final Map<UUID, Decision> DECISIONS = new HashMap<UUID, Decision>();

    /** Was Cubic Chunks ueber Welten weiss (fuer Tests austauschbar). */
    static Cubes cc = new Cubes();

    /** Was Cubic Chunks ueber Welten weiss - nur aufrufen, wenn Cubic Chunks da ist. */
    static class Cubes {
        boolean cubic(WorldServer world) {
            return EndPlanetGenerator.isCubic(world);
        }

        CubeForecast at(WorldServer world, int x, int y, int z) {
            return CubeForecast.at(world, x, y, z);
        }

        CubeForecast fresh(MinecraftServer server, int y) {
            return CubeForecast.fresh(server, y);
        }

        CubeForecast.Lookup lookup(WorldServer world) {
            return CubeForecast.lookup(world);
        }
    }

    private static Method linkDimension;
    private static Method linkSpawn;
    private static Method bookDimension;
    private static Method ageOf;
    private static Method ageSpawn;
    private static Method rftoolsCheck;
    private static Method destinationTarget;
    private static boolean toldBroken;

    /** Cubic Chunks da? -1 unbekannt, 0 nein, 1 ja. */
    private static volatile int cubic = -1;

    /** Eine Entscheidung: wohin, ob ja, was gemeldet wurde. */
    static final class Decision {
        final int dimension;
        final long where;
        final long until;
        final boolean allowed;
        /** Die zuletzt geschickte Meldung (Schluessel/Dimension) und wann. */
        String told;
        long toldAt;

        Decision(int dimension, long where, long until, boolean allowed) {
            this.dimension = dimension;
            this.where = where;
            this.until = until;
            this.allowed = allowed;
        }
    }

    private DimensionEntry() {
    }

    // ------------------------------------------------------------------
    // Haken (core/CubeBillingTransformer)
    // ------------------------------------------------------------------

    /**
     * Mystcraft, LinkListenerManager.isLinkPermitted - vor dem Ergebnis: Darf entity dorthin, wohin
     * info verlinkt? permitted ist, was Mystcraft selbst sagt.
     */
    public static boolean mystcraftLink(boolean permitted, Entity entity, Object info) {
        if (!permitted || !(entity instanceof EntityPlayerMP) || entity.world == null || entity.world.isRemote
                || info == null) {
            return permitted;
        }
        try {
            if (!cubicChunks() || !CubeBilling.active(entity.getServer())) {
                return true;
            }
            Object dimension = linkDimension(info);
            if (!(dimension instanceof Integer)) {
                return true;
            }
            int dim = (Integer) dimension;
            BlockPos spawn = linkSpawn(info);
            if (spawn == null) {
                spawn = ageSpawn(dim);
            }
            return enter((EntityPlayerMP) entity, dim, spawn);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken(e);
            return true;
        }
    }

    /**
     * Mystcraft, ItemAgebook.activate - nach "world.isRemote": true heisst, das Buch tut nichts.
     * Wuerde es ein neues Zeitalter anlegen und reicht das Guthaben dafuer nicht, bleibt es unbenutzt.
     */
    public static boolean mystcraftBookUse(boolean remote, ItemStack stack, Entity entity) {
        if (remote || !(entity instanceof EntityPlayerMP) || stack == null) {
            return remote;
        }
        try {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag == null || bookDimension(tag) != null || !cubicChunks()) {
                return false;
            }
            return !mayCreateAge((EntityPlayerMP) entity);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken(e);
            return false;
        }
    }

    /**
     * RFTools, statt TeleportationTools.checkValidTeleport im Materietransmitter und im Charged
     * Porter: erst RFTools' eigene Pruefung, dann ob die Ankunft bezahlt werden kann.
     */
    public static boolean rftoolsTeleport(EntityPlayer player, int from, int to, Object destination) {
        boolean valid;
        try {
            valid = Boolean.TRUE.equals(rftoolsCheck().invoke(null, player, from, to));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Eigene Dimensionen: RFTools' Pruefung des Teleports liess sich nicht aufrufen - kein"
                    + " Teleport.", e);
            return false;
        }
        if (!valid || !(player instanceof EntityPlayerMP) || player.world == null || player.world.isRemote) {
            return valid;
        }
        try {
            if (!cubicChunks() || !CubeBilling.active(player.getServer())) {
                return true;
            }
            BlockPos target = destination == null ? null : (BlockPos) destinationTarget(destination);
            return enter((EntityPlayerMP) player, to, target == null ? null : target.up());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken(e);
            return true;
        }
    }

    // ------------------------------------------------------------------
    // Entscheiden
    // ------------------------------------------------------------------

    /** Darf player in Dimension dimension, Ankunft bei arrival (null: noch unbekannt)? Meldet selbst, warum nicht. */
    static synchronized boolean enter(EntityPlayerMP player, int dimension, @Nullable BlockPos arrival) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return true;
        }
        long where = arrival == null ? Long.MIN_VALUE : arrival.toLong();
        long now = System.currentTimeMillis();
        Decision last = DECISIONS.get(player.getUniqueID());
        if (last != null && last.dimension == dimension && last.where == where && now < last.until) {
            return last.allowed;
        }
        // laedt die Dimension, falls noetig - das taete Mystcraft bzw. RFTools gleich danach ohnehin
        WorldServer world = server.getWorld(dimension);
        CubeBilling.Dim dim = CubeBilling.find(world);
        TextComponentTranslation refusal = null;
        if (dim != null) {
            CubeForecast forecast = arrival == null ? cc.at(world, 0, SEA_LEVEL, 0)
                    : cc.at(world, arrival.getX(), arrival.getY(), arrival.getZ());
            refusal = refusal(player, dim, forecast, arrival == null ? null : cc.lookup(world));
        }
        Decision decision = new Decision(dimension, where, now + DECISION_MILLIS, refusal == null);
        DECISIONS.put(player.getUniqueID(), decision);
        if (refusal != null) {
            tell(player, last, decision, refusal);
        }
        return refusal == null;
    }

    /**
     * Warum player nicht hinein darf - null, wenn er darf. lookup: was es dort schon gibt; null, wenn
     * die Ankunft noch nicht feststeht (dann zaehlt alles als neu).
     */
    @Nullable
    static TextComponentTranslation refusal(EntityPlayerMP player, CubeBilling.Dim dim, CubeForecast forecast,
            @Nullable CubeForecast.Lookup lookup) {
        long price = dim.unitPrice();
        long affordable = dim.affordable();
        if (price <= 0L || affordable == Long.MAX_VALUE) {
            return null;
        }
        long cubes = forecast.upperBound();
        if (cubes <= affordable) {
            return null;
        }
        if (lookup != null) {
            if (forecast.missing(lookup, affordable) <= affordable) {
                return null;
            }
            cubes = forecast.missing(lookup, Long.MAX_VALUE);
        }
        long cost = times(cubes, price);
        String r = Integer.toString(forecast.horizontal);
        String v = Integer.toString(forecast.vertical);
        if (dim.paysRf()) {
            long stored = dim.storedRf();
            LOG.info("Eigene Dimensionen: {} kommt nicht nach {} - voraussichtlich {} neue Wuerfel (Sichtweite {}/{}),"
                    + " {} RF, gespeichert {} RF.", player.getName(), dim.describe(), cubes, r, v, cost, stored);
            return new TextComponentTranslation("milifi.cubebilling.entry.rf", dim.label(), CubeBilling.number(cubes),
                    r, v, CubeBilling.number(cost), CubeBilling.number(stored));
        }
        LOG.info("Eigene Dimensionen: {} kommt nicht nach {} - voraussichtlich {} neue Wuerfel (Sichtweite {}/{}),"
                + " {} Euro; {} kann {} bezahlen.", player.getName(), dim.describe(), cubes, r, v, cost,
                dim.ownerLabel(), affordable);
        if (player.getUniqueID().equals(dim.payer())) {
            return new TextComponentTranslation("milifi.cubebilling.entry.self", dim.label(),
                    CubeBilling.number(cubes), r, v, CubeBilling.number(cost), CubeBilling.number(affordable));
        }
        return new TextComponentTranslation("milifi.cubebilling.entry.visitor", dim.label(),
                CubeBilling.number(cubes), dim.ownerLabel(), CubeBilling.number(cost));
    }

    /** Darf player mit einem neuen Descriptive Book ein Zeitalter anlegen? Meldet selbst, warum nicht. */
    static synchronized boolean mayCreateAge(EntityPlayerMP player) {
        MinecraftServer server = player.getServer();
        if (server == null || !CubeBilling.active(server)) {
            return true;
        }
        WorldServer overworld = server.getWorld(0);
        long price = CubeBilling.price();
        if (overworld == null || price <= 0L || !cc.cubic(overworld)) {
            return true;
        }
        CubeForecast forecast = cc.fresh(server, SEA_LEVEL);
        long cubes = forecast.upperBound();
        long affordable = AtmPay.affordable(server, player.getUniqueID(), price);
        if (affordable >= cubes) {
            return true;
        }
        long cost = times(cubes, price);
        String r = Integer.toString(forecast.horizontal);
        String v = Integer.toString(forecast.vertical);
        Decision last = DECISIONS.get(player.getUniqueID());
        Decision decision = new Decision(Integer.MIN_VALUE, Long.MIN_VALUE, System.currentTimeMillis(), false);
        DECISIONS.put(player.getUniqueID(), decision);
        tell(player, last, decision, new TextComponentTranslation("milifi.cubebilling.create",
                CubeBilling.number(cubes), r, v, CubeBilling.number(cost), CubeBilling.number(affordable)));
        LOG.info("Eigene Dimensionen: {} legt kein neues Zeitalter an - die erste Ankunft braucht voraussichtlich {}"
                + " neue Wuerfel (Sichtweite {}/{}), {} Euro; bezahlbar sind {}.", player.getName(), cubes, r, v, cost,
                affordable);
        return false;
    }

    /** Schickt die Meldung - dieselbe hoechstens alle 15 Sekunden (last: die Entscheidung davor). */
    private static void tell(EntityPlayerMP player, @Nullable Decision last, Decision decision,
            TextComponentTranslation message) {
        long now = System.currentTimeMillis();
        String key = message.getKey() + "/" + decision.dimension;
        if (last != null && key.equals(last.told) && now - last.toldAt < TELL_MILLIS) {
            decision.told = last.told;
            decision.toldAt = last.toldAt;
            return;
        }
        decision.told = key;
        decision.toldAt = now;
        try {
            player.sendMessage(message);
        } catch (RuntimeException e) {
            LOG.warn("Eigene Dimensionen: Meldung an {} liess sich nicht verschicken.", player.getName(), e);
        }
    }

    private static long times(long cubes, long price) {
        try {
            return Math.multiplyExact(cubes, price);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    private static boolean cubicChunks() {
        int known = cubic;
        if (known < 0) {
            known = Loader.isModLoaded("cubicchunks") ? 1 : 0;
            cubic = known;
        }
        return known == 1;
    }

    private static void broken(Throwable e) {
        if (!toldBroken) {
            toldBroken = true;
            LOG.error("Eigene Dimensionen: die Pruefung vor dem Betreten ging schief - wer will, darf hinein.", e);
        }
    }

    // ------------------------------------------------------------------
    // Mystcraft und RFTools - nur ueber Reflection
    // ------------------------------------------------------------------

    @Nullable
    private static synchronized Object linkDimension(Object info) throws ReflectiveOperationException {
        if (linkDimension == null) {
            linkDimension = Class.forName(LINK_INFO).getMethod("getDimensionUID");
        }
        return linkDimension.invoke(info);
    }

    @Nullable
    private static synchronized BlockPos linkSpawn(Object info) throws ReflectiveOperationException {
        if (linkSpawn == null) {
            linkSpawn = Class.forName(LINK_INFO).getMethod("getSpawn");
        }
        Object spawn = linkSpawn.invoke(info);
        return spawn instanceof BlockPos ? (BlockPos) spawn : null;
    }

    /** Wo das Zeitalter seine Ankunft hat - null, solange Mystcraft sie noch nicht gesucht hat. */
    @Nullable
    private static synchronized BlockPos ageSpawn(int dimension) throws ReflectiveOperationException {
        if (ageOf == null) {
            Class<?> ageData = Class.forName(CubeBilling.MYSTCRAFT_AGEDATA);
            ageOf = ageData.getMethod("getAge", int.class, boolean.class);
            ageSpawn = ageData.getMethod("getSpawn");
        }
        Object age = ageOf.invoke(null, dimension, false);
        Object spawn = age == null ? null : ageSpawn.invoke(age);
        return spawn instanceof BlockPos ? (BlockPos) spawn : null;
    }

    /** Das Zeitalter eines Buchs, null bei einem neuen Descriptive Book. */
    @Nullable
    private static synchronized Object bookDimension(NBTTagCompound tag) throws ReflectiveOperationException {
        if (bookDimension == null) {
            bookDimension = Class.forName(LINK_OPTIONS).getMethod("getDimensionUID", NBTTagCompound.class);
        }
        return bookDimension.invoke(null, tag);
    }

    private static synchronized Method rftoolsCheck() throws ReflectiveOperationException {
        if (rftoolsCheck == null) {
            rftoolsCheck = Class.forName(RFTOOLS_TELEPORT).getMethod("checkValidTeleport", EntityPlayer.class,
                    int.class, int.class);
        }
        return rftoolsCheck;
    }

    @Nullable
    private static synchronized Object destinationTarget(Object destination) throws ReflectiveOperationException {
        if (destinationTarget == null || destinationTarget.getDeclaringClass() != destination.getClass()) {
            destinationTarget = destination.getClass().getMethod("getCoordinate");
        }
        return destinationTarget.invoke(destination);
    }
}
