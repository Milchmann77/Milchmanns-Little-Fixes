package net.milchmann77.milifi.compat.cubic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.opencubicchunks.cubicchunks.api.util.Box;
import io.github.opencubicchunks.cubicchunks.api.world.ICube;
import io.github.opencubicchunks.cubicchunks.api.world.ICubicWorld;
import io.github.opencubicchunks.cubicchunks.api.worldgen.CubePrimer;
import io.github.opencubicchunks.cubicchunks.api.worldgen.ICubeGenerator;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.EndRings;
import net.milchmann77.milifi.util.EndShift;
import net.milchmann77.milifi.util.Relief;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeEndDecorator;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorEnd;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenSpikes;

/**
 * Das Ende als Planet mit Ringen, wenn es eine Cubic-Chunks-Welt ist - Kugel und Ringe reichen weit ueber Y=0 bis 255
 * hinaus. core/EndTransformer gibt WorldProviderEnd dafuer createCubeGenerator: Dort fragt Cubic Chunks nach dem
 * Generator der Dimension und bekommt diesen hier, der den von Cubic Chunks (das Vanilla-Ende in Wuerfeln) einhuellt.
 * <ul>
 * <li>Mitte: statt der Hauptinsel eine Kugel aus Endstein mit dem Mittelpunkt genau bei 0/0/0 (zwischen den acht
 * Bloecken um den Ursprung), ihr Radius steht in der Config. Der Drachenkampf liegt oben auf ihr: Saeulen, Portal,
 * Gateways und die Plattform, auf der man ankommt (util/EndShift).</li>
 * <li>Ab 900 Bloecken bis zur ersten Leere (370.728): die aeusseren Inseln von Vanilla mit Endstaedten und
 * Chorus-Pflanzen, auf ihrer gewohnten Hoehe. Vanillas Hauptinsel raeumt dieser Generator weg, die Kugel tritt an ihre
 * Stelle.</li>
 * <li>Wo im fehlerhaften Vanilla-Ende die Inseln wiederkommen, steht ein Torus: Ring k von 524.288 * sqrt(k) bis
 * 524.288 * sqrt(k + 1/2) Bloecke (util/EndRings), sein Querschnitt ein Kreis, so breit wie der Ring und genauso hoch,
 * mit der Mitte auf dem Aequator des Planeten (Y=0). Der erste ist fast 118.000 Bloecke dick, nach aussen werden sie
 * schmaler. Dazwischen ist Leere. Je nach Config ist ein Torus massiver Endstein oder voller schwebender Endinseln: Lagen
 * aus Vanillas Inselgelaende, je 128 Bloecke hoch und jede um den goldenen Winkel weiter um die y-Achse gedreht, damit
 * sie nicht gleich aussehen. Die Lage um Y=0 liegt genau wie im fehlerhaften Vanilla-Ende.</li>
 * <li>Mit Huegelhoehe in der Config sind Planet und Ringe nicht vollkommen rund: Hochlaender, Becken, Huegel und Krater
 * (util/Relief). Die Runde um den Nordpol mit dem Drachenkampf bleibt glatt.</li>
 * </ul>
 * Bevoelkert wird ueberall ueber den Generator von Cubic Chunks: So kommen auch in die Ringe die Erze (CoFH World mit
 * milifis Erzliste fuer Y=0 bis 255, TSITL fuer alle anderen Hoehen), Chorus-Pflanzen und Endermen. Nur die
 * Obsidiansaeulen setzt dieser Generator selbst: Vanilla stellt sie beim Bevoelkern von Y=0 bis 255 auf, und diese
 * Wuerfel liegen tief im Planeten und werden nie geladen (core/EndTransformer schaltet das dort ab). Gilt fuer neue
 * Wuerfel. Wird nur geladen, wenn Cubic Chunks da ist.
 */
public final class EndPlanetGenerator implements ICubeGenerator {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Bis hierhin raeumt der Generator das Vanilla-Gelaende weg: die Hauptinsel; die aeusseren Inseln beginnen um 936. */
    static final double ISLANDS_FROM = 900.0D;
    /** Hoehe des Planetenmittelpunkts und der Mitte der Ringquerschnitte: der Aequator. */
    static final double CENTER_Y = 0.0D;
    /** Wuerfelhoehen mit Vanilla-Gelaende: Y=0 bis 255. */
    private static final int VANILLA_CUBES = 16;
    /** Hoehe einer Insellage: so hoch ist Vanillas Endgelaende (Y=0 bis 127). */
    private static final int LAYER = 128;
    /** Drehung von Lage zu Lage. */
    private static final double GOLDEN_ANGLE = Math.PI * (3.0D - Math.sqrt(5.0D));
    /** So viele Chunks Inselgelaende werden vorgehalten, je 4 KB. */
    private static final int ISLAND_CACHE = 2048;
    /** Ueber ihrer Spitze raeumt eine Saeule noch so hoch frei (WorldGenSpikes). */
    private static final int SPIKE_CLEARING = 10;
    /** Die Saeulen stehen im Kreis von 42 Bloecken um die Mitte: ihre Wuerfel liegen in diesen Chunks um 0/0. */
    private static final int SPIKE_CHUNKS = 4;

    private final ICubeGenerator vanilla;
    private final double radius;
    /** Liefert das Inselgelaende fuer gefuellte Ringe; null bei massiven Ringen. */
    @Nullable
    private final ChunkGeneratorEnd islands;
    /** Huegel und Krater; null, wenn Planet und Ringe vollkommen rund sind. */
    @Nullable
    private final Relief relief;
    @Nullable
    private final Relief.Planet planetRelief;
    private final double hills;
    /** So weit kann ein Ring mit seinen Huegeln ueber seinen Bereich hinausreichen. */
    private final int ringReach;
    private final Map<Integer, Relief.Ring> ringReliefs = new HashMap<>();
    private final double[] planetSpan = new double[2];
    private final IBlockState endStone = Blocks.END_STONE.getDefaultState();
    private final IBlockState air = Blocks.AIR.getDefaultState();
    /** Inselgelaende je Chunk: ein Bit je Block in Y=0 bis 127, Index ((x * 16 + z) * 128 + y). */
    private final Map<Long, long[]> islandCache = new LinkedHashMap<Long, long[]>(256, 0.75F, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, long[]> eldest) {
            return this.size() > ISLAND_CACHE;
        }
    };

    private EndPlanetGenerator(ICubeGenerator vanilla, double radius, @Nullable ChunkGeneratorEnd islands,
            @Nullable Relief relief, double hills) {
        this.vanilla = vanilla;
        this.radius = radius;
        this.islands = islands;
        this.relief = relief;
        this.hills = hills;
        this.planetRelief = relief == null ? null : relief.planet(radius, Relief.planetHills(hills, radius));
        this.ringReach = relief == null ? 0 : Relief.bound(hills);
    }

    /** Ist diese Welt eine Cubic-Chunks-Welt? Fuer util/EndShift, das ohne Cubic Chunks auskommen muss. */
    public static boolean isCubic(World world) {
        return ((ICubicWorld) world).isCubicWorld();
    }

    /** Aus WorldProviderEnd.createCubeGenerator (core/EndTransformer): Generator des Endes einhuellen. */
    public static ICubeGenerator wrap(WorldProvider provider, @Nullable ICubeGenerator generator) {
        if (!Milchmann77ConfigHandler.endRings || generator == null || !(provider instanceof WorldProviderEnd)) {
            return generator;
        }
        int radius = Milchmann77ConfigHandler.endPlanetRadius;
        ChunkGeneratorEnd islands = null;
        if (Milchmann77ConfigHandler.endRingFill == EndRings.Fill.ISLANDS) {
            IChunkGenerator source = provider.createChunkGenerator();
            if (source instanceof ChunkGeneratorEnd) {
                islands = (ChunkGeneratorEnd) source;
            } else {
                LOG.warn("Ende: Der Chunk-Generator des Endes ist {} statt ChunkGeneratorEnd - die Ringe bleiben massiv.",
                        source == null ? null : source.getClass().getName());
            }
        }
        int hills = Milchmann77ConfigHandler.endHills;
        LOG.info("Ende: Cubic-Chunks-Welt - Planet um 0/0/0 mit {} Bloecken Radius statt der Hauptinsel, Drachenkampf oben "
                + "auf Y={}, Ringe als Tori ab {} Bloecken ({}, {}).", radius, radius, (int) EndRings.UNIT,
                islands == null ? "massiver Endstein" : "voller Endinseln",
                hills > 0 ? "Huegel und Krater bis " + hills + " Bloecke" : "vollkommen rund");
        return new EndPlanetGenerator(generator, radius, islands, hills > 0 ? new Relief(provider.getSeed()) : null,
                hills);
    }

    @Override
    @Deprecated
    public CubePrimer generateCube(int cubeX, int cubeY, int cubeZ) {
        return this.generateCube(cubeX, cubeY, cubeZ, new CubePrimer());
    }

    @Override
    public CubePrimer generateCube(int cubeX, int cubeY, int cubeZ, CubePrimer primer) {
        int x = cubeX << 4;
        int y = cubeY << 4;
        int z = cubeZ << 4;
        int planet = this.planetPart(x, y, z, this.planetSpan);
        if (planet == EndRings.INSIDE) {
            return CubePrimer.createFilled(this.endStone);
        }
        double near = near(x, z);
        double far = far(x, z);
        int first = Math.max(1, EndRings.ringIndex(Math.max(0.0D, near - this.ringReach)));
        int last = EndRings.ringIndex(far + this.ringReach);
        int count = Math.max(0, last - first + 1);
        int[] parts = new int[count];
        double[] spans = new double[2 * count];
        for (int index = 0; index < count; index++) {
            parts[index] = this.ringPart(first + index, near, far, x, y, z, spans, 2 * index);
            if (this.islands == null && parts[index] == EndRings.INSIDE) {
                return CubePrimer.createFilled(this.endStone);
            }
        }

        CubePrimer cube;
        if (cubeY >= 0 && cubeY < VANILLA_CUBES && far >= ISLANDS_FROM && near < EndRings.RINGS_FROM) {
            cube = this.vanilla.generateCube(cubeX, cubeY, cubeZ, primer);
            if (near < ISLANDS_FROM || far >= EndRings.RINGS_FROM) {
                this.keepIslands(cube, x, z);
            }
        } else {
            primer.reset();
            cube = primer;
        }
        if (planet == EndRings.EDGE) {
            this.planet(cube, x, y, z, this.planetSpan);
        }
        for (int index = 0; index < count; index++) {
            if (parts[index] == EndRings.OUTSIDE) {
                continue;
            }
            int ring = first + index;
            if (this.islands != null) {
                this.islandRing(cube, x, y, z, ring, parts[index] == EndRings.INSIDE, spans, 2 * index);
            } else {
                this.ring(cube, x, y, z, ring, spans, 2 * index);
            }
        }
        return cube;
    }

    /** Wie liegt der Wuerfel zum Planeten? span: kleinste und groesste Huegelhoehe darunter, fuer die Pruefung je Block. */
    private int planetPart(int x, int y, int z, double[] span) {
        span[0] = 0.0D;
        span[1] = 0.0D;
        if (this.planetRelief == null) {
            return EndRings.sphere(x, y, z, CENTER_Y, this.radius);
        }
        int bound = this.planetRelief.bound;
        if (EndRings.sphere(x, y, z, CENTER_Y, this.radius + bound) == EndRings.OUTSIDE) {
            return EndRings.OUTSIDE;
        }
        if (EndRings.sphere(x, y, z, CENTER_Y, this.radius - bound) == EndRings.INSIDE) {
            return EndRings.INSIDE;
        }
        if (!this.planetRelief.range(x, (int) (y - CENTER_Y), z, span)) {
            span[0] = -bound;
            span[1] = bound;
            return EndRings.EDGE;
        }
        if (EndRings.sphere(x, y, z, CENTER_Y, this.radius + span[1]) == EndRings.OUTSIDE) {
            return EndRings.OUTSIDE;
        }
        return EndRings.sphere(x, y, z, CENTER_Y, this.radius + span[0]) == EndRings.INSIDE
                ? EndRings.INSIDE : EndRings.EDGE;
    }

    /** Wie liegt der Wuerfel zu Ring k? Spanne seiner Huegel darunter nach spans[at], spans[at + 1]. */
    private int ringPart(int ring, double near, double far, int x, int y, int z, double[] spans, int at) {
        double center = EndRings.ringCenter(ring);
        double tube = EndRings.ringTube(ring);
        spans[at] = 0.0D;
        spans[at + 1] = 0.0D;
        Relief.Ring relief = this.ringRelief(ring);
        if (relief == null) {
            return EndRings.torus(near, far, y, CENTER_Y, center, tube);
        }
        int bound = relief.bound;
        if (EndRings.torus(near, far, y, CENTER_Y, center, tube + bound) == EndRings.OUTSIDE) {
            return EndRings.OUTSIDE;
        }
        if (EndRings.torus(near, far, y, CENTER_Y, center, tube - bound) == EndRings.INSIDE) {
            return EndRings.INSIDE;
        }
        double[] span = {-bound, bound};
        if (relief.range(x, (int) (y - CENTER_Y), z, span)) {
            if (EndRings.torus(near, far, y, CENTER_Y, center, tube + span[1]) == EndRings.OUTSIDE) {
                return EndRings.OUTSIDE;
            }
            if (EndRings.torus(near, far, y, CENTER_Y, center, tube + span[0]) == EndRings.INSIDE) {
                return EndRings.INSIDE;
            }
        }
        spans[at] = span[0];
        spans[at + 1] = span[1];
        return EndRings.EDGE;
    }

    /** Huegel und Krater von Ring k; null, wenn er rund ist. */
    @Nullable
    private Relief.Ring ringRelief(int ring) {
        if (this.relief == null) {
            return null;
        }
        Relief.Ring relief = this.ringReliefs.get(ring);
        if (relief == null && !this.ringReliefs.containsKey(ring)) {
            double tube = EndRings.ringTube(ring);
            relief = this.relief.ring(EndRings.ringCenter(ring), tube, Relief.ringHills(this.hills, tube));
            this.ringReliefs.put(ring, relief);
        }
        return relief;
    }

    /** Vanilla-Gelaende nur zwischen ISLANDS_FROM und der ersten Leere: weg mit Hauptinsel und Inseln dahinter. */
    private void keepIslands(CubePrimer cube, int x, int z) {
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                double distance = distance(x + dx, z + dz);
                if (distance < ISLANDS_FROM || distance >= EndRings.RINGS_FROM) {
                    for (int dy = 0; dy < 16; dy++) {
                        cube.setBlockState(dx, dy, dz, this.air);
                    }
                }
            }
        }
    }

    /** Planet Block fuer Block; mit Huegeln reicht er bis Radius + Hoehe in Richtung der Blockmitte. */
    private void planet(CubePrimer cube, int x, int y, int z, double[] span) {
        double limit = this.radius * this.radius;
        double inner = this.radius + span[0];
        double outer = this.radius + span[1];
        for (int dx = 0; dx < 16; dx++) {
            double px = x + dx + 0.5D;
            for (int dz = 0; dz < 16; dz++) {
                double pz = z + dz + 0.5D;
                for (int dy = 0; dy < 16; dy++) {
                    double py = y + dy + 0.5D - CENTER_Y;
                    double square = px * px + py * py + pz * pz;
                    boolean inside;
                    if (this.planetRelief == null) {
                        inside = square <= limit;
                    } else {
                        double distance = Math.sqrt(square);
                        inside = distance <= inner || distance <= outer
                                && distance <= this.radius + this.planetRelief.height(px, py, pz);
                    }
                    if (inside) {
                        cube.setBlockState(dx, dy, dz, this.endStone);
                    }
                }
            }
        }
    }

    /** Ring k Block fuer Block: im Querschnitt, mit Huegeln bis Radius + Hoehe an dieser Stelle. */
    private void ring(CubePrimer cube, int x, int y, int z, int ring, double[] spans, int at) {
        double center = EndRings.ringCenter(ring);
        double tube = EndRings.ringTube(ring);
        Relief.Ring relief = this.ringRelief(ring);
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                double distance = distance(x + dx, z + dz);
                for (int dy = 0; dy < 16; dy++) {
                    if (this.inRing(relief, x + dx, y + dy, z + dz, distance, center, tube, spans, at)) {
                        cube.setBlockState(dx, dy, dz, this.endStone);
                    }
                }
            }
        }
    }

    /** Liegt die Blockmitte im Querschnitt von Ring k (mit seinen Huegeln)? */
    private boolean inRing(@Nullable Relief.Ring relief, int x, int y, int z, double distance, double center, double tube,
            double[] spans, int at) {
        if (relief == null) {
            return EndRings.inTube(distance, y, CENTER_Y, center, tube);
        }
        double radial = distance - center;
        double py = y + 0.5D - CENTER_Y;
        double offset = Math.sqrt(radial * radial + py * py);
        return offset <= tube + spans[at] || offset <= tube + spans[at + 1]
                && offset <= tube + relief.height(x + 0.5D, py, z + 0.5D);
    }

    /**
     * Endinseln im Torus: Die Lage, in die der Wuerfel faellt, ist Vanillas Inselgelaende, um den goldenen Winkel mal ihre
     * Nummer um die y-Achse gedreht. Das Drehen haelt jeden Block auf seinem Abstand zur Mitte, die Inseln kommen also aus
     * demselben Ring des fehlerhaften Vanilla-Endes. Ausserhalb des Querschnitts bleibt Luft.
     */
    private void islandRing(CubePrimer cube, int x, int y, int z, int ring, boolean inside, double[] spans, int at) {
        double center = EndRings.ringCenter(ring);
        double tube = EndRings.ringTube(ring);
        Relief.Ring relief = this.ringRelief(ring);
        int layer = Math.floorDiv(y, LAYER);
        int layerY = y - layer * LAYER;
        double angle = layer * GOLDEN_ANGLE;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        long key = 0L;
        long[] bits = null;
        for (int dx = 0; dx < 16; dx++) {
            double px = x + dx + 0.5D;
            for (int dz = 0; dz < 16; dz++) {
                double pz = z + dz + 0.5D;
                int sx = MathHelper.floor(px * cos - pz * sin);
                int sz = MathHelper.floor(px * sin + pz * cos);
                long chunk = ChunkPos.asLong(sx >> 4, sz >> 4);
                if (bits == null || chunk != key) {
                    key = chunk;
                    bits = this.islandChunk(sx >> 4, sz >> 4);
                }
                int base = (((sx & 15) << 4) | (sz & 15)) << 7 | layerY;
                double distance = inside ? 0.0D : Math.sqrt(px * px + pz * pz);
                for (int dy = 0; dy < 16; dy++) {
                    int bit = base + dy;
                    if ((bits[bit >>> 6] & (1L << bit)) != 0L && (inside
                            || this.inRing(relief, x + dx, y + dy, z + dz, distance, center, tube, spans, at))) {
                        cube.setBlockState(dx, dy, dz, this.endStone);
                    }
                }
            }
        }
    }

    /** Vanillas Inselgelaende eines Chunks (Y=0 bis 127) als Bits, aus dem Vorrat oder frisch erzeugt. */
    private long[] islandChunk(int chunkX, int chunkZ) {
        Long key = ChunkPos.asLong(chunkX, chunkZ);
        long[] bits = this.islandCache.get(key);
        if (bits == null) {
            ChunkPrimer source = new ChunkPrimer();
            this.islands.setBlocksInChunk(chunkX, chunkZ, source);
            bits = new long[16 * 16 * LAYER / 64];
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int base = ((x << 4) | z) << 7;
                    for (int y = 0; y < LAYER; y++) {
                        if (source.getBlockState(x, y, z) != this.air) {
                            int bit = base | y;
                            bits[bit >>> 6] |= 1L << bit;
                        }
                    }
                }
            }
            this.islandCache.put(key, bits);
        }
        return bits;
    }

    /** Waagerechter Abstand einer Blockmitte zur y-Achse. */
    private static double distance(int x, int z) {
        double px = x + 0.5D;
        double pz = z + 0.5D;
        return Math.sqrt(px * px + pz * pz);
    }

    private static double near(int x, int z) {
        double nx = EndRings.nearest(x);
        double nz = EndRings.nearest(z);
        return Math.sqrt(nx * nx + nz * nz);
    }

    private static double far(int x, int z) {
        double fx = EndRings.farthest(x);
        double fz = EndRings.farthest(z);
        return Math.sqrt(fx * fx + fz * fz);
    }

    @Override
    public void generateColumn(Chunk column) {
        this.vanilla.generateColumn(column);
    }

    /**
     * Ueberall wie bei Cubic Chunks: Erze, Chorus-Pflanzen, die Bevoelkerer anderer Mods - auch in den Ringen. Dazu die
     * Obsidiansaeulen, jede beim Wuerfel mit ihrer Spitze (siehe getPopulationPregenerationRequirements).
     */
    @Override
    public void populate(ICube cube) {
        this.vanilla.populate(cube);
        World world = cube.getWorld();
        for (WorldGenSpikes.EndSpike spike : spikes(cube, world, EndShift.offset(world))) {
            WorldGenSpikes generator = new WorldGenSpikes();
            generator.setSpike(spike);
            Random random = new Random(world.getSeed() ^ spike.getCenterX() * 341873128712L
                    ^ spike.getCenterZ() * 132897987541L);
            generator.generate(world, random, new BlockPos(spike.getCenterX(), 45, spike.getCenterZ()));
        }
    }

    /**
     * Die Saeulen, die zu diesem Wuerfel gehoeren: zu dem mit ihrer Spitze, waagerecht wie bei Vanilla zum Chunk mit ihrer
     * Ecke (Mitte minus Radius). WorldGenSpikes (core/EndTransformer, util/EndShift) setzt sie um offset hoeher als im
     * Vanilla-Ende; ohne Planet (offset 0) keine.
     */
    private static List<WorldGenSpikes.EndSpike> spikes(ICube cube, World world, int offset) {
        if (offset == 0 || Math.abs(cube.getX()) > SPIKE_CHUNKS || Math.abs(cube.getZ()) > SPIKE_CHUNKS) {
            return Collections.emptyList();
        }
        List<WorldGenSpikes.EndSpike> spikes = new ArrayList<>(2);
        for (WorldGenSpikes.EndSpike spike : BiomeEndDecorator.getSpikesForWorld(world)) {
            if ((spike.getCenterX() - spike.getRadius()) >> 4 == cube.getX()
                    && (spike.getCenterZ() - spike.getRadius()) >> 4 == cube.getZ()
                    && (spike.getHeight() + offset) >> 4 == cube.getY()) {
                spikes.add(spike);
            }
        }
        return spikes;
    }

    @Override
    public Box getFullPopulationRequirements(ICube cube) {
        return this.vanilla.getFullPopulationRequirements(cube);
    }

    /**
     * Wie bei Cubic Chunks, und fuer den Wuerfel mit der Spitze einer Saeule alle Wuerfel, die sie beruehrt: von ihrem
     * Fuss (Y=0 in Vanilla, tief im Planeten) bis ueber den Bereich, den sie freiraeumt, dazu der naechste Chunk in x und
     * z - so weit kann eine Saeule ueber ihren Chunk hinausreichen. Diese Wuerfel muessen erzeugt sein, bevor sie kommt.
     */
    @Override
    public Box getPopulationPregenerationRequirements(ICube cube) {
        Box requirements = this.vanilla.getPopulationPregenerationRequirements(cube);
        World world = cube.getWorld();
        int offset = EndShift.offset(world);
        for (WorldGenSpikes.EndSpike spike : spikes(cube, world, offset)) {
            ICubicWorld cubic = (ICubicWorld) world;
            int foot = Math.max(cubic.getMinHeight() >> 4, offset >> 4);
            int head = Math.min((cubic.getMaxHeight() - 1) >> 4, (spike.getHeight() + offset + SPIKE_CLEARING) >> 4);
            requirements = union(requirements, new Box(0, foot - cube.getY(), 0, 1, head - cube.getY(), 1));
        }
        return requirements;
    }

    private static Box union(Box a, Box b) {
        Box.Mutable first = a.asMutable();
        Box.Mutable second = b.asMutable();
        return new Box(Math.min(first.getX1(), second.getX1()), Math.min(first.getY1(), second.getY1()),
                Math.min(first.getZ1(), second.getZ1()), Math.max(first.getX2(), second.getX2()),
                Math.max(first.getY2(), second.getY2()), Math.max(first.getZ2(), second.getZ2()));
    }

    @Override
    public void recreateStructures(ICube cube) {
        this.vanilla.recreateStructures(cube);
    }

    @Override
    public void recreateStructures(Chunk column) {
        this.vanilla.recreateStructures(column);
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
        return this.vanilla.getPossibleCreatures(type, pos);
    }

    @Nullable
    @Override
    public BlockPos getClosestStructure(String name, BlockPos pos, boolean findUnexplored) {
        return this.vanilla.getClosestStructure(name, pos, findUnexplored);
    }
}
