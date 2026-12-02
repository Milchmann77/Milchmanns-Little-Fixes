package net.milchmann77.milifi.compat.cubic;

import java.util.List;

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
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;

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
 * <li>Wo im fehlerhaften Vanilla-Ende die Inseln wiederkommen, steht ein Torus aus Endstein: Ring k von 524.288 *
 * sqrt(k) bis 524.288 * sqrt(k + 1/2) Bloecke (util/EndRings), sein Querschnitt ein Kreis, so breit wie der Ring und
 * genauso hoch, mit der Mitte auf dem Aequator des Planeten (Y=0). Der erste ist fast 118.000 Bloecke dick, nach aussen
 * werden sie schmaler. Dazwischen ist Leere.</li>
 * </ul>
 * Gilt fuer neue Wuerfel. Wird nur geladen, wenn Cubic Chunks da ist.
 */
public final class EndPlanetGenerator implements ICubeGenerator {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Bis hierhin raeumt der Generator das Vanilla-Gelaende weg: die Hauptinsel; die aeusseren Inseln beginnen um 936. */
    static final double ISLANDS_FROM = 900.0D;
    /** Hoehe des Planetenmittelpunkts und der Mitte der Ringquerschnitte: der Aequator. */
    static final double CENTER_Y = 0.0D;
    /** Wuerfelhoehen mit Vanilla-Gelaende: Y=0 bis 255. */
    private static final int VANILLA_CUBES = 16;

    private final ICubeGenerator vanilla;
    private final double radius;
    private final IBlockState endStone = Blocks.END_STONE.getDefaultState();
    private final IBlockState air = Blocks.AIR.getDefaultState();

    private EndPlanetGenerator(ICubeGenerator vanilla, double radius) {
        this.vanilla = vanilla;
        this.radius = radius;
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
        LOG.info("Ende: Cubic-Chunks-Welt - Planet um 0/0/0 mit {} Bloecken Radius statt der Hauptinsel, Drachenkampf oben "
                + "auf Y={}, Ringe als Tori ab {} Bloecken.", radius, radius, (int) EndRings.UNIT);
        return new EndPlanetGenerator(generator, radius);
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
        int planet = EndRings.sphere(x, y, z, CENTER_Y, this.radius);
        if (planet == EndRings.INSIDE) {
            return CubePrimer.createFilled(this.endStone);
        }
        double near = near(x, z);
        double far = far(x, z);
        int first = Math.max(1, EndRings.ringIndex(near));
        int last = EndRings.ringIndex(far);
        for (int ring = first; ring <= last; ring++) {
            if (EndRings.torus(near, far, y, CENTER_Y, EndRings.ringCenter(ring), EndRings.ringTube(ring))
                    == EndRings.INSIDE) {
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
            this.planet(cube, x, y, z);
        }
        for (int ring = first; ring <= last; ring++) {
            double center = EndRings.ringCenter(ring);
            double tube = EndRings.ringTube(ring);
            if (EndRings.torus(near, far, y, CENTER_Y, center, tube) == EndRings.EDGE) {
                this.ring(cube, x, y, z, center, tube);
            }
        }
        return cube;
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

    private void planet(CubePrimer cube, int x, int y, int z) {
        double limit = this.radius * this.radius;
        for (int dx = 0; dx < 16; dx++) {
            double px = x + dx + 0.5D;
            for (int dz = 0; dz < 16; dz++) {
                double pz = z + dz + 0.5D;
                for (int dy = 0; dy < 16; dy++) {
                    double py = y + dy + 0.5D - CENTER_Y;
                    if (px * px + py * py + pz * pz <= limit) {
                        cube.setBlockState(dx, dy, dz, this.endStone);
                    }
                }
            }
        }
    }

    private void ring(CubePrimer cube, int x, int y, int z, double center, double tube) {
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                double distance = distance(x + dx, z + dz);
                for (int dy = 0; dy < 16; dy++) {
                    if (EndRings.inTube(distance, y + dy, CENTER_Y, center, tube)) {
                        cube.setBlockState(dx, dy, dz, this.endStone);
                    }
                }
            }
        }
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

    /** Saeulen mit Vanilla-Gelaende: vom Planeten bis zur ersten Leere. Nur dort laeuft die Bevoelkerung von Vanilla. */
    private static boolean vanillaColumn(int cubeX, int cubeZ) {
        return near(cubeX << 4, cubeZ << 4) < EndRings.RINGS_FROM;
    }

    @Override
    public void generateColumn(Chunk column) {
        this.vanilla.generateColumn(column);
    }

    @Override
    public void populate(ICube cube) {
        if (vanillaColumn(cube.getX(), cube.getZ())) {
            this.vanilla.populate(cube);
        }
    }

    @Override
    public Box getFullPopulationRequirements(ICube cube) {
        return vanillaColumn(cube.getX(), cube.getZ()) ? this.vanilla.getFullPopulationRequirements(cube) : NO_REQUIREMENT;
    }

    @Override
    public Box getPopulationPregenerationRequirements(ICube cube) {
        return vanillaColumn(cube.getX(), cube.getZ())
                ? this.vanilla.getPopulationPregenerationRequirements(cube) : NO_REQUIREMENT;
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
