package net.milchmann77.milifi.util;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Erze nur aus milifis Erzliste: In den Dimensionen der Uebernahme (siehe
 * element/OreTakeover) laesst milifi beim Bevoelkern eines Chunks kein Erz zu,
 * das nicht aus CoFH World kommt - CoFH World erzeugt dort nur noch milifis
 * Eintraege.
 *
 * Abgefangen wird, wer gerade bevoelkert (core/OreGuardTransformer):
 *   - die Weltgeneratoren der Mods in GameRegistry.generateWorld,
 *   - das Bevoelkern durch den Chunk-Generator der Dimension (Chunk.populate),
 *   - in Cubic-Chunks-Welten ruft TSITL dasselbe fuer dessen
 *     Kompatibilitaetsgenerator (push/pop).
 * Setzt einer von ihnen ein Erz (World.setBlockState), bleibt der Block, wie er
 * war. CoFH World und milifis eigener Generator duerfen immer, Bauwerke
 * (MapGenStructure.generateStructure) auch - die Erz-Stalaktiten der
 * Hohlhuegel im Twilight Forest sind kein Erzvorkommen.
 *
 * Erz ist, was im OreDict unter "ore..." steht oder so heisst (oreblock,
 * quartz_ore, ore_metal, aber nicht core) - dieselbe Regel wie bei TSITL.
 */
public final class OreGuard {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String COFH_WORLD = "cofh.cofhworld.init.WorldHandler";
    private static final Pattern ORE_NAME = Pattern.compile("^ore|(^|_)ores?($|_)");
    private static final Map<IBlockState, Boolean> ORES = new ConcurrentHashMap<IBlockState, Boolean>();
    /** Was schon im Log steht: Dimension und Herkunft */
    private static final Set<String> REPORTED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Dimensionen der Uebernahme; leer = aus */
    private static volatile Set<Integer> dimensions = Collections.emptySet();
    /** Mystcraft-Zeitalter und RFTools-Dimensionen wie die Oberwelt (element/OreAges) - solange die Welt laeuft */
    private static volatile Set<Integer> ages = Collections.emptySet();
    /** Herkuenfte, die immer Erze setzen duerfen, ausser CoFH World */
    private static volatile Set<Class<?>> allowed = Collections.emptySet();
    /** Wie viele Threads gerade Erze abfangen - 0: nichts zu tun, der schnelle Weg */
    private static final AtomicInteger BLOCKING = new AtomicInteger();
    private static final ThreadLocal<Frames> FRAMES = new ThreadLocal<Frames>() {
        @Override
        protected Frames initialValue() {
            return new Frames();
        }
    };

    private OreGuard() {
    }

    /** Wer gerade bevoelkert, je Thread als Stapel (Generatoren rufen oft weitere Chunks auf). */
    private static final class Frames {
        int depth;
        boolean[] block = new boolean[16];
        Object[] source = new Object[16];
        boolean counted;

        void push(boolean blocks, Object from) {
            if (depth == block.length) {
                block = java.util.Arrays.copyOf(block, depth * 2);
                source = java.util.Arrays.copyOf(source, depth * 2);
            }
            block[depth] = blocks;
            source[depth] = from;
            depth++;
            recount();
        }

        void pop() {
            if (depth > 0) {
                depth--;
                source[depth] = null;
            }
            recount();
        }

        boolean blocking() {
            return depth > 0 && block[depth - 1];
        }

        private void recount() {
            boolean now = blocking();
            if (now != counted) {
                BLOCKING.addAndGet(now ? 1 : -1);
                counted = now;
            }
        }
    }

    /** Schaltet die Uebernahme fuer diese Dimensionen ein (leer: aus). */
    public static void setDimensions(Set<Integer> dims, Set<Class<?>> allowedSources) {
        dimensions = Collections.unmodifiableSet(new HashSet<Integer>(dims));
        allowed = Collections.unmodifiableSet(new HashSet<Class<?>>(allowedSources));
    }

    /** Die Dimensionen der Uebernahme aus der Config (ohne die Zeitalter). */
    public static Set<Integer> dimensions() {
        return dimensions;
    }

    /** Die Mystcraft-Zeitalter und RFTools-Dimensionen, die gerade wie die Oberwelt gelten (element/OreAges). */
    public static void setAges(Set<Integer> dims) {
        ages = Collections.unmodifiableSet(new HashSet<Integer>(dims));
    }

    public static Set<Integer> ages() {
        return ages;
    }

    public static boolean takeover(int dimension) {
        Set<Integer> dims = dimensions;
        return !dims.isEmpty() && dims.contains(dimension) || ages.contains(dimension);
    }

    public static boolean takeover(World world) {
        return world != null && world.provider != null && takeover(world.provider.getDimension());
    }

    /** Darf diese Herkunft in den Dimensionen der Uebernahme Erze setzen? */
    static boolean allowed(Object source) {
        if (source == null) {
            return false;
        }
        Class<?> type = source.getClass();
        return COFH_WORLD.equals(type.getName()) || allowed.contains(type);
    }

    // ------------------------------------------------------------------ wer bevoelkert

    /** Ab hier bevoelkert source (null: der Chunk-Generator der Dimension) - bis pop(). Auch fuer TSITL. */
    public static void push(World world, Object source) {
        boolean blocks = world != null && !world.isRemote && takeover(world) && !allowed(source);
        FRAMES.get().push(blocks, source);
    }

    /**
     * Ab hier duerfen Erze entstehen, bis pop() - fuer TSITL, wenn es CoFH World
     * selbst erzeugt, und fuer Bauwerke (MapGenStructure, core/OreGuardTransformer).
     */
    public static void pushAllowed() {
        FRAMES.get().push(false, null);
    }

    public static void pop() {
        FRAMES.get().pop();
    }

    /** Statt IWorldGenerator.generate in GameRegistry.generateWorld (core/OreGuardTransformer). */
    public static void generate(IWorldGenerator generator, Random random, int chunkX, int chunkZ, World world,
                                IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        push(world, generator);
        try {
            generator.generate(random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        } finally {
            pop();
        }
    }

    /** Statt IChunkGenerator.populate in Chunk.populate (core/OreGuardTransformer). */
    public static void populate(IChunkGenerator generator, int chunkX, int chunkZ, Chunk chunk) {
        push(chunk.getWorld(), null);
        try {
            generator.populate(chunkX, chunkZ);
        } finally {
            pop();
        }
    }

    /**
     * Am Anfang von World.setBlockState (core/OreGuardTransformer): ein Erz, das
     * gerade nicht entstehen darf, wird zum Block, der schon dasteht - dann
     * aendert setBlockState nichts.
     */
    public static IBlockState filter(World world, BlockPos pos, IBlockState state) {
        if (BLOCKING.get() == 0 || state == null) {
            return state;
        }
        Frames frames = FRAMES.get();
        if (!frames.blocking() || world.isRemote || !takeover(world) || !isOre(state)) {
            return state;
        }
        report(world, frames.source[frames.depth - 1], state);
        return world.getBlockState(pos);
    }

    private static void report(World world, Object source, IBlockState state) {
        int dimension = world.provider.getDimension();
        String from = source == null ? "der Chunk-Generator der Dimension" : source.getClass().getName();
        if (REPORTED.add(dimension + " " + from)) {
            LOG.info("Erze: in Dimension {} setzt {} keine Erze mehr (zuerst {}) - dort zaehlt nur milifis Erzliste.",
                    dimension, from, state);
        }
    }

    // ------------------------------------------------------------------ was ein Erz ist

    /** Erz ist, was im OreDict als "ore..." steht oder so heisst. */
    public static boolean isOre(IBlockState state) {
        Boolean known = ORES.get(state);
        if (known != null) {
            return known;
        }
        Block block = state.getBlock();
        ResourceLocation id = block.getRegistryName();
        String path = id == null ? "" : id.toString();
        path = path.substring(path.indexOf(':') + 1);
        boolean ore = ORE_NAME.matcher(path).find();
        if (!ore) {
            Item item = Item.getItemFromBlock(block);
            if (item != Items.AIR) {
                try {
                    @SuppressWarnings("deprecation")
                    int meta = block.getMetaFromState(state);
                    for (int oreId : OreDictionary.getOreIDs(new ItemStack(item, 1, meta))) {
                        if (OreDictionary.getOreName(oreId).startsWith("ore")) {
                            ore = true;
                            break;
                        }
                    }
                } catch (RuntimeException ignored) {
                    // manche Bloecke moegen keine Metadaten-Abfrage - dann eben kein Erz
                }
            }
        }
        ORES.put(state, ore);
        return ore;
    }
}
