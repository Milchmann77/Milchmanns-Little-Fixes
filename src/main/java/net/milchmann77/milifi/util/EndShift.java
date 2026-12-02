package net.milchmann77.milifi.util;

import javax.annotation.Nullable;

import com.google.common.base.Predicate;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.cubic.EndPlanetGenerator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraftforge.fml.common.Loader;

/**
 * Der Drachenkampf oben auf dem Planeten (compat/cubic/EndPlanetGenerator): Der Planet hat seinen Mittelpunkt bei 0/0/0,
 * seine Oberkante liegt also auf Y = Radius statt wie die der Hauptinsel auf Y=64. Alles, was Vanilla fuer den Kampf
 * auf feste Hoehen setzt, ruecken diese Haken (core/EndTransformer) um den Unterschied nach oben:
 * <ul>
 * <li>Obsidiansaeulen samt Kristallen, Gittern und dem Bereich, den sie freiraeumen (WorldGenSpikes), auch beim
 * Wiederbeleben des Drachen (DragonSpawnManager), und die Kaesten, in denen DragonFightManager die Kristalle zaehlt</li>
 * <li>der Drache selbst (0, 128, 0), die Mitte, um die herum Spieler zum Kampf gehoeren (192 Bloecke), und die Hoehe,
 * nach der er beim Abheben und Anfliegen seine Wegpunkte waehlt (105)</li>
 * <li>die End-Gateways (Y=75) und die Suche nach dem Boden, wenn man von den aeusseren Inseln zurueckkommt
 * (TileEntityEndGateway: von Y=255 abwaerts)</li>
 * <li>die Plattform, auf der man ankommt: auf der Oberflaeche bei (100, 0)</li>
 * </ul>
 * Das Austrittsportal, die Wegpunkte des Drachen und das Drachenei setzt Vanilla ohnehin auf den hoechsten Block, die
 * brauchen nichts. Die aeusseren Inseln, Endstaedte und Ringe bleiben, wo sie sind. In jeder anderen Welt, und solange das
 * Ende kein Planet ist, ist der Unterschied 0 und alles wie in Vanilla.
 */
public final class EndShift {

    /** Oberkante der Hauptinsel im Vanilla-Ende: Darauf beziehen sich die festen Hoehen des Drachenkampfs. */
    public static final int MAIN_ISLAND_TOP = 64;
    /** Bis zu diesem waagerechten Abstand sucht ein Gateway den Boden auf dem Planeten statt auf den Inseln. */
    private static final double PLANET_AREA = 900.0D;
    /** Ohne Block auf der Oberflaeche. */
    private static final int NONE = Integer.MIN_VALUE;

    private static Boolean cubic;

    private EndShift() {
    }

    /** Ist diese Welt das Ende als Planet? Genau dann huellt EndPlanetGenerator den Generator ein. */
    public static boolean planet(@Nullable World world) {
        if (world == null || !Milchmann77ConfigHandler.endRings || !(world.provider instanceof WorldProviderEnd)) {
            return false;
        }
        if (cubic == null) {
            cubic = Loader.isModLoaded("cubicchunks");
        }
        return cubic && EndPlanetGenerator.isCubic(world);
    }

    /** Um so viel liegt der Drachenkampf hoeher als im Vanilla-Ende: von der Oberkante der Hauptinsel auf die des Planeten. */
    public static int offset(@Nullable World world) {
        return planet(world) ? Milchmann77ConfigHandler.endPlanetRadius - MAIN_ISLAND_TOP : 0;
    }

    /** Haken: feste Hoehe y aus Vanilla. */
    public static int y(int y, @Nullable World world) {
        return y + offset(world);
    }

    /** Haken: feste Hoehe y aus Vanilla. */
    public static double y(double y, @Nullable World world) {
        return y + offset(world);
    }

    /** Haken: feste Hoehe y aus Vanilla, in der Welt dieses Wesens (des Drachen). */
    public static double y(double y, @Nullable Entity entity) {
        return entity == null ? y : y + offset(entity.world);
    }

    /** Haken: Kasten ueber einer Saeule, in dem DragonFightManager die Kristalle sucht (Vanilla: Y=0 bis 256). */
    public static AxisAlignedBB box(AxisAlignedBB box, @Nullable World world) {
        int offset = offset(world);
        return offset == 0 ? box : box.offset(0.0D, offset, 0.0D);
    }

    /** Haken statt EntitySelectors.withinRange: wer zum Kampf gehoert, gemessen um die verschobene Mitte. */
    public static Predicate<Entity> fightRange(final double x, final double y, final double z, final double range) {
        final double limit = range * range;
        return entity -> entity != null && entity.getDistanceSq(x, y + offset(entity.world), z) <= limit;
    }

    /** Haken: Ankunft im Ende. Auf dem Planeten direkt auf der Oberflaeche, dort setzt Vanilla die Obsidianplattform hin. */
    public static BlockPos spawn(BlockPos vanilla, @Nullable World world) {
        if (!planet(world)) {
            return vanilla;
        }
        int top = surfaceTop(vanilla.getX(), vanilla.getZ());
        // Plattform einen Block ueber dem obersten Block, man selbst steht darauf
        return top == NONE ? vanilla.up(offset(world)) : new BlockPos(vanilla.getX(), top + 2, vanilla.getZ());
    }

    /** Haken: Ab welcher Hoehe ein Gateway abwaerts nach Boden sucht (Vanilla: 255). Ueber dem Planeten weiter oben. */
    public static int scanTop(int top, @Nullable World world, @Nullable BlockPos pos) {
        if (pos == null || !planet(world)) {
            return top;
        }
        double x = pos.getX() + 0.5D;
        double z = pos.getZ() + 0.5D;
        return x * x + z * z < PLANET_AREA * PLANET_AREA ? top + offset(world) : top;
    }

    /** Oberster Block des Planeten in dieser Saeule, gemessen an den Blockmitten wie in EndPlanetGenerator. */
    private static int surfaceTop(int x, int z) {
        double radius = Milchmann77ConfigHandler.endPlanetRadius;
        double px = x + 0.5D;
        double pz = z + 0.5D;
        double rest = radius * radius - px * px - pz * pz;
        return rest < 0.25D ? NONE : (int) Math.floor(Math.sqrt(rest) - 0.5D);
    }
}
