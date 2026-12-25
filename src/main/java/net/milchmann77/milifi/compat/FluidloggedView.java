package net.milchmann77.milifi.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Fluidlogged API baut in PluginWorld$Hooks.handleMaterialAcceleration und
 * PluginEntity$Hooks.doBlockCollisions fuer jedes Wesen und jeden Tick einen neuen
 * ChunkCache - nur, um darin ein paar Bloecke um das Wesen nachzusehen. Der
 * Konstruktor ist teuer (zweidimensionales Array, Chunks holen, mit Cubic Chunks
 * noch ein Wuerfel-Feld). Im Spark-Profil vom 13.12.2026 waren das 14 % der Arbeit
 * des Servers, fast alles fuer Gegenstaende auf dem Boden.
 *
 * core/FluidloggedCacheTransformer ersetzt dort "new ChunkCache(world, von, bis, 0)"
 * durch of(world, von, bis, 0): eine Ansicht, die ein ChunkCache ist (die Methoden
 * von Fluidlogged API bleiben, wie sie sind), aber ohne Konstruktor entsteht
 * (Unsafe.allocateInstance) und jede Abfrage direkt an die Welt gibt. Beide Haken
 * fragen nur, wenn das Gebiet geladen ist (isAreaLoaded) - die Welt liefert dort
 * dieselben Bloecke wie der ChunkCache. Auch Fluidlogged API selbst (IChunkProvider
 * getChunk, IWorldProvider getWorld) bekommt Chunk und Welt wie gehabt.
 *
 * Unsafe wird nur ueber Reflection angefasst (kein sun.misc beim Bauen). Gibt es
 * Unsafe nicht, entsteht wie bisher ein echter ChunkCache.
 */
public class FluidloggedView extends ChunkCache {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Unsafe.allocateInstance(Class), an Unsafe gebunden: (Class) -> Object. */
    private static final MethodHandle ALLOCATE = allocator();

    /** Die Welt, an die alles geht. */
    private World view;

    /** Wird nie aufgerufen - Ansichten entstehen ohne Konstruktor (of). */
    private FluidloggedView(World world) {
        super(world, BlockPos.ORIGIN, BlockPos.ORIGIN, 0);
    }

    private static MethodHandle allocator() {
        try {
            Class<?> type = Class.forName("sun.misc.Unsafe");
            Field field = type.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Object unsafe = field.get(null);
            return MethodHandles.lookup().unreflect(type.getMethod("allocateInstance", Class.class)).bindTo(unsafe);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Fluidlogged API: kein Unsafe - Fluessigkeiten an Wesen bleiben beim langsamen ChunkCache.", e);
            return null;
        }
    }

    /** Statt new ChunkCache(world, from, to, sub) in den beiden Haken von Fluidlogged API. */
    public static ChunkCache of(World world, BlockPos from, BlockPos to, int sub) {
        if (ALLOCATE != null && world != null) {
            try {
                FluidloggedView v = (FluidloggedView) (Object) ALLOCATE.invokeExact((Class<?>) FluidloggedView.class);
                v.view = world;
                v.world = world;   // IWorldProvider.getWorld() von Fluidlogged API liest dieses Feld
                return v;
            } catch (Error e) {
                throw e;
            } catch (Throwable e) {
                LOG.warn("Fluidlogged API: Ansicht liess sich nicht anlegen - wieder der langsame ChunkCache.", e);
            }
        }
        return new ChunkCache(world, from, to, sub);
    }

    /** Die Welt hinter der Ansicht. */
    public World view() {
        return view;
    }

    /** Fluidlogged API (IChunkProvider, in ChunkCache eingebaut): der Chunk aus der Welt. */
    public Chunk getChunk(int chunkX, int chunkZ) {
        return view.getChunkFromChunkCoords(chunkX, chunkZ);
    }

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        return view.getBlockState(pos);
    }

    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        return view.getTileEntity(pos);
    }

    @Override
    public TileEntity getTileEntity(BlockPos pos, Chunk.EnumCreateEntityType type) {
        return view.getChunkFromBlockCoords(pos).getTileEntity(pos, type);
    }

    @Override
    public boolean isAirBlock(BlockPos pos) {
        return view.isAirBlock(pos);
    }

    @Override
    public int getStrongPower(BlockPos pos, EnumFacing direction) {
        return view.getStrongPower(pos, direction);
    }

    @Override
    public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean fallback) {
        return view.isSideSolid(pos, side, fallback);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isEmpty() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getCombinedLight(BlockPos pos, int lightValue) {
        return view.getCombinedLight(pos, lightValue);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Biome getBiome(BlockPos pos) {
        return view.getBiome(pos);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getLightFor(EnumSkyBlock type, BlockPos pos) {
        return view.getLightFor(type, pos);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public WorldType getWorldType() {
        return view.getWorldType();
    }
}
