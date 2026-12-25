package net.milchmann77.milifi.compat.cubic;

import java.util.Arrays;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.daporkchop.fp2.compat.vanilla.FastRegistry;
import net.daporkchop.fp2.mode.api.server.gen.IFarGeneratorRough;
import net.daporkchop.fp2.mode.voxel.VoxelData;
import net.daporkchop.fp2.mode.voxel.VoxelPos;
import net.daporkchop.fp2.mode.voxel.VoxelTile;
import net.daporkchop.fp2.mode.voxel.server.gen.rough.AbstractRoughVoxelGenerator;
import net.daporkchop.fp2.util.Constants;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.EndRings;
import net.milchmann77.milifi.util.EndShape;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;

/**
 * Fernsicht auf Planet und Ringe des Endes mit FarPlaneTwo (Modus voxel). Wo noch keine Wuerfel erzeugt sind, laesst
 * FarPlaneTwo sein grobes Gelaende von so einem Generator rechnen, statt die Wuerfel erzeugen zu lassen - so sieht man
 * Planet und Ringe aus Tausenden Bloecken Entfernung, ohne dort gewesen zu sein. Die Form kommt aus util/EndShape:
 * dieselbe Kugel, dieselben Tori, dieselben Huegel und Krater wie beim Erzeugen (EndPlanetGenerator). Je Kachel von
 * FarPlaneTwo 17 x 17 x 17 Stichproben im Abstand von 2^Stufe Bloecken, daraus macht FarPlaneTwo die Flaechen, alle aus
 * Endstein. Nicht dabei: die Inseln von Vanilla zwischen Planet und erstem Ring und Ringe aus Endinseln (Config) - sie
 * erscheinen, sobald ihre Wuerfel erzeugt sind. Wird nur geladen, wenn FarPlaneTwo und Cubic Chunks da sind
 * (EndFarRegistration).
 */
class EndFarGenerator extends AbstractRoughVoxelGenerator<EndShape> implements IFarGeneratorRough<VoxelPos, VoxelTile> {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Stichproben je Kante einer Kachel: 16 Zellen und die erste der naechsten Kachel. */
    private static final int SAMPLES = 17;

    /** Je Thread eine Form: FarPlaneTwo rechnet in mehreren Threads, und Relief haelt Kacheln vor. */
    private final ThreadLocal<EndShape> shapes;

    EndFarGenerator(WorldServer world) {
        super(world);
        long seed = world.getSeed();
        int radius = Milchmann77ConfigHandler.endPlanetRadius;
        int hills = Milchmann77ConfigHandler.endHills;
        boolean rings = Milchmann77ConfigHandler.endRingFill != EndRings.Fill.ISLANDS;
        this.shapes = ThreadLocal.withInitial(() -> new EndShape(seed, radius, hills, rings));
        if (rings) {
            LOG.info("Ende: Fernsicht mit FarPlaneTwo - Planet und Ringe auch dort, wo noch keine Wuerfel erzeugt "
                    + "sind.");
        } else {
            LOG.info("Ende: Fernsicht mit FarPlaneTwo - der Planet auch dort, wo noch keine Wuerfel erzeugt sind; die "
                    + "Ringe aus Endinseln erst mit ihren Wuerfeln.");
        }
    }

    @Override
    public void generate(VoxelPos pos, VoxelTile tile) {
        int level = pos.level();
        int spacing = 1 << level;
        int baseX = pos.blockX();
        int baseY = pos.blockY();
        int baseZ = pos.blockZ();
        EndShape shape = this.shapes.get();
        // Blockmitten wie beim Erzeugen, y relativ zum Aequator
        double x0 = baseX + 0.5D;
        double y0 = baseY + 0.5D - EndPlanetGenerator.CENTER_Y;
        double z0 = baseZ + 0.5D;
        double extent = (SAMPLES - 1) * (double) spacing;
        if (shape.classify(x0, y0, z0, x0 + extent, y0 + extent, z0 + extent) != EndShape.EDGE) {
            return; // ganz Endstein oder ganz Leere: keine Flaeche, die Kachel bleibt leer
        }
        double[][] densities = this.densityMapCache.get();
        Arrays.fill(densities[0], -1.0D); // kein Wasser im Ende
        double[] terrain = densities[1];
        double scale = 1.0D / spacing;
        boolean solid = false;
        boolean empty = false;
        for (int i = 0; i < SAMPLES; i++) {
            double x = x0 + i * spacing;
            for (int j = 0; j < SAMPLES; j++) {
                double y = y0 + j * spacing;
                for (int k = 0; k < SAMPLES; k++) {
                    // in Stichprobenabstaenden wie bei FarPlaneTwo selbst
                    double density = shape.density(x, y, z0 + k * spacing, spacing) * scale;
                    terrain[cacheIndex(i, j, k)] = density;
                    if (density > 0.0D) {
                        solid = true;
                    } else {
                        empty = true;
                    }
                }
            }
        }
        if (solid && empty) {
            this.dualContour(baseX, baseY, baseZ, level, tile, densities, shape);
        }
    }

    /** Alle Flaechen aus Endstein. */
    @Override
    protected int getFaceState(int x, int y, int z, int level, double nx, double ny, double nz, double density0,
            double density1, int edge, int layer, EndShape shape) {
        return FastRegistry.getId(Blocks.END_STONE.getDefaultState());
    }

    /** Licht 0 wie ueberall im Ende (kein Himmelslicht, keine Lichtquellen), Biom das Ende. */
    @Override
    protected void populateVoxelBlockData(int x, int y, int z, int level, double nx, double ny, double nz,
            VoxelData data, EndShape shape) {
        data.light = Constants.packCombinedLight(0);
        data.biome = FastRegistry.getId(Biomes.SKY);
    }

    /** Auch die groben Stufen rechnet dieser Generator selbst, statt sie aus feineren zusammenzusetzen. */
    @Override
    public boolean supportsLowResolution() {
        return true;
    }
}
