package net.milchmann77.milifi.compat.waystones;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * Wohin der Waystone-Kompass zeigt: immer zum allernaechsten Waystone (Alessandros Wahl vom
 * 10.12.2026) - auch dem, an dem man gerade steht.
 *
 * Seit 17.12.2026 mit zwei Modi (MODE im NBT, umgeschaltet mit Schleichen + Rechtsklick in
 * ItemWaystoneCompass): NEAREST wie bisher; NOT_ACTIVATED nur Waystones, die der Spieler noch nicht
 * aktiviert hat. Aktiviert sind die in seiner Liste bei Waystones (seine Spielerdaten,
 * PlayerPersisted/Waystones/WaystoneList) und die globalen (GlobalWaystones, fuer alle nutzbar). Ein
 * Ort zaehlt dann nicht, wenn ein aktivierter ihn vertritt (wie bei den bekannten Waystones). Jeder
 * Modus hat je Spieler sein eigenes Ziel.
 *
 * Kandidaten:
 *   - jeder Waystone, den der Server gesehen hat (WaystoneIndex) - genau, mit Namen
 *   - der naechste Ort aus der Ortsliste von The Sky Is The Limit, dessen Waystone noch nicht
 *     bekannt ist (WaystoneTowns) - egal wie weit, auch mitten auf dem Meer. Die Nadel zeigt auf
 *     den Ortspunkt, sein Dorf liegt drum herum. Steht ein bekannter Waystone hoechstens
 *     TOWN_RADIUS Bloecke vom Ortspunkt (oder einer mit dem Namen des Ortes hoechstens
 *     TOWN_NAME_RADIUS), ist der Ort durch ihn vertreten und zaehlt nicht doppelt.
 *   - ohne Ortsliste und ohne Cubic Chunks: das naechste noch nicht erzeugte Dorf
 * Ein neues Ziel muss mindestens HYSTERESIS Bloecke naeher sein als das alte, sonst bleibt die
 * Nadel - kein Hin und Her auf halbem Weg zwischen zwei Waystones.
 *
 * Ein Ort ohne Dorf (sein Gebiet war schon erzeugt, bevor es die Doerfer gab, oder der
 * Ortspunkt liegt im Wasser): Ist rund um den Ortspunkt alles geladen (EMPTY_SAMPLE Bloecke) und
 * EMPTY_TICKS lang kein Waystone in der Naehe aufgetaucht, gilt er als leer und zaehlt nicht
 * mehr (WaystoneIndex.emptyTowns). Taucht spaeter doch einer auf, zaehlt der als Waystone.
 *
 * Das Ziel steht im NBT des Kompasses (TAG) - so kommt es ohne eigenes Paket zum Client
 * (Nadel, Tooltip, Anzeige) und gilt auch im Rahmen. Gerechnet wird je Spieler hoechstens alle
 * HELD_TICKS Ticks (in der Hand) bzw. CARRIED_TICKS (nur im Inventar).
 */
public final class WaystoneTargets {

    public static final byte WAYSTONE = 0;
    public static final byte TOWN = 1;
    public static final byte VILLAGE = 2;

    /** Modus: der naechste Waystone (ohne Eintrag im NBT) - oder der naechste noch nicht aktivierte. */
    public static final byte NEAREST = 0;
    public static final byte NOT_ACTIVATED = 1;

    public static final String TAG = "milifiTarget";
    public static final String MODE = "milifiMode";
    static final double HYSTERESIS = 8;
    static final double TOWN_RADIUS = 192;
    static final double TOWN_NAME_RADIUS = 512;
    static final double EMPTY_SAMPLE = 144;
    static final long EMPTY_TICKS = 100;
    static final int HELD_TICKS = 20;
    static final int CARRIED_TICKS = 100;
    static final int VILLAGE_TICKS = 1200;
    static final double VILLAGE_MOVE = 128;

    /** Ein Ziel: Position, Dimension, Name, Art. */
    public static final class Target {
        public final int x;
        public final int y;
        public final int z;
        public final int dim;
        public final String name;
        public final byte kind;

        public Target(int x, int y, int z, int dim, String name, byte kind) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dim = dim;
            this.name = name == null ? "" : name;
            this.kind = kind;
        }

        /** Quadrat des waagerechten Abstands von (px, pz) zur Mitte des Ziels. */
        public double dist2(double px, double pz) {
            double dx = x + 0.5D - px;
            double dz = z + 0.5D - pz;
            return dx * dx + dz * dz;
        }

        boolean same(Target other) {
            return other != null && x == other.x && y == other.y && z == other.z && dim == other.dim
                    && kind == other.kind && name.equals(other.name);
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("X", x);
            tag.setInteger("Y", y);
            tag.setInteger("Z", z);
            tag.setInteger("Dim", dim);
            tag.setString("Name", name);
            tag.setByte("Kind", kind);
            return tag;
        }

        @Nullable
        static Target read(NBTTagCompound tag) {
            if (!tag.hasKey("X", 3) || !tag.hasKey("Z", 3) || !tag.hasKey("Kind", 1)) {
                return null;
            }
            return new Target(tag.getInteger("X"), tag.getInteger("Y"), tag.getInteger("Z"), tag.getInteger("Dim"),
                    tag.getString("Name"), tag.getByte("Kind"));
        }
    }

    /** Was je Spieler gemerkt wird. */
    static final class State {
        Target target;
        long at;
        int dim;
        boolean fresh = true;
        BlockPos villageFrom;
        BlockPos village;
        long villageAt;
        int villageDim;
        /** Die letzte Suche in der ganzen Ortsliste - meist reicht sie fuer die naechsten Male. */
        final WaystoneTowns.Scan scan = new WaystoneTowns.Scan();
    }

    /** Je Spieler und Modus (Index NEAREST, NOT_ACTIVATED). */
    private static final Map<EntityPlayerMP, State[]> STATES = new WeakHashMap<EntityPlayerMP, State[]>();
    /** Je Welt: seit wann (Weltzeit) die Gegend um einen Ortspunkt geladen und ohne Waystone ist. */
    private static final Map<World, Map<Long, Long>> EMPTY_SINCE = new WeakHashMap<World, Map<Long, Long>>();

    private WaystoneTargets() {
    }

    /** Das Ziel aus dem NBT eines Kompasses, oder null. */
    @Nullable
    public static Target read(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(TAG, 10)) {
            return null;
        }
        return Target.read(tag.getCompoundTag(TAG));
    }

    /** Ins NBT, nur wenn es sich aendert (sonst schickte der Server den Stapel jedes Mal neu). */
    static void write(ItemStack stack, @Nullable Target target) {
        NBTTagCompound tag = stack.getTagCompound();
        Target old = read(stack);
        if (target == null) {
            if (tag != null && tag.hasKey(TAG)) {
                tag.removeTag(TAG);
                if (tag.hasNoTags()) {
                    stack.setTagCompound(null);
                }
            }
            return;
        }
        if (target.same(old)) {
            return;
        }
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setTag(TAG, target.write());
    }

    /** Der Modus eines Kompasses: NEAREST oder NOT_ACTIVATED. */
    public static byte mode(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.getByte(MODE) == NOT_ACTIVATED ? NOT_ACTIVATED : NEAREST;
    }

    /** Setzt den Modus; NEAREST steht nicht im NBT (so bleiben aeltere Kompasse, wie sie sind). */
    static void setMode(ItemStack stack, byte mode) {
        NBTTagCompound tag = stack.getTagCompound();
        if (mode != NOT_ACTIVATED) {
            if (tag != null && tag.hasKey(MODE)) {
                tag.removeTag(MODE);
                if (tag.hasNoTags()) {
                    stack.setTagCompound(null);
                }
            }
            return;
        }
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setByte(MODE, NOT_ACTIVATED);
    }

    /** Schaltet den Modus um und rechnet das Ziel gleich neu (Server). Gibt den neuen Modus zurueck. */
    public static byte toggle(ItemStack stack, EntityPlayerMP player) {
        byte mode = mode(stack) == NOT_ACTIVATED ? NEAREST : NOT_ACTIVATED;
        setMode(stack, mode);
        state(player, mode).fresh = true;
        update(stack, player);
        return mode;
    }

    static State state(EntityPlayerMP player, byte mode) {
        State[] states = STATES.get(player);
        if (states == null) {
            states = new State[2];
            STATES.put(player, states);
        }
        int i = mode == NOT_ACTIVATED ? 1 : 0;
        if (states[i] == null) {
            states[i] = new State();
        }
        return states[i];
    }

    /** Aus ItemWaystoneCompass.onUpdate (Server), fuer jeden Kompass im Inventar. */
    public static void update(ItemStack stack, EntityPlayerMP player) {
        byte mode = mode(stack);
        State state = state(player, mode);
        long now = player.world.getTotalWorldTime();
        int dim = player.world.provider.getDimension();
        boolean held = player.getHeldItemMainhand() == stack || player.getHeldItemOffhand() == stack;
        int every = held ? HELD_TICKS : CARRIED_TICKS;
        if (state.fresh || state.dim != dim || now < state.at || now - state.at >= every) {
            try {
                state.target = compute(player, state, mode);
            } catch (RuntimeException e) {
                state.target = null;
                TickGuard.fail("Waystone-Kompass", e);
            }
            state.at = now;
            state.dim = dim;
            state.fresh = false;
        }
        write(stack, state.target);
    }

    /** Das Ziel fuer diesen Spieler jetzt, im Modus mode. */
    static Target compute(EntityPlayerMP player, State state, byte mode) {
        WorldServer world = player.getServerWorld();
        int dim = world.provider.getDimension();
        double px = player.posX;
        double pz = player.posZ;
        final WaystoneIndex index = WaystoneIndex.get(world);
        final List<WaystoneIndex.Stone> stones = index.stones();
        final Activated activated = mode == NOT_ACTIVATED ? Activated.of(player, dim) : null;
        Target stone = nearestStone(activated == null ? stones : activated.without(stones), px, pz, dim);
        Target town = null;
        Target village = null;
        if (Milchmann77ConfigHandler.waystoneCompassTowns) {
            Predicate<WaystoneTowns.Town> skip = skip(index, stones, activated);
            WaystoneTowns.Town found = WaystoneTowns.nearest(world, px, pz, skip, state.scan);
            if (found != null && checkEmptyTown(world, index, found, player.posY)) {
                found = WaystoneTowns.nearest(world, px, pz, skip, state.scan);
            }
            if (found != null) {
                // Hoehe unbekannt (und egal: der Kompass zeigt waagerecht) - fest 0, sonst aenderte
                // sich das NBT bei jedem Schritt bergauf
                town = new Target(found.x, 0, found.z, dim, found.name, TOWN);
            } else if (WaystoneTowns.villages(world)) {
                village = village(world, player, state, dim);
            }
        }
        Target best = closest(px, pz, stone, town, village);
        Target previous = state.target;
        boolean valid = previous != null && previous.dim == dim
                && stillValid(previous, index, stones, state, activated);
        return keep(previous, valid, best, px, pz);
    }

    /**
     * Welche Orte nicht zaehlen: leer, durch einen bekannten Waystone vertreten - oder (activated nicht
     * null) durch einen, den der Spieler aktiviert hat.
     */
    static Predicate<WaystoneTowns.Town> skip(final WaystoneIndex index, final List<WaystoneIndex.Stone> stones,
            @Nullable final Activated activated) {
        return new Predicate<WaystoneTowns.Town>() {
            @Override
            public boolean test(WaystoneTowns.Town t) {
                return index.isEmptyTown(t.x, t.z) || represented(t, stones)
                        || activated != null && represented(t, activated.stones);
            }
        };
    }

    /**
     * Das alte Ziel bleibt, solange es gilt und das neue nicht mindestens HYSTERESIS Bloecke naeher
     * ist. Derselbe Ort (etwa ein umbenannter Waystone) nimmt immer die neuen Angaben.
     */
    @Nullable
    static Target keep(@Nullable Target previous, boolean previousValid, @Nullable Target best, double px, double pz) {
        if (best != null && previous != null && previousValid && !samePlace(previous, best)
                && Math.sqrt(previous.dist2(px, pz)) <= Math.sqrt(best.dist2(px, pz)) + HYSTERESIS) {
            return previous;
        }
        return best;
    }

    static boolean samePlace(Target a, Target b) {
        return a.x == b.x && a.z == b.z && a.dim == b.dim && a.kind == b.kind;
    }

    /** Der naechste bekannte Waystone. */
    @Nullable
    static Target nearestStone(List<WaystoneIndex.Stone> stones, double px, double pz, int dim) {
        WaystoneIndex.Stone best = null;
        double bestD = Double.MAX_VALUE;
        for (WaystoneIndex.Stone stone : stones) {
            double dx = stone.x + 0.5D - px;
            double dz = stone.z + 0.5D - pz;
            double d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = stone;
            }
        }
        return best == null ? null : new Target(best.x, best.y, best.z, dim, best.name, WAYSTONE);
    }

    /** Der naechste der Kandidaten (null zaehlt nicht). */
    @Nullable
    static Target closest(double px, double pz, Target... candidates) {
        Target best = null;
        double bestD = Double.MAX_VALUE;
        for (Target t : candidates) {
            if (t != null && t.dist2(px, pz) < bestD) {
                bestD = t.dist2(px, pz);
                best = t;
            }
        }
        return best;
    }

    /** Ist der Ort schon durch einen bekannten Waystone vertreten? */
    static boolean represented(WaystoneTowns.Town town, List<WaystoneIndex.Stone> stones) {
        double near = TOWN_RADIUS * TOWN_RADIUS;
        double named = TOWN_NAME_RADIUS * TOWN_NAME_RADIUS;
        for (WaystoneIndex.Stone stone : stones) {
            double dx = stone.x + 0.5D - (town.x + 0.5D);
            double dz = stone.z + 0.5D - (town.z + 0.5D);
            double d = dx * dx + dz * dz;
            if (d <= near) {
                return true;
            }
            if (d <= named && !town.name.isEmpty() && town.name.equalsIgnoreCase(stone.name)) {
                return true;
            }
        }
        return false;
    }

    /** Gilt das alte Ziel noch? activated: im Modus NOT_ACTIVATED die aktivierten, sonst null. */
    static boolean stillValid(Target previous, WaystoneIndex index, List<WaystoneIndex.Stone> stones, State state,
            @Nullable Activated activated) {
        switch (previous.kind) {
            case WAYSTONE:
                return index.contains(previous.x, previous.y, previous.z)
                        && (activated == null || !activated.contains(previous.x, previous.z));
            case TOWN:
                if (!Milchmann77ConfigHandler.waystoneCompassTowns || index.isEmptyTown(previous.x, previous.z)) {
                    return false;
                }
                WaystoneTowns.Town town = new WaystoneTowns.Town(previous.x, previous.z, previous.name);
                return !represented(town, stones) && (activated == null || !represented(town, activated.stones));
            case VILLAGE:
                return Milchmann77ConfigHandler.waystoneCompassTowns && state.village != null
                        && state.village.getX() == previous.x && state.village.getZ() == previous.z;
            default:
                return false;
        }
    }

    /**
     * Ist dieser Ort leer? true, wenn er gerade als leer eingetragen wurde: die Gegend um den
     * Ortspunkt ist EMPTY_TICKS lang geladen, ohne dass ein Waystone dort aufgetaucht ist (der
     * Ort wird nur gefragt, solange er nicht vertreten ist).
     */
    static boolean checkEmptyTown(World world, WaystoneIndex index, WaystoneTowns.Town town, double y) {
        Map<Long, Long> since = EMPTY_SINCE.get(world);
        if (since == null) {
            since = new HashMap<Long, Long>();
            EMPTY_SINCE.put(world, since);
        }
        long key = WaystoneIndex.townKey(town.x, town.z);
        final World w = world;
        Predicate<BlockPos> loaded = new Predicate<BlockPos>() {
            @Override
            public boolean test(BlockPos pos) {
                return w.isBlockLoaded(pos);
            }
        };
        if (!areaLoaded(loaded, town.x, town.z, y)) {
            since.remove(key);
            return false;
        }
        long now = world.getTotalWorldTime();
        Long first = since.get(key);
        if (first == null || first > now) {
            since.put(key, now);
            return false;
        }
        if (now - first < EMPTY_TICKS) {
            return false;
        }
        since.remove(key);
        index.markEmptyTown(town.x, town.z);
        return true;
    }

    /** Ortspunkt und acht Punkte rundum (EMPTY_SAMPLE Bloecke) in Hoehe y geladen? */
    static boolean areaLoaded(Predicate<BlockPos> loaded, int x, int z, double y) {
        int by = MathHelper.floor(y);
        for (int i = -1; i < 8; i++) {
            double a = i * Math.PI / 4.0D;
            int sx = i < 0 ? x : x + (int) Math.round(Math.cos(a) * EMPTY_SAMPLE);
            int sz = i < 0 ? z : z + (int) Math.round(Math.sin(a) * EMPTY_SAMPLE);
            if (!loaded.test(new BlockPos(sx, by, sz))) {
                return false;
            }
        }
        return true;
    }

    /** Das naechste noch nicht erzeugte Dorf - neu gesucht nach VILLAGE_MOVE Bloecken oder VILLAGE_TICKS. */
    @Nullable
    static Target village(WorldServer world, EntityPlayerMP player, State state, int dim) {
        BlockPos here = new BlockPos(player.posX, 64, player.posZ);
        long now = world.getTotalWorldTime();
        if (state.villageFrom == null || state.villageDim != dim || now < state.villageAt
                || now - state.villageAt >= VILLAGE_TICKS
                || here.distanceSq(state.villageFrom) > VILLAGE_MOVE * VILLAGE_MOVE) {
            BlockPos found;
            try {
                found = WaystoneTowns.village(world, here);
            } catch (RuntimeException e) {
                found = null;
                TickGuard.fail("Waystone-Kompass", e);
            }
            state.village = found == null ? null : found.toImmutable();
            state.villageFrom = here;
            state.villageAt = now;
            state.villageDim = dim;
        }
        if (state.village == null) {
            return null;
        }
        return new Target(state.village.getX(), state.village.getY(), state.village.getZ(), dim, "", VILLAGE);
    }

    /**
     * Die Waystones, die ein Spieler schon aktiviert hat, und die globalen - in einer Dimension. Nach
     * Lage (x, z): Waystones speichert sie als BlockPos.toLong, die Hoehe kommt in Cubic Chunks dabei
     * nicht heil zurueck. Mit Namen fuer "vertreten" (represented).
     */
    static final class Activated {
        /** Wo Waystones 4.1 die Liste des Spielers ablegt (PlayerWaystoneHelper, WaystoneEntry.writeToNBT). */
        static final String PLAYER = "Waystones";
        static final String LIST = "WaystoneList";

        private static final Logger LOG = LogManager.getLogger("milifi");
        private static Method globalGet;
        private static Method globalList;
        private static Method entryPos;
        private static Method entryDim;
        private static Method entryName;
        private static boolean noGlobals;

        final Set<Long> at = new HashSet<Long>();
        final List<WaystoneIndex.Stone> stones = new ArrayList<WaystoneIndex.Stone>();

        void add(int x, int z, String name) {
            if (at.add(WaystoneIndex.townKey(x, z))) {
                stones.add(new WaystoneIndex.Stone(x, 0, z, name));
            }
        }

        boolean contains(int x, int z) {
            return at.contains(WaystoneIndex.townKey(x, z));
        }

        /** Die bekannten Waystones ohne die aktivierten. */
        List<WaystoneIndex.Stone> without(List<WaystoneIndex.Stone> known) {
            List<WaystoneIndex.Stone> out = new ArrayList<WaystoneIndex.Stone>(known.size());
            for (WaystoneIndex.Stone stone : known) {
                if (!contains(stone.x, stone.z)) {
                    out.add(stone);
                }
            }
            return out;
        }

        static Activated of(EntityPlayerMP player, int dim) {
            Activated out = new Activated();
            out.read(player.getEntityData(), dim);
            out.globals(player.world, dim);
            return out;
        }

        /** Aus den Spielerdaten (getEntityData): PlayerPersisted/Waystones/WaystoneList. */
        void read(NBTTagCompound entityData, int dim) {
            NBTTagList list = entityData.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG).getCompoundTag(PLAYER)
                    .getTagList(LIST, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                if (entry.getInteger("Dimension") != dim || !entry.hasKey("Position", 4)) {
                    continue;
                }
                BlockPos pos = BlockPos.fromLong(entry.getLong("Position"));
                add(pos.getX(), pos.getZ(), entry.getString("Name"));
            }
        }

        /** Die globalen Waystones (GlobalWaystones.get(world).getGlobalWaystones()): fuer alle nutzbar. */
        void globals(World world, int dim) {
            if (noGlobals) {
                return;
            }
            try {
                if (globalGet == null) {
                    Class<?> global = Class.forName("net.blay09.mods.waystones.GlobalWaystones");
                    Class<?> entry = Class.forName("net.blay09.mods.waystones.util.WaystoneEntry");
                    entryPos = entry.getMethod("getPos");
                    entryDim = entry.getMethod("getDimensionId");
                    entryName = entry.getMethod("getName");
                    globalList = global.getMethod("getGlobalWaystones");
                    globalGet = global.getMethod("get", World.class);
                }
                Object data = globalGet.invoke(null, world);
                if (data == null) {
                    return;
                }
                for (Object entry : (Collection<?>) globalList.invoke(data)) {
                    if (((Integer) entryDim.invoke(entry)).intValue() != dim) {
                        continue;
                    }
                    BlockPos pos = (BlockPos) entryPos.invoke(entry);
                    add(pos.getX(), pos.getZ(), String.valueOf(entryName.invoke(entry)));
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                noGlobals = true;
                LOG.warn("Waystone-Kompass: die globalen Waystones sind nicht wie erwartet ({}) - im Modus "
                        + "\"nicht aktiviert\" zaehlen nur die eigenen.", e.toString());
            }
        }
    }
}
