package net.milchmann77.milifi.compat.cubic;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.opencubicchunks.cubicchunks.api.util.Box;
import io.github.opencubicchunks.cubicchunks.api.world.ICube;
import io.github.opencubicchunks.cubicchunks.api.worldgen.CubePrimer;
import io.github.opencubicchunks.cubicchunks.api.worldgen.ICubeGenerator;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;

/**
 * Huelle um den Wuerfel-Generator von Cubic Chunks in eigenen Dimensionen
 * (CubeBilling): Jeder neue Wuerfel wird erst bezahlt, dann erzeugt. Ohne Geld
 * antwortet sie "noch nicht" - tryGenerateCube mit Optional.empty, und solange
 * nicht wieder nachgesehen wird, schon pollAsyncCubeGenerator mit WAITING. Cubic
 * Chunks gibt dann seinen leeren Platzhalter zurueck und speichert nichts (wie
 * beim Generator von Terra++ ohne Kartendaten). Entsteht der Wuerfel trotz
 * Bezahlung nicht, geht das Geld zurueck. Alles andere - Saeulen, Bevoelkern,
 * Bauwerke - reicht sie unveraendert durch.
 *
 * core/CubeBillingTransformer setzt sie im Konstruktor von CubeProviderServer ein
 * (wrap): Dort bekommt jede Cubic-Chunks-Welt ihren Generator, so sieht auch
 * world.getCubeGenerator() die Huelle. Nur in Welten, in denen CubeBilling
 * abrechnet - alle anderen behalten ihren Generator, wie er ist. Nur laden, wenn
 * Cubic Chunks da ist (das ist es, wenn CubeProviderServer laeuft).
 */
public final class BilledCubeGenerator implements ICubeGenerator {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private final ICubeGenerator generator;
    private final CubeBilling.Dim dim;

    BilledCubeGenerator(ICubeGenerator generator, CubeBilling.Dim dim) {
        this.generator = generator;
        this.dim = dim;
    }

    /** Aus dem Konstruktor von CubeProviderServer: der Generator dieser Welt, wo noetig in der Huelle. */
    public static ICubeGenerator wrap(@Nullable ICubeGenerator generator, @Nullable WorldServer world) {
        if (generator == null || world == null || generator instanceof BilledCubeGenerator) {
            return generator;
        }
        try {
            CubeBilling.Dim dim = CubeBilling.open(world);
            return dim == null ? generator : new BilledCubeGenerator(generator, dim);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Eigene Dimensionen: die Abrechnung fuer Dimension {} liess sich nicht einrichten - neue Wuerfel"
                    + " dort kosten nichts.", world.provider == null ? "?" : world.provider.getDimension(), e);
            return generator;
        }
    }

    /** Der eigentliche Generator. */
    public ICubeGenerator wrapped() {
        return generator;
    }

    @Override
    public Optional<CubePrimer> tryGenerateCube(int cubeX, int cubeY, int cubeZ, CubePrimer primer,
            boolean forceGenerate) {
        Object paid = dim.pay();
        if (paid == null) {
            return Optional.empty();
        }
        boolean made = false;
        try {
            Optional<CubePrimer> cube = generator.tryGenerateCube(cubeX, cubeY, cubeZ, primer, forceGenerate);
            made = cube != null && cube.isPresent();
            return cube;
        } finally {
            if (!made) {
                dim.refund(paid);
            }
        }
    }

    @Override
    public GeneratorReadyState pollAsyncCubeGenerator(int cubeX, int cubeY, int cubeZ) {
        return dim.waiting() ? GeneratorReadyState.WAITING : generator.pollAsyncCubeGenerator(cubeX, cubeY, cubeZ);
    }

    /** Bezahlt wird auf einem Thread - die Huelle erzeugt Wuerfel nie nebeneinander. */
    @Override
    public boolean supportsConcurrentCubeGeneration() {
        return false;
    }

    // ------------------------------------------------------------------
    // Alles andere unveraendert. generateCube direkt (ohne CubeProviderServer)
    // kostet nichts - so erzeugt Cubic Chunks selbst keine Wuerfel.
    // ------------------------------------------------------------------

    @Override
    public CubePrimer generateCube(int cubeX, int cubeY, int cubeZ) {
        return generator.generateCube(cubeX, cubeY, cubeZ);
    }

    @Override
    public CubePrimer generateCube(int cubeX, int cubeY, int cubeZ, CubePrimer primer) {
        return generator.generateCube(cubeX, cubeY, cubeZ, primer);
    }

    @Override
    public void generateColumn(Chunk column) {
        generator.generateColumn(column);
    }

    @Override
    public Optional<Chunk> tryGenerateColumn(World world, int columnX, int columnZ, ChunkPrimer primer,
            boolean forceGenerate) {
        return generator.tryGenerateColumn(world, columnX, columnZ, primer, forceGenerate);
    }

    @Override
    public void populate(ICube cube) {
        generator.populate(cube);
    }

    @Override
    public boolean supportsConcurrentColumnGeneration() {
        return generator.supportsConcurrentColumnGeneration();
    }

    @Override
    public GeneratorReadyState pollAsyncColumnGenerator(int columnX, int columnZ) {
        return generator.pollAsyncColumnGenerator(columnX, columnZ);
    }

    @Override
    public GeneratorReadyState pollAsyncCubePopulator(int cubeX, int cubeY, int cubeZ) {
        return generator.pollAsyncCubePopulator(cubeX, cubeY, cubeZ);
    }

    @Override
    public Box getFullPopulationRequirements(ICube cube) {
        return generator.getFullPopulationRequirements(cube);
    }

    @Override
    public Box getPopulationPregenerationRequirements(ICube cube) {
        return generator.getPopulationPregenerationRequirements(cube);
    }

    @Override
    public void recreateStructures(ICube cube) {
        generator.recreateStructures(cube);
    }

    @Override
    public void recreateStructures(Chunk column) {
        generator.recreateStructures(column);
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
        return generator.getPossibleCreatures(type, pos);
    }

    @Override
    public BlockPos getClosestStructure(String name, BlockPos pos, boolean findUnexplored) {
        return generator.getClosestStructure(name, pos, findUnexplored);
    }
}
