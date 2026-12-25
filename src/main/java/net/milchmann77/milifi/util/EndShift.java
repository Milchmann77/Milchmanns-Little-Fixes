package net.milchmann77.milifi.util;

import java.lang.ref.WeakReference;

import javax.annotation.Nullable;

import com.google.common.base.Predicate;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.cubic.EndPlanetGenerator;
import net.minecraft.block.state.pattern.BlockPattern;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraftforge.event.AttachCapabilitiesEvent;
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
 * (TileEntityEndGateway: von Y=255 abwaerts); ihre Austritte liegen hinter dem Rand des Planeten, falls er weiter als
 * 1024 Bloecke reicht</li>
 * <li>die Plattform, auf der man ankommt: auf der Oberflaeche bei (100, 0)</li>
 * </ul>
 * Das Austrittsportal, die Wegpunkte des Drachen und das Drachenei setzt Vanilla auf den hoechsten Block. Den kennt Cubic
 * Chunks aber nur aus schon erzeugten Wuerfeln - beim ersten Betreten fehlt die Oberkante des Planeten noch, und der
 * Brunnen landete tief im Planeten. {@link #top} hebt diese Abfragen darum mindestens auf die berechnete Oberflaeche.
 * <p>
 * Die Saeulen stellt Vanilla beim Bevoelkern von Y=0 bis 255 auf - auf dem Planeten setzt sie EndPlanetGenerator
 * oben auf die Oberflaeche, {@link #decorate} schaltet sie in den Wuerfeln tief im Planeten ab.
 * <p>
 * Ausserdem bekommt das Ende die Hoehe, die der dickste Ring braucht ({@link #minHeight}, {@link #maxHeight}): Cubic
 * Chunks uebernimmt sonst die der Oberwelt. Die aeusseren Inseln, Endstaedte und Ringe bleiben, wo sie sind. In jeder
 * anderen Welt, und solange das Ende kein Planet ist, ist der Unterschied 0 und alles wie in Vanilla.
 */
public final class EndShift {

    /** Oberkante der Hauptinsel im Vanilla-Ende: Darauf beziehen sich die festen Hoehen des Drachenkampfs. */
    public static final int MAIN_ISLAND_TOP = 64;
    /** Bis zu diesem waagerechten Abstand sucht ein Gateway den Boden auf dem Planeten statt auf den Inseln. */
    private static final double PLANET_AREA = 900.0D;
    /** Ohne Block auf der Oberflaeche. */
    private static final int NONE = Integer.MIN_VALUE;
    /** So viel Platz braucht der Drachenkampf ueber dem Planeten - wie in Vanilla zwischen Hauptinsel und Bauhoehe. */
    private static final int FIGHT_ROOM = 256;
    /** So viel Platz bleibt ueber dem hoechsten Huegel. */
    private static final int HILL_ROOM = 16;
    /** Gateways fuehren in Vanilla 1024 Bloecke weit, die aeusseren Inseln beginnen um 1000: so weit hinter den Planeten. */
    private static final double EXIT_BEYOND_PLANET = 124.0D;
    /** Tiefer als so weit unter der Oberflaeche sucht DragonFightManager das Austrittsportal nicht. */
    private static final int PORTAL_DEPTH = 64;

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

    /** Die Welt des laufenden DragonSpawnManager.process (nur der Server-Thread, ein Aufruf nach dem anderen). */
    private static WeakReference<World> respawn = new WeakReference<World>(null);

    /**
     * Haken am Anfang von DragonSpawnManager$N.process: die Welt fuer respawnY merken - an deren Stellen ist sie kein
     * lebendes Local mehr (ProGuard-Frames, core/EndTransformer.respawn).
     */
    public static void respawnWorld(@Nullable World world) {
        respawn = new WeakReference<World>(world);
    }

    /** Haken beim Wiederbeleben des Drachen: feste Hoehe y aus Vanilla, in der Welt des laufenden process. */
    public static int respawnY(int y) {
        return y(y, respawn.get());
    }

    /** Haken: feste Hoehe y aus Vanilla. */
    public static double y(double y, @Nullable World world) {
        return y + offset(world);
    }

    /** Haken: feste Hoehe y aus Vanilla, in der Welt dieses Wesens (des Drachen). */
    public static double y(double y, @Nullable Entity entity) {
        return entity == null ? y : y + offset(entity.world);
    }

    /**
     * Haken in BiomeEndDecorator.genDecorations: Steht die Saeule in diesem Chunk? Auf dem Planeten nie - dort waeren das
     * die Wuerfel von Y=0 bis 255 tief im Planeten; EndPlanetGenerator stellt sie oben auf die Oberflaeche.
     */
    public static boolean decorate(boolean starts, @Nullable World world) {
        return starts && !planet(world);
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

    /**
     * Haken hinter World.getTopSolidOrLiquidBlock und World.getHeight(BlockPos) im Drachenkampf: Liegt das Ergebnis im
     * Planeten, weil Cubic Chunks dessen Oberkante noch nicht kennt, gilt die berechnete Oberflaeche (darueber der erste
     * freie Block, wie bei Vanilla). Was hoeher liegt (Portal, Saeulen), bleibt.
     */
    public static BlockPos top(@Nullable BlockPos found, @Nullable World world) {
        if (found == null || !planet(world)) {
            return found;
        }
        int top = surfaceTop(found.getX(), found.getZ());
        return top != NONE && found.getY() <= top ? new BlockPos(found.getX(), top + 1, found.getZ()) : found;
    }

    /** Haken wie {@link #top(BlockPos, World)}, in der Welt dieses Wesens (des Drachen). */
    public static BlockPos top(@Nullable BlockPos found, @Nullable Entity entity) {
        return entity == null ? found : top(found, entity.world);
    }

    /**
     * Haken hinter der 1024 in TileEntityEndGateway.findExitPortal: so weit vom Ursprung sucht ein Gateway seinen Austritt.
     * Reicht der Planet weiter, erst hinter seinem Rand - sonst fuehrten die Gateways nur ein Stueck ueber den Planeten
     * statt zu den aeusseren Inseln, und die Suche liefe durch zigtausend Bloecke Endstein.
     */
    public static double exitDistance(double distance, @Nullable World world) {
        return planet(world) ? Math.max(distance, Milchmann77ConfigHandler.endPlanetRadius + planetHills() + EXIT_BEYOND_PLANET)
                : distance;
    }

    /**
     * Haken statt BlockPattern.match in DragonFightManager.findExitPortal: Vanilla sucht das Portal vom hoechsten Block bis
     * Y=0 ab - durch einen grossen Planeten waeren das zigtausend Hoehen, fuer die Cubic Chunks jeden Wuerfel erzeugen
     * muesste. Tief im Planeten liegt kein Portal, dort wird nicht gesucht.
     */
    @Nullable
    public static BlockPattern.PatternHelper match(BlockPattern pattern, World world, BlockPos pos) {
        if (planet(world)) {
            int top = surfaceTop(pos.getX(), pos.getZ());
            if (top != NONE && pos.getY() < top - PORTAL_DEPTH) {
                return null;
            }
        }
        return pattern.match(world, pos);
    }

    /**
     * So weit nach oben und unten braucht das Ende als Planet Platz: fuer den dicksten Ring (EndRings.WORLD_HEIGHT) und
     * fuer den Planeten mit dem Drachenkampf darueber, beide samt ihren hoechsten Huegeln (util/Relief). Auf Wuerfel
     * gerundet.
     */
    public static int worldHeight() {
        int planet = Milchmann77ConfigHandler.endPlanetRadius + Math.max(FIGHT_ROOM, planetHills() + HILL_ROOM);
        int rings = EndRings.WORLD_HEIGHT
                + Relief.bound(Relief.ringHills(Milchmann77ConfigHandler.endHills, EndRings.ringTube(1)));
        return ((Math.max(planet, rings) + 15) >> 4) << 4;
    }

    /** So weit reichen die Huegel des Planeten hoechstens ueber seinen Radius hinaus. */
    private static int planetHills() {
        return Relief.bound(Relief.planetHills(Milchmann77ConfigHandler.endHills, Milchmann77ConfigHandler.endPlanetRadius));
    }

    /**
     * Haken in Cubic Chunks (CommonEventHandler.onWorldAttachCapabilities, beim Laden einer Welt): die untere Grenze der
     * Welt. Fuers Ende als Planet mindestens {@link #worldHeight} tief - Cubic Chunks gaebe ihm sonst die der Oberwelt, und
     * Ringe oder Planet waeren flach abgeschnitten.
     */
    public static int minHeight(int min, @Nullable AttachCapabilitiesEvent<?> event) {
        return rings(event) ? Math.min(min, -worldHeight()) : min;
    }

    /** Haken wie {@link #minHeight}: die obere Grenze, mindestens {@link #worldHeight} hoch. */
    public static int maxHeight(int max, @Nullable AttachCapabilitiesEvent<?> event) {
        return rings(event) ? Math.max(max, worldHeight()) : max;
    }

    /** Wird diese Welt das Ende mit Planet und Ringen, falls Cubic Chunks sie uebernimmt? */
    private static boolean rings(@Nullable AttachCapabilitiesEvent<?> event) {
        Object object = event == null ? null : event.getObject();
        return Milchmann77ConfigHandler.endRings && object instanceof World
                && ((World) object).provider instanceof WorldProviderEnd;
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
