package net.milchmann77.milifi.util;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Der Amboss kostet Erfahrungspunkte statt Level.
 *
 * Minecraft rechnet die Kosten des Ambosses in Leveln (ContainerRepair.
 * maximumCost) und zieht beim Herausnehmen so viele Level ab. Ein Level ist
 * aber umso mehr Punkte wert, je hoeher man steht: 30 Level kosten auf Level 30
 * 1.395 Punkte, auf Level 60 schon 4.140. Hier kostet der Amboss stattdessen
 * die Punkte, die man fuer so viele Level von Level 0 aus braucht - auf jedem
 * Stand gleich viel.
 *
 *   30 Level  =  1.395 Punkte  =  27.900 mB fluessige Erfahrung (20 mB je Punkt)
 *
 * Die Kosten selbst (welche Kombination wie viel kostet, ab wann "Zu teuer!")
 * bleiben, wie Minecraft, Apotheosis oder Anvil Patch sie ausrechnen - nur das
 * Bezahlen und die Anzeige rechnen in Punkten. Der AnvilXpTransformer setzt
 * dazu drei Aufrufe ein:
 *
 *   Ausgabeplatz, canTakeStack:  player.experienceLevel  ->  affordableLevels(player)
 *   Ausgabeplatz, onTake:        player.addExperienceLevel(-kosten)  ->  payLevels(player, -kosten)
 *   GuiRepair:                   "Erfahrungskosten: 30"  ->  "Erfahrungskosten: 1.395 XP" (client/AnvilXpClient)
 *
 * Das gilt fuer jeden Amboss, der Minecrafts Fenster benutzt - auch den von
 * Apotheosis und alle, die ContainerRepair erweitern (Mekanisms Robit) -,
 * fuer den Amboss im Dark-Steel-Fenster und den Enchanter von Ender IO und
 * fuer die Ambossrezepte in JEI.
 */
public final class AnvilXp {

    /** Fluessige Erfahrung je Erfahrungspunkt (Thermal, EnderIO, OpenBlocks, Actually Additions). */
    public static final int MB_PER_POINT = 20;

    /** Hoechstes Level, das hier gerechnet wird - darueber passen die Punkte nicht mehr in ein int. */
    static final int MAX_LEVEL = 21863;

    private AnvilXp() {
    }

    /** Ist die Umstellung an? */
    public static boolean enabled() {
        return Milchmann77ConfigHandler.anvilXpPoints;
    }

    /** Punkte, um von Level 0 auf Level n zu kommen - die Formeln der Erfahrungsleiste von Minecraft. */
    public static long pointsForLevels(int n) {
        if (n <= 0) {
            return 0L;
        }
        long l = Math.min(n, MAX_LEVEL);
        if (l <= 16) {
            return l * l + 6L * l;
        }
        if (l <= 31) {
            return (5L * l * l - 81L * l) / 2L + 360L;
        }
        return (9L * l * l - 325L * l) / 2L + 2220L;
    }

    /** Punkte, die der Balken auf Level n fasst (EntityPlayer.xpBarCap). */
    public static int barCap(int level) {
        if (level >= 30) {
            return 112 + (level - 30) * 9;
        }
        return level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    /** Das hoechste Level, das man mit so vielen Punkten erreicht. */
    public static int levelFor(long points) {
        int low = 0;
        int high = MAX_LEVEL;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (pointsForLevels(mid) <= points) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /** Alle Punkte eines Spielers: seine Level und was im Balken steht. */
    public static long points(EntityPlayer player) {
        int level = Math.max(0, player.experienceLevel);
        float bar = Math.max(0.0F, Math.min(1.0F, player.experience));
        return pointsForLevels(level) + Math.round(bar * barCap(level));
    }

    /** Statt player.experienceLevel im Ausgabeplatz: so viele Level koennte er mit seinen Punkten bezahlen. */
    public static int affordableLevels(EntityPlayer player) {
        return enabled() ? levelFor(points(player)) : player.experienceLevel;
    }

    /** Statt player.addExperienceLevel(levels) beim Herausnehmen - levels ist dort negativ (die Kosten). */
    public static void payLevels(EntityPlayer player, int levels) {
        if (!enabled() || levels >= 0) {
            player.addExperienceLevel(levels);
            return;
        }
        removePoints(player, pointsForLevels(-levels));
    }

    /** Nimmt einem Spieler Punkte weg - Level und Balken stellen sich darauf ein. */
    public static void removePoints(EntityPlayer player, long points) {
        setPoints(player, Math.max(0L, points(player) - Math.max(0L, points)));
    }

    /** Setzt alle Punkte eines Spielers auf diesen Stand. */
    public static void setPoints(EntityPlayer player, long total) {
        total = Math.max(0L, total);
        int level = levelFor(total);
        player.experienceLevel = level;
        player.experience = (float) (total - pointsForLevels(level)) / barCap(level);
        // Auf dem Server: der Client bekommt den neuen Stand mit dem naechsten Tick
        // (EntityPlayerMP.addExperienceLevel setzt dafuer lastExperience zurueck).
        player.addExperienceLevel(0);
    }

    /** Fluessige Erfahrung fuer so viele Level, in mB. */
    public static long mbForLevels(int levels) {
        return pointsForLevels(levels) * MB_PER_POINT;
    }
}
