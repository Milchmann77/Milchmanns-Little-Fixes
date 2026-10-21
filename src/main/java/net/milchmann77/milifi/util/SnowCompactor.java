package net.milchmann77.milifi.util;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Aus acht Schneeschichten wird ein Schneeblock - in der ganzen Welt, soweit
 * sie geladen ist. Und beim Tauen wieder zurueck.
 *
 * Umgewandelt wird auf zwei Wegen:
 * - sofort, wenn eine Schicht die achte bekommt: Schneefall und Winter
 *   Wonderland melden das ueber NeighborNotifyEvent, ein Spieler, der eine
 *   Schicht draufsetzt, ueber EntityPlaceEvent;
 * - nach und nach fuer alles, was schon liegt: in jedem Tick ein paar der
 *   geladenen Chunks, reihum. Was ausserhalb liegt, kommt dran, sobald dort
 *   jemand hinkommt.
 *
 * Ausgefuehrt wird am Ende des Welt-Ticks, hoechstens CONVERT_PER_TICK Bloecke
 * auf einmal: jeder neue Block zieht eine Lichtberechnung nach sich, und eine
 * frisch geladene, tief verschneite Gegend soll keinen Ruckler machen. Und nur
 * dort, wo auch die Nachbarn geladen sind (SnowColumn.changeable) - sonst
 * wuerden die Nachbar-Updates am Rand Chunk um Chunk nachladen.
 *
 * Winter Wonderland zaehlt nur Schneeschichten. Auf einem Schneeblock sieht es
 * wieder null Schichten und haeuft weiter an - so gewollt, der Schnee darf
 * beliebig hoch werden. Beim Tauen dagegen liesse es die Bloecke liegen.
 * Deshalb taut hier, genau wenn und so oft Winter Wonderland taut, ein
 * Schneeblock oben in der Spalte zu 7 Schichten, die Winter Wonderland dann
 * selbst weiter abtraegt. Ohne Winter Wonderland taut hier nichts.
 */
public class SnowCompactor {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Hoechstens so viele Umwandlungen je Welt und Tick. */
    private static final int CONVERT_PER_TICK = 64;

    /** Gemeldete volle Schichten, die am Tickende umgewandelt werden, je Dimension. */
    private final Map<Integer, Set<BlockPos>> pending = new HashMap<Integer, Set<BlockPos>>();

    /** Geladene Chunks, die in dieser Runde noch nachgesehen werden, je Dimension. */
    private final Map<Integer, ArrayDeque<ChunkPos>> rounds = new HashMap<Integer, ArrayDeque<ChunkPos>>();

    /** Winter Wonderlands Tau-Einstellungen, per Reflection - gebaut wird ohne die Mod. */
    private static boolean wwlSearched;
    private static Field wwlMeltRate;
    private static Field wwlMinLayers;

    // ------------------------------------------------------------------
    // Sofort: die achte Schicht ist eben dazugekommen
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        remember(event.getWorld(), event.getPos(), event.getState());
    }

    @SubscribeEvent
    public void onPlace(BlockEvent.EntityPlaceEvent event) {
        remember(event.getWorld(), event.getPos(), event.getPlacedBlock());
    }

    private void remember(World world, BlockPos pos, IBlockState state) {
        // Das Event kommt bei jeder Blockaenderung - zuerst das Billigste pruefen.
        if (state.getBlock() != Blocks.SNOW_LAYER || world.isRemote
                || !Milchmann77ConfigHandler.snowCompactLayers || !SnowColumn.isFull(state)) {
            return;
        }
        int dim = world.provider.getDimension();
        Set<BlockPos> set = this.pending.get(dim);
        if (set == null) {
            set = new LinkedHashSet<BlockPos>();
            this.pending.put(dim, set);
        }
        set.add(pos.toImmutable());
    }

    // ------------------------------------------------------------------
    // Am Tick: Umwandeln, reihum nachsehen, tauen
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (!(event.world instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) event.world;

        // Winter Wonderland taut in beiden Phasen - fuer dieselbe Rate hier auch.
        if (Milchmann77ConfigHandler.snowThawBlocks) {
            thaw(world);
        }

        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        int dim = world.provider.getDimension();
        if (!Milchmann77ConfigHandler.snowCompactLayers) {
            this.pending.remove(dim);
            this.rounds.remove(dim);
            return;
        }
        int budget = CONVERT_PER_TICK - convertPending(world, dim, CONVERT_PER_TICK);
        scanChunks(world, dim, budget);
    }

    /** Was gemeldet wurde, jetzt umwandeln - falls es noch eine volle Schicht ist. */
    private int convertPending(WorldServer world, int dim, int budget) {
        Set<BlockPos> set = this.pending.get(dim);
        if (set == null || set.isEmpty()) {
            return 0;
        }
        // Erst herausnehmen, dann setzen: jedes Setzen loest selbst wieder
        // Events aus, und die sollen nicht in eine laufende Schleife fallen.
        List<BlockPos> batch = new ArrayList<BlockPos>(Math.min(budget, set.size()));
        for (Iterator<BlockPos> it = set.iterator(); it.hasNext() && batch.size() < budget;) {
            batch.add(it.next());
            it.remove();
        }
        int done = 0;
        for (BlockPos pos : batch) {
            if (SnowColumn.changeable(world, pos.getX(), pos.getZ()) && SnowColumn.isFull(world.getBlockState(pos))) {
                world.setBlockState(pos, Blocks.SNOW.getDefaultState(), 3);
                done++;
            }
        }
        return done;
    }

    /**
     * Ein paar geladene Chunks nach alten vollen Schichten absuchen. Wer in
     * dieser Runde schon dran war, kommt erst in der naechsten wieder dran.
     */
    private void scanChunks(WorldServer world, int dim, int budget) {
        int chunks = Milchmann77ConfigHandler.snowCompactChunksPerTick;
        if (chunks <= 0 || budget <= 0) {
            return;
        }
        ArrayDeque<ChunkPos> round = this.rounds.get(dim);
        if (round == null) {
            round = new ArrayDeque<ChunkPos>();
            this.rounds.put(dim, round);
        }
        for (int i = 0; i < chunks && budget > 0; i++) {
            if (round.isEmpty()) {
                for (Chunk chunk : world.getChunkProvider().getLoadedChunks()) {
                    round.add(chunk.getPos());
                }
                if (round.isEmpty()) {
                    return;
                }
            }
            ChunkPos at = round.poll();
            if (world.getChunkProvider().getLoadedChunk(at.x, at.z) == null) {
                continue;   // inzwischen entladen
            }
            int done = compactChunk(world, at, budget);
            budget -= done;
            if (budget <= 0) {
                round.addFirst(at);   // vielleicht noch nicht fertig - im naechsten Tick weiter
            }
        }
    }

    private static int compactChunk(WorldServer world, ChunkPos at, int budget) {
        int done = 0;
        int x0 = at.x << 4;
        int z0 = at.z << 4;
        for (int dx = 0; dx < 16 && done < budget; dx++) {
            for (int dz = 0; dz < 16 && done < budget; dz++) {
                done += SnowColumn.compactColumn(world, x0 + dx, z0 + dz, budget - done);
            }
        }
        return done;
    }

    /**
     * Tauen wie Winter Wonderland: bei Sonne am Tag, in jedem von einem Spieler
     * gesehenen Chunk mit Wahrscheinlichkeit 1 durch snowMeltRate eine
     * zufaellige Spalte. Liegt dort oben ein Schneeblock - den Winter
     * Wonderland nicht anruehrt -, wird er zu 7 Schichten.
     */
    private static void thaw(WorldServer world) {
        if (world.isRaining() || !world.provider.isDaytime()) {
            return;
        }
        int rate = wwlSetting(wwlMeltRate());
        if (rate <= 0) {
            return;   // ohne Winter Wonderland taut hier nichts
        }
        int keep = Math.max(0, wwlSetting(wwlMinLayers));
        Random rand = world.rand;
        Iterator<Chunk> it = world.getPersistentChunkIterable(world.getPlayerChunkMap().getChunkIterator());
        while (it.hasNext()) {
            Chunk chunk = it.next();
            if (rand.nextInt(rate) != 0) {
                continue;
            }
            int x = (chunk.x << 4) + rand.nextInt(16);
            int z = (chunk.z << 4) + rand.nextInt(16);
            BlockPos top = SnowColumn.top(world, x, z);
            if (top != null && SnowColumn.changeable(world, x, z) && SnowColumn.isBlock(world.getBlockState(top))
                    && SnowColumn.depth(world, top) > keep) {
                world.setBlockState(top, SnowColumn.layers(SnowColumn.LAYERS_PER_BLOCK - 1), 3);
            }
        }
    }

    /** Winter Wonderlands snowMeltRate - sucht beim ersten Mal nach der Mod. */
    private static Field wwlMeltRate() {
        if (!wwlSearched) {
            wwlSearched = true;
            if (Loader.isModLoaded("winterwonderland")) {
                try {
                    Class<?> config = Class.forName("cam72cam.winterwonderland.Config");
                    wwlMeltRate = config.getField("snowMeltRate");
                    wwlMinLayers = config.getField("snowMinLayers");
                    LOG.info("Schnee: Winter Wonderland gefunden - Schneebloecke tauen mit.");
                } catch (ReflectiveOperationException | LinkageError e) {
                    wwlMeltRate = null;
                    wwlMinLayers = null;
                    LOG.warn("Schnee: Winter Wonderland ist da, aber seine Einstellungen nicht lesbar - "
                            + "Schneebloecke tauen nicht mit. ({})", String.valueOf(e));
                }
            }
        }
        return wwlMeltRate;
    }

    private static int wwlSetting(Field field) {
        if (field == null) {
            return -1;
        }
        try {
            return field.getInt(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            int dim = event.getWorld().provider.getDimension();
            this.pending.remove(dim);
            this.rounds.remove(dim);
        }
    }
}
