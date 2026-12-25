package net.milchmann77.milifi.compat.waystones;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.AnvilXp;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;

/**
 * Waystones kostet Erfahrungspunkte statt Level - wie der Amboss (util/AnvilXp).
 *
 * Mit waystoneXpPoints rechnet alles, was Waystones fuer einen Teleport an Kosten weiterreicht,
 * in Punkten:
 *   - nach Entfernung (Alessandros Wunsch vom 10.12.2026): 1 Punkt je waystoneXpBlocksPerPoint
 *     Bloecke (Standard 16) vom Spieler bis zum Ziel - gerechnet wie Waystones selbst
 *     (gerade Linie, auf ganze Bloecke abgerundet). Blocks per XP Level, Maximum XP Cost und
 *     Short Travel is Free von Waystones gelten dann nicht.
 *   - in eine andere Dimension (dort gibt es keine Entfernung) und mit waystoneXpBlocksPerPoint
 *     = 0: die Level, die Waystones ausrechnet, als Punkte von Level 0 an (1 Level = 7,
 *     2 = 16, 3 = 27) - auf jedem Stand gleich viel.
 *
 * core/WaystoneXpTransformer setzt die Haken:
 *   HandlerTeleportToWaystone (Server) und GuiButtonWaystoneEntry (Liste der Ziele)
 *     PlayerWaystoneHelper.getTravelCostByDistance(p, w)  ->  danach cost(p, w, level)
 *     player.experienceLevel                              ->  affordable(player)
 *     player.addExperienceLevel(-kosten)                  ->  pay(player, -kosten)
 *   HandlerTeleportToGlobal (Knopf im Inventar zu globalen Waystones, rechnet selbst)
 *     MathHelper.clamp(...) der Level                     ->  danach levelsToPoints(level)
 *   GuiButtonWaystoneEntry: Symbol I/II/III/+ nach iconLevels, Text "Kosten: 313 XP"
 *     (client/WaystoneXpClient).
 * Ohne waystoneXpPoints reicht jeder Haken das Original durch.
 */
public final class WaystoneXp {

    private static final Map<Class<?>, Method[]> ENTRY = new WeakHashMap<Class<?>, Method[]>();

    private WaystoneXp() {
    }

    /** Ist die Umstellung an? */
    public static boolean enabled() {
        return Milchmann77ConfigHandler.waystoneXpPoints;
    }

    /**
     * Nach PlayerWaystoneHelper.getTravelCostByDistance(player, entry), das levels ausgerechnet
     * hat: die Kosten, mit denen Waystones weiterrechnet - an: Punkte, aus: levels.
     */
    public static int cost(EntityPlayer player, Object entry, int levels) {
        if (!enabled()) {
            return levels;
        }
        int perPoint = Milchmann77ConfigHandler.waystoneXpBlocksPerPoint;
        if (perPoint > 0 && player != null && entry != null) {
            BlockPos pos = pos(entry);
            Integer dimension = dimension(entry);
            if (pos != null && dimension != null && dimension == player.dimension) {
                return distancePoints(Math.sqrt(player.getDistanceSq(pos)), perPoint);
            }
        }
        return levelsToPoints(levels);
    }

    /** Punkte fuer diese Entfernung: ganze Bloecke (wie Waystones), je perPoint Bloecke ein Punkt. */
    static int distancePoints(double distance, int perPoint) {
        if (perPoint <= 0 || !(distance > 0)) {
            return 0;
        }
        long blocks = (long) distance;
        return (int) Math.min(Integer.MAX_VALUE, blocks / perPoint);
    }

    /** Level als Punkte von Level 0 an (an), sonst die Level selbst. */
    public static int levelsToPoints(int levels) {
        if (!enabled() || levels <= 0) {
            return levels;
        }
        return (int) Math.min(Integer.MAX_VALUE, AnvilXp.pointsForLevels(levels));
    }

    /** Statt player.experienceLevel: so viele Punkte hat er (an), sonst seine Level. */
    public static int affordable(EntityPlayer player) {
        if (!enabled()) {
            return player.experienceLevel;
        }
        return (int) Math.min(Integer.MAX_VALUE, AnvilXp.points(player));
    }

    /** Statt player.addExperienceLevel(delta) - delta ist dort negativ: die Kosten in Punkten. */
    public static void pay(EntityPlayer player, int delta) {
        if (!enabled() || delta >= 0) {
            player.addExperienceLevel(delta);
            return;
        }
        AnvilXp.removePoints(player, -(long) delta);
    }

    /** Fuer das Symbol in der Zielliste (I, II, III, +): die Level, die man fuer die Kosten von 0 an braucht. */
    public static int iconLevels(int cost) {
        if (!enabled() || cost <= 0) {
            return cost;
        }
        return Math.max(1, AnvilXp.levelFor(cost));
    }

    /** WaystoneEntry.getPos() per Reflection - milifi braucht Waystones nicht zum Bauen. */
    static BlockPos pos(Object entry) {
        Method[] m = methods(entry.getClass());
        if (m == null) {
            return null;
        }
        try {
            Object pos = m[0].invoke(entry);
            return pos instanceof BlockPos ? (BlockPos) pos : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** WaystoneEntry.getDimensionId() per Reflection. */
    static Integer dimension(Object entry) {
        Method[] m = methods(entry.getClass());
        if (m == null) {
            return null;
        }
        try {
            Object dimension = m[1].invoke(entry);
            return dimension instanceof Integer ? (Integer) dimension : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Method[] methods(Class<?> type) {
        synchronized (ENTRY) {
            if (ENTRY.containsKey(type)) {
                return ENTRY.get(type);
            }
            Method[] found;
            try {
                found = new Method[] {type.getMethod("getPos"), type.getMethod("getDimensionId")};
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                found = null;
            }
            ENTRY.put(type, found);
            return found;
        }
    }
}
