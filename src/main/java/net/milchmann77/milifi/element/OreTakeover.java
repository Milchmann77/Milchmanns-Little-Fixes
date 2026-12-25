package net.milchmann77.milifi.element;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.OreGuard;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Erze nur aus milifis Erzliste - in den Dimensionen aus der Config (Vorgabe:
 * Oberwelt, Nether, End), dazu in den Dimensionen wie die Oberwelt
 * (overworldLike), wenn die Oberwelt dabei ist. Dort entsteht ein Erz nur noch, wenn es in
 * config/cofh/world/milifi_erze.json steht (OreBalance):
 *   - Eintraege anderer CoFH-World-Dateien, die Erze setzen, gelten dort nicht
 *     mehr (ihre Dimensionsliste wird angepasst, auch nach jedem Neuladen von
 *     CoFH World). Eintraege ohne Erz (Erde, Kies, Granit ...) bleiben.
 *   - Minecrafts eigene Erze (Kohle, Eisen ... Quarz) gibt es dort nicht mehr.
 *   - Die Weltgeneratoren der Mods und der Chunk-Generator setzen dort keine
 *     Erze mehr (util/OreGuard, in Cubic-Chunks-Welten zusammen mit TSITL).
 * Mystcraft-Zeitalter und RFTools-Dimensionen kommen beim Laden dazu, wie die Oberwelt (OreAges).
 * Die Vanilla-Erze kommen aus 00_minecraft.json in milifis Datei (OreBalance),
 * alle anderen brauchen eine Menge in der Liste. Ohne CoFH World bleibt alles,
 * wie es ist.
 */
public final class OreTakeover {

    static final String COFH_HANDLER = "cofh.cofhworld.init.WorldHandler";
    static final String DISTRIBUTION = "cofh.cofhworld.world.distribution.Distribution";
    static final String RESTRICTION = "cofh.cofhworld.world.IConfigurableFeatureGenerator$GenRestriction";
    private static final String WEIGHTED_BLOCK = "cofh.cofhworld.util.random.WeightedBlock";
    /** So beginnen milifis eigene Eintraege (milifi_erz_, milifi_vanilla_, milifi_<element>). */
    static final String OWN_PREFIX = "milifi_";

    private static final Set<OreGenEvent.GenerateMinable.EventType> VANILLA_ORES = EnumSet.of(
            OreGenEvent.GenerateMinable.EventType.COAL, OreGenEvent.GenerateMinable.EventType.DIAMOND,
            OreGenEvent.GenerateMinable.EventType.EMERALD, OreGenEvent.GenerateMinable.EventType.GOLD,
            OreGenEvent.GenerateMinable.EventType.IRON, OreGenEvent.GenerateMinable.EventType.LAPIS,
            OreGenEvent.GenerateMinable.EventType.QUARTZ, OreGenEvent.GenerateMinable.EventType.REDSTONE);

    private static Logger log;
    private static boolean listening;
    private static boolean callback;
    private static boolean agesListening;

    private OreTakeover() {
    }

    /** Die Dimensionen aus der Config. */
    public static Set<Integer> configured() {
        Set<Integer> dims = new LinkedHashSet<Integer>();
        int[] list = Milchmann77ConfigHandler.oreTakeoverDimensions;
        if (list != null) {
            for (int dim : list) {
                dims.add(dim);
            }
        }
        return dims;
    }

    /**
     * Die Dimensionen wie die Oberwelt aus der Config, je mit dem Faktor fuer ihre
     * Mengen: 1, in der Mining World von Aroma1997's Dimensional World deren
     * oreGenMultiplier - sie bleibt die reichere. Oberwelt, Nether und End nicht.
     */
    public static Map<Integer, Integer> overworldLike(Logger logger) {
        Map<Integer, Integer> like = new LinkedHashMap<Integer, Integer>();
        int[] list = Milchmann77ConfigHandler.oreOverworldLikeDimensions;
        if (list == null || list.length == 0) {
            return like;
        }
        int[] mining = aromaMiningWorld();
        List<String> names = new ArrayList<String>();
        for (int dim : list) {
            if (dim == OreBalance.OVERWORLD || dim == OreBalance.NETHER || dim == OreBalance.END) {
                logger.warn("Erze: {} steht unter den Dimensionen wie die Oberwelt - uebergangen.",
                        OreBalance.dimensionName(dim));
                continue;
            }
            if (like.containsKey(dim)) {
                continue;
            }
            int factor = mining != null && dim == mining[0] ? Math.max(1, mining[1]) : 1;
            like.put(dim, factor);
            names.add(dim + " (" + typeName(dim) + (factor > 1 ? ", Mengen mal " + factor : "") + ")");
        }
        if (!names.isEmpty()) {
            logger.info("Erze: wie die Oberwelt - Dimension {}.", String.join(", ", names));
        }
        return like;
    }

    /** Die Mining World von Aroma1997's Dimensional World: {Dimension, oreGenMultiplier} - null ohne die Mod. */
    static int[] aromaMiningWorld() {
        if (!Loader.isModLoaded("aroma1997sdimension")) {
            return null;
        }
        try {
            Class<?> config = Class.forName("aroma1997.world.Config");
            Object instance = config.getField("INSTANCE").get(null);
            return new int[] {config.getField("dimensionid").getInt(instance),
                    config.getField("oreGenMultiplier").getInt(instance)};
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Der Name der Dimension, wie ihre Mod sie angemeldet hat - oder dass es sie (noch) nicht gibt. */
    private static String typeName(int dim) {
        try {
            if (DimensionManager.isDimensionRegistered(dim)) {
                return DimensionManager.getProviderType(dim).getName();
            }
        } catch (RuntimeException e) {
            // dann eben ohne Namen
        }
        return "nicht angemeldet";
    }

    /** Nach OreBalance: die Uebernahme gilt, wenn milifi_erze.json dafuer geschrieben ist. */
    static void activate(Set<Integer> dims, Logger logger) {
        log = logger;
        Set<Class<?>> allowed = Collections.<Class<?>>singleton(ElementWorldGen.Generator.class);
        OreGuard.setDimensions(dims, allowed);
        if (dims.isEmpty()) {
            return;
        }
        if (!listening) {
            MinecraftForge.ORE_GEN_BUS.register(new VanillaFilter());
            listening = true;
        }
        // Mystcraft-Zeitalter und RFTools-Dimensionen wie die Oberwelt - nur, wenn die Oberwelt zur Uebernahme gehoert
        if (dims.contains(OreBalance.OVERWORLD) && !agesListening) {
            OreAges.setup(logger);
            MinecraftForge.EVENT_BUS.register(OreAges.class);
            agesListening = true;
        }
        log.info("Erze: in Dimension {} entstehen Erze nur noch aus {} (Erzuebernahme).", join(dims), OreBalance.FILE_NAME);
    }

    /** Nach dem Laden von CoFH World (milifi laedt als Letztes): fremde Erzeintraege aus den Dimensionen nehmen. */
    public static void loadComplete() {
        if (OreGuard.dimensions().isEmpty() || !Loader.isModLoaded("cofhworld")) {
            return;
        }
        restrictCofh();
        if (!callback) {
            try {
                Class.forName(COFH_HANDLER).getMethod("registerReloadCallback", Runnable.class)
                        .invoke(null, (Runnable) OreTakeover::restrictCofh);
                callback = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                log.warn("Erze: CoFH World meldet sein Neuladen nicht - nach /cofh world reload gelten fremde Erzeintraege "
                        + "wieder ueberall.", e);
            }
        }
    }

    /** Fremde Eintraege mit Erzen: in den Dimensionen der Uebernahme nicht mehr. */
    static void restrictCofh() {
        Set<Integer> dims = OreGuard.dimensions();
        if (dims.isEmpty()) {
            return;
        }
        try {
            Class<?> distribution = Class.forName(DISTRIBUTION);
            Class<?> restrictionType = Class.forName(RESTRICTION);
            Field restriction = field(distribution, "dimensionRestriction");
            Field dimensions = field(distribution, "dimensions");
            Method featureName = distribution.getMethod("getFeatureName");
            Object none = enumValue(restrictionType, "NONE");
            Object blacklist = enumValue(restrictionType, "BLACKLIST");
            Object whitelist = enumValue(restrictionType, "WHITELIST");
            List<?> features = (List<?>) Class.forName(COFH_HANDLER).getMethod("getFeatures").invoke(null);
            Set<String> changed = new TreeSet<String>();
            for (Object feature : features) {
                if (!distribution.isInstance(feature)) {
                    continue;
                }
                String name = String.valueOf(featureName.invoke(feature));
                if (name.startsWith(OWN_PREFIX) || !placesOres(feature)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Set<Integer> set = (Set<Integer>) dimensions.get(feature);
                Object current = restriction.get(feature);
                if (current == none) {
                    restriction.set(feature, blacklist);
                    set.clear();
                    set.addAll(dims);
                } else if (current == blacklist) {
                    set.addAll(dims);
                } else if (current == whitelist) {
                    set.removeAll(dims);
                } else {
                    continue;
                }
                changed.add(name);
            }
            log.info("Erze: {} Eintraege anderer CoFH-World-Dateien setzen in Dimension {} keine Erze mehr: {}",
                    changed.size(), join(dims), changed);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log.error("Erze: Die Eintraege von CoFH World liessen sich nicht anpassen - deren Erze entstehen weiter.", e);
        }
        // nach jedem (Neu-)Laden von CoFH World: die Zeitalter und RFTools-Dimensionen wieder eintragen
        OreAges.reapply();
    }

    // ------------------------------------------------------------------ setzt ein Eintrag Erze?

    /** Steckt irgendwo im Eintrag (Generator, Listen, Untereintraege) ein Erz? */
    static boolean placesOres(Object feature) {
        List<IBlockState> states = new ArrayList<IBlockState>();
        collect(feature, states, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()), 0);
        for (IBlockState state : states) {
            if (OreGuard.isOre(state)) {
                return true;
            }
        }
        return false;
    }

    private static void collect(Object value, List<IBlockState> states, Set<Object> seen, int depth) {
        if (value == null || depth > 6 || !seen.add(value)) {
            return;
        }
        Class<?> type = value.getClass();
        if (WEIGHTED_BLOCK.equals(type.getName())) {
            states.addAll(statesOf(value));
            return;
        }
        if (value instanceof Collection) {
            for (Object entry : (Collection<?>) value) {
                collect(entry, states, seen, depth + 1);
            }
            return;
        }
        if (value instanceof Map) {
            for (Object entry : ((Map<?, ?>) value).values()) {
                collect(entry, states, seen, depth + 1);
            }
            return;
        }
        if (type.isArray()) {
            if (!type.getComponentType().isPrimitive()) {
                for (int i = 0; i < Array.getLength(value); i++) {
                    collect(Array.get(value, i), states, seen, depth + 1);
                }
            }
            return;
        }
        // nur in die Eintraege und Generatoren von CoFH World hinein, nicht in Minecraft
        if (!type.getName().startsWith("cofh.cofhworld.")) {
            return;
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    collect(field.get(value), states, seen, depth + 1);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // dieses Feld nicht
                }
            }
        }
    }

    /** Die Zustaende eines WeightedBlock: genau einer, ein Meta oder (Meta -1) alle. */
    @SuppressWarnings("deprecation")
    private static List<IBlockState> statesOf(Object weighted) {
        try {
            Class<?> type = weighted.getClass();
            Object state = type.getField("state").get(weighted);
            if (state instanceof IBlockState) {
                return Collections.singletonList((IBlockState) state);
            }
            Block block = (Block) type.getField("block").get(weighted);
            if (block == null) {
                return Collections.emptyList();
            }
            int meta = type.getField("metadata").getInt(weighted);
            if (meta < 0) {
                return new ArrayList<IBlockState>(block.getBlockState().getValidStates());
            }
            return Collections.singletonList(block.getStateFromMeta(meta));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Collections.emptyList();
        }
    }

    // ------------------------------------------------------------------ Hilfen

    static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static Object enumValue(Class<?> type, String name) {
        return Enum.valueOf((Class) type, name);
    }

    static String join(Collection<Integer> dims) {
        StringBuilder out = new StringBuilder();
        for (Integer dim : dims) {
            out.append(out.length() == 0 ? "" : ", ").append(dim);
        }
        return out.toString();
    }

    /** Minecrafts eigene Erze: in den Dimensionen der Uebernahme nicht. */
    public static final class VanillaFilter {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onGenerateMinable(OreGenEvent.GenerateMinable event) {
            if (VANILLA_ORES.contains(event.getType()) && OreGuard.takeover(event.getWorld())) {
                event.setResult(Event.Result.DENY);
            }
        }
    }
}
