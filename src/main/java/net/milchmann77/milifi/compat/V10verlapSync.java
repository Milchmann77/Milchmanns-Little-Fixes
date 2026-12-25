package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.opencubicchunks.cubicchunks.api.world.ICubicWorld;
import io.github.opencubicchunks.cubicchunks.core.CubicChunksConfig;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.EndShift;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * V10verlap versetzt einen in die naechste Dimension, wenn man ueber maxY steigt (nach "upper") oder unter minY faellt
 * (nach "lower") - Werte je Dimension aus config/V10verlap.cfg. Mit Cubic Chunks traegt milifi sie selbst ein, wenn eine
 * Welt startet: fuer jede verlinkte Dimension so viele Bloecke (Config, 1600) ueber dem Baulimit und unter dem Boden der
 * Welt, mit den Hoehen, die die Welten wirklich haben - das Ende samt Planet (util/EndShift). Eine Dimension, die noch
 * nicht geladen ist, rechnet mit der Hoehe der Oberwelt: die gibt Cubic Chunks ihr beim ersten Laden. Gesetzt wird in der
 * Config, die V10verlap gerade geladen hat, die Datei wird gleich gespeichert. Welten ohne Cubic Chunks bleiben, wie sie
 * sind.
 * <p>
 * Dazu der Void-Schaden ({@link #voidY}, Haken aus core/FallDamageTransformer): In einer Dimension, die V10verlap nach
 * unten verlinkt, faengt er erst 64 Bloecke (Config) unter dessen minY an statt 64 unter dem Boden der Welt - sonst stirbt
 * man auf dem Weg in die naechste Dimension. Die Grenzen kommen aus V10verlap selbst und werden alle paar Sekunden
 * nachgelesen, falls jemand per /v10verlap neu verlinkt.
 * <p>
 * V10verlap ist kein Abhaengigkeit von milifi: alles ueber Reflexion, ohne V10verlap passiert nichts.
 */
public final class V10verlapSync {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String MOD = "de.v10lator.v10verlap";
    private static final String NONE = "none";
    /** Alle so viele Ticks die Links aus V10verlap nachlesen. */
    private static final int REFRESH = 100;
    private static final V10verlapSync TICKS = new V10verlapSync();

    /** Dimensionen mit Link nach unten und die Hoehe, unter der dort die Leere schadet. */
    private static volatile Floors floors = Floors.NONE;

    private int ticks;

    private V10verlapSync() {
    }

    /**
     * Nach dem Serverstart (FMLServerStartedEvent): V10verlap hat seine Config geladen und um die geladenen Dimensionen
     * ergaenzt, die Welten kennen ihre Hoehe. Noch hat sich nichts bewegt.
     */
    public static void started() {
        floors = Floors.NONE;
        Object mod = mod();
        if (mod == null) {
            return;
        }
        try {
            Object manager = mod.getClass().getField("configManager").get(mod);
            if (manager == null) {
                return;
            }
            Configuration config = (Configuration) manager.getClass().getMethod("getLockedConfig").invoke(manager);
            List<String> changed;
            try {
                changed = Milchmann77ConfigHandler.v10verlapHeights && Loader.isModLoaded("cubicchunks")
                        ? apply(config, Cubic::heights) : Collections.<String>emptyList();
                if (config.hasChanged()) {
                    config.save();
                }
                floors = Floors.of(config);
            } finally {
                manager.getClass().getMethod("releaseLock").invoke(manager);
            }
            if (!changed.isEmpty()) {
                // V10verlap merkt sich die Hoehen - neu lesen lassen
                clear(mod, "minCache");
                clear(mod, "maxCache");
                LOG.info("V10verlap: Grenzen fuer {} auf {} Bloecke ueber dem Baulimit und unter dem Boden von Cubic Chunks "
                        + "gesetzt (V10verlap.cfg).", String.join(", ", changed), Milchmann77ConfigHandler.v10verlapMargin);
            }
            MinecraftForge.EVENT_BUS.register(TICKS);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("V10verlap: Config nicht erreichbar - Hoehen und Void-Schaden bleiben, wie sie sind.", e);
        }
    }

    /**
     * maxY und minY der verlinkten Dimensionen; heights: Boden und Baulimit je Dimension (null: keine Cubic-Chunks-Welt).
     * Liefert die geaenderten Dimensionen.
     */
    static List<String> apply(Configuration config, IntFunction<int[]> heights) {
        List<String> changed = new ArrayList<>();
        int margin = Milchmann77ConfigHandler.v10verlapMargin;
        for (String name : new ArrayList<>(config.getCategoryNames())) {
            int dimension;
            try {
                dimension = Integer.parseInt(name.trim());
            } catch (NumberFormatException e) {
                continue;
            }
            ConfigCategory category = config.getCategory(name);
            boolean up = linked(category, "upper");
            boolean down = linked(category, "lower");
            if (!up && !down) {
                continue;
            }
            int[] limits = heights.apply(dimension);
            if (limits == null) {
                continue;
            }
            boolean change = up && set(config, name, "maxY", limits[1] + margin);
            change |= down && set(config, name, "minY", limits[0] - margin);
            if (change) {
                changed.add("DIM" + dimension);
            }
        }
        return changed;
    }

    private static boolean linked(ConfigCategory category, String key) {
        Property property = category.get(key);
        return property != null && !NONE.equals(property.getString().trim());
    }

    private static boolean set(Configuration config, String category, String key, int value) {
        Property property = config.get(category, key, value);
        if (property.getInt(value - 1) == value) {
            return false;
        }
        property.set(value);
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Haken in Entity.onEntityUpdate (core/FallDamageTransformer): unter welcher Hoehe die Leere schadet. Vanilla: 64
     * unter Y=0, Cubic Chunks: 64 unter dem Boden der Welt. In einer Dimension, die V10verlap nach unten verlinkt, erst 64
     * (Config) unter dessen minY - aber nie hoeher als ohne milifi.
     */
    public static double voidY(double y, @Nullable Entity entity) {
        Floors current = floors;
        if (current.dimensions.length == 0 || entity == null || entity.world == null) {
            return y;
        }
        int dimension = entity.world.provider.getDimension();
        int[] dimensions = current.dimensions;
        for (int index = 0; index < dimensions.length; index++) {
            if (dimensions[index] == dimension) {
                return Math.min(y, current.heights[index]);
            }
        }
        return y;
    }

    /** Links aus V10verlap nachlesen - aus seinen Zwischenspeichern, im Server-Thread wie V10verlap selbst. */
    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++this.ticks < REFRESH) {
            return;
        }
        this.ticks = 0;
        Object mod = mod();
        if (mod == null) {
            return;
        }
        try {
            floors = Floors.of(map(mod, "lowerCache"), map(mod, "minCache"));
        } catch (ReflectiveOperationException | RuntimeException e) {
            // bleibt beim letzten Stand
        }
    }

    @Nullable
    private static Object mod() {
        if (!Loader.isModLoaded(MOD)) {
            return null;
        }
        ModContainer container = Loader.instance().getIndexedModList().get(MOD);
        return container == null ? null : container.getMod();
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, Integer> map(Object mod, String name) throws ReflectiveOperationException {
        Field field = mod.getClass().getField(name);
        return (Map<Integer, Integer>) field.get(mod);
    }

    private static void clear(Object mod, String name) throws ReflectiveOperationException {
        Map<Integer, Integer> map = map(mod, name);
        if (map != null) {
            map.clear();
        }
    }

    /** Dimensionen mit Link nach unten und die Hoehe, unter der dort die Leere schadet. */
    static final class Floors {

        static final Floors NONE = new Floors(new int[0], new double[0]);

        final int[] dimensions;
        final double[] heights;

        private Floors(int[] dimensions, double[] heights) {
            this.dimensions = dimensions;
            this.heights = heights;
        }

        /** Aus der Config von V10verlap. */
        static Floors of(Configuration config) {
            int depth = Milchmann77ConfigHandler.v10verlapVoid;
            if (depth < 0) {
                return NONE;
            }
            List<int[]> found = new ArrayList<>();
            for (String name : config.getCategoryNames()) {
                ConfigCategory category = config.getCategory(name);
                Property min = category.get("minY");
                if (!linked(category, "lower") || min == null) {
                    continue;
                }
                try {
                    found.add(new int[] {Integer.parseInt(name.trim()), min.getInt(0)});
                } catch (NumberFormatException e) {
                    // keine Dimension
                }
            }
            return of(found, depth);
        }

        /** Aus den Zwischenspeichern von V10verlap: Link nach unten (null: keiner) und minY je Dimension. */
        static Floors of(@Nullable Map<Integer, Integer> lower, @Nullable Map<Integer, Integer> min) {
            int depth = Milchmann77ConfigHandler.v10verlapVoid;
            if (depth < 0 || lower == null || min == null) {
                return NONE;
            }
            List<int[]> found = new ArrayList<>();
            for (Map.Entry<Integer, Integer> entry : lower.entrySet()) {
                Integer limit = min.get(entry.getKey());
                if (entry.getKey() != null && entry.getValue() != null && limit != null) {
                    found.add(new int[] {entry.getKey(), limit});
                }
            }
            return of(found, depth);
        }

        private static Floors of(List<int[]> found, int depth) {
            if (found.isEmpty()) {
                return NONE;
            }
            int[] dimensions = new int[found.size()];
            double[] heights = new double[found.size()];
            for (int index = 0; index < dimensions.length; index++) {
                dimensions[index] = found.get(index)[0];
                heights[index] = (double) found.get(index)[1] - depth;
            }
            return new Floors(dimensions, heights);
        }
    }

    /** Hoehen aus Cubic Chunks - eigene Klasse, damit sie ohne Cubic Chunks nie geladen wird. */
    private static final class Cubic {

        private Cubic() {
        }

        /** Boden und Baulimit einer Dimension; null, wenn sie keine Cubic-Chunks-Welt ist oder wird. */
        @Nullable
        static int[] heights(int dimension) {
            World world = DimensionManager.getWorld(dimension);
            if (world != null) {
                return cubic(world) ? new int[] {((ICubicWorld) world).getMinHeight(), ((ICubicWorld) world).getMaxHeight()}
                        : null;
            }
            World overworld = DimensionManager.getWorld(0);
            if (overworld == null || !cubic(overworld) || CubicChunksConfig.isDimensionExcluded(dimension)) {
                return null;
            }
            int min = ((ICubicWorld) overworld).getMinHeight();
            int max = ((ICubicWorld) overworld).getMaxHeight();
            if (dimension == 1 && Milchmann77ConfigHandler.endRings) {
                int end = EndShift.worldHeight();
                min = Math.min(min, -end);
                max = Math.max(max, end);
            }
            return new int[] {min, max};
        }

        private static boolean cubic(World world) {
            return ((ICubicWorld) world).isCubicWorld();
        }
    }
}
