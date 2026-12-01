package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Nach dem Regen waechst Gras. Auf Grasbloecken, ueber denen der Himmel frei
 * ist, spriessen nach und nach Grashalme, und was schon steht, waechst eine
 * Stufe weiter - bis zum doppelten Gras. Die Stufen stehen in der Config,
 * ab Werk:
 *
 *   biomesoplenty:plant_0:0   Grashalme (kurzes Gras von Biomes O' Plenty)
 *   biomesoplenty:plant_0:1   halbhohes Gras
 *   minecraft:tallgrass:1     Gras
 *   minecraft:double_plant:2  doppeltes Gras
 *
 * Stufen, deren Mod fehlt, fallen weg - ohne Biomes O' Plenty beginnt es also
 * gleich mit dem Gras von Minecraft.
 *
 * Wie bei Erde, die zu Gras wird, ueber Zufallsticks: In jedem Chunk, in dem
 * Minecraft gerade Zufallsticks verteilt (in Reichweite eines Spielers),
 * trifft je Tick im Mittel randomTickSpeed / 16 Mal eine zufaellige Spalte -
 * genau so oft, wie Vanilla dort einen Block der Oberflaeche trifft. Ein
 * Treffer laesst mit der Wahrscheinlichkeit aus der Config eine Stufe wachsen.
 *
 * Wann: in der Zeit nach einem Regen (Config, ab Werk ein halber Tag).
 * Waehrend es regnet, wartet das Gras. Wann der letzte Regen aufgehoert hat,
 * steht in den Weltdaten (data/milifi_rain.dat) und ueberlebt einen Neustart.
 *
 * Wo: nur, wo es auch geregnet hat - nicht in Biomen ohne Regen (Wueste,
 * Savanne, Tafelberge), nicht, wo es geschneit hat (kalte Biome, hohe Berge,
 * mit Serene Seasons der Winter) -, und nur, wo der Regen ankommt: nichts
 * darueber, was ihn aufhaelt, und freie Sicht zum Himmel.
 *
 * Geaendert wird nur, wo auch die Nachbarn geladen sind: jede Aenderung
 * benachrichtigt sie, und ein ungeladener Nachbar-Chunk wuerde sonst geladen.
 */
public class GrassAfterRain {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Die Stufen aus der Config - neu gelesen, sobald dort ein anderes Array steht. */
    private static String[] stagesSource;
    private static List<IBlockState> stages = Collections.emptyList();

    // ------------------------------------------------------------------
    // Wann der letzte Regen aufgehoert hat
    // ------------------------------------------------------------------

    /** In den Weltdaten: ob es gerade regnet und wann der letzte Regen aufhoerte. */
    public static class RainData extends WorldSavedData {
        public static final String NAME = "milifi_rain";

        boolean raining;
        /** Weltzeit, zu der der letzte Regen aufhoerte; -1 = noch keiner erlebt. */
        long rainEnded = -1;

        public RainData() {
            this(NAME);
        }

        public RainData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            this.raining = nbt.getBoolean("Raining");
            this.rainEnded = nbt.hasKey("RainEnded") ? nbt.getLong("RainEnded") : -1;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setBoolean("Raining", this.raining);
            nbt.setLong("RainEnded", this.rainEnded);
            return nbt;
        }
    }

    static RainData rainData(World world) {
        MapStorage storage = world.getPerWorldStorage();
        RainData data = (RainData) storage.getOrLoadData(RainData.class, RainData.NAME);
        if (data == null) {
            data = new RainData();
            storage.setData(RainData.NAME, data);
        }
        return data;
    }

    /**
     * Haelt fest, ob es regnet, und sagt, ob das Gras gerade waechst: nach dem
     * Regen, solange die Zeit aus der Config reicht.
     */
    static boolean growing(World world, RainData data) {
        long now = world.getTotalWorldTime();
        if (world.isRaining()) {
            if (!data.raining) {
                data.raining = true;
                data.markDirty();
            }
            return false;
        }
        if (data.raining) {
            data.raining = false;
            data.rainEnded = now;
            data.markDirty();
        }
        if (data.rainEnded < 0) {
            return false;
        }
        long since = now - data.rainEnded;
        return since >= 0 && since <= Milchmann77ConfigHandler.grassAfterRainTicks;
    }

    // ------------------------------------------------------------------
    // Am Tick: Zufallsticks verteilen
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)
                || !Milchmann77ConfigHandler.grassAfterRain) {
            return;
        }
        WorldServer world = (WorldServer) event.world;
        if (!growing(world, rainData(world))) {
            return;
        }
        List<IBlockState> chain = stages();
        int speed = world.getGameRules().getInt("randomTickSpeed");
        if (chain.isEmpty() || speed <= 0) {
            return;
        }
        Iterator<Chunk> it = world.getPersistentChunkIterable(world.getPlayerChunkMap().getChunkIterator());
        while (it.hasNext()) {
            tickChunk(world, it.next(), speed, chain);
        }
    }

    /**
     * Vanilla trifft je Abschnitt (16 x 16 x 16) und Tick randomTickSpeed
     * zufaellige Bloecke - eine bestimmte Spalte der Oberflaeche also mit
     * speed / 4096, die 256 Spalten eines Chunks zusammen im Mittel speed / 16
     * Mal. So oft trifft es hier auch.
     */
    static int tickChunk(World world, Chunk chunk, int speed, List<IBlockState> chain) {
        Random rand = world.rand;
        int hits = speed / 16 + (rand.nextInt(16) < speed % 16 ? 1 : 0);
        int chance = Math.max(1, Milchmann77ConfigHandler.grassAfterRainChance);
        int grown = 0;
        for (int i = 0; i < hits; i++) {
            int x = (chunk.x << 4) + rand.nextInt(16);
            int z = (chunk.z << 4) + rand.nextInt(16);
            if (rand.nextInt(chance) == 0 && grow(world, x, z, chain)) {
                grown++;
            }
        }
        return grown;
    }

    // ------------------------------------------------------------------
    // Eine Spalte
    // ------------------------------------------------------------------

    /** Laesst in dieser Spalte eine Stufe wachsen, wenn sie dafuer taugt. Gibt zurueck, ob etwas wuchs. */
    static boolean grow(World world, int x, int z, List<IBlockState> chain) {
        if (chain.isEmpty()) {
            return false;
        }
        BlockPos probe = new BlockPos(x, 0, z);
        if (!world.isBlockLoaded(probe)) {
            return false;
        }
        // Wo der Regen landet: ueber dem obersten Block, der ihn aufhaelt.
        // Gras und Grashalme halten ihn nicht auf - die Stelle liegt also genau
        // ueber dem Grasblock, auch wenn dort schon etwas waechst.
        BlockPos top = world.getPrecipitationHeight(probe);
        if (top.getY() < 1 || top.getY() >= world.getHeight() - 2) {
            return false;
        }
        if (world.getBlockState(top.down()).getBlock() != Blocks.GRASS
                || !SnowColumn.changeable(world, x, z)
                || !world.canSeeSky(top) || !rainsAt(world, top)) {
            return false;
        }
        IBlockState here = world.getBlockState(top);
        IBlockState next;
        if (here.getBlock().isAir(here, world, top)) {
            next = chain.get(0);
        } else {
            int stage = stageOf(here, chain);
            if (stage < 0 || stage >= chain.size() - 1) {
                return false;   // etwas anderes steht dort, oder es ist schon ausgewachsen
            }
            next = chain.get(stage + 1);
        }
        return place(world, top, next);
    }

    /** Regnet es hier, wenn es regnet - statt zu schneien? */
    static boolean rainsAt(World world, BlockPos pos) {
        Biome biome = world.getBiome(pos);
        return biome.canRain() && !world.canSnowAt(pos, false);
    }

    /** Welche Stufe das ist - nach Block und Metadaten; -1, wenn keine. */
    @SuppressWarnings("deprecation")
    static int stageOf(IBlockState state, List<IBlockState> chain) {
        Block block = state.getBlock();
        int meta = block.getMetaFromState(state);
        for (int i = 0; i < chain.size(); i++) {
            IBlockState stage = chain.get(i);
            if (stage.getBlock() == block && block.getMetaFromState(stage) == meta) {
                return i;
            }
        }
        return -1;
    }

    /** Setzt die naechste Stufe. Doppeltes Gras braucht oben Platz fuer seine zweite Haelfte. */
    static boolean place(World world, BlockPos pos, IBlockState next) {
        Block block = next.getBlock();
        if (block instanceof BlockDoublePlant) {
            BlockPos up = pos.up();
            IBlockState above = world.getBlockState(up);
            if (!above.getBlock().isAir(above, world, up)) {
                return false;
            }
            // Wie Knochenmehl auf Gras: untere und obere Haelfte in einem Zug.
            ((BlockDoublePlant) block).placeAt(world, pos, next.getValue(BlockDoublePlant.VARIANT), 2);
            return true;
        }
        if (block instanceof BlockBush && !((BlockBush) block).canBlockStay(world, pos, next)) {
            return false;
        }
        world.setBlockState(pos, next, 3);
        return true;
    }

    // ------------------------------------------------------------------
    // Die Stufen aus der Config
    // ------------------------------------------------------------------

    /** Die Stufen aus der Config; die einer fehlenden Mod fallen weg. */
    static List<IBlockState> stages() {
        String[] configured = Milchmann77ConfigHandler.grassAfterRainStages;
        if (configured != stagesSource) {
            stages = parseStages(configured);
            stagesSource = configured;
        }
        return stages;
    }

    /** "modid:block" oder "modid:block:meta" je Zeile. */
    @SuppressWarnings("deprecation")
    static List<IBlockState> parseStages(String[] lines) {
        List<IBlockState> out = new ArrayList<IBlockState>();
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            String[] parts = line.trim().split(":");
            int meta = 0;
            if (parts.length < 2 || parts.length > 3) {
                LOG.warn("Gras nach Regen: \"{}\" ist keine Stufe (modid:block[:meta]) - uebergangen.", line);
                continue;
            }
            if (parts.length == 3) {
                try {
                    meta = Integer.parseInt(parts[2].trim());
                } catch (NumberFormatException e) {
                    LOG.warn("Gras nach Regen: \"{}\" hat keine gueltigen Metadaten - uebergangen.", line);
                    continue;
                }
            }
            ResourceLocation name = new ResourceLocation(parts[0].trim(), parts[1].trim());
            if (!ForgeRegistries.BLOCKS.containsKey(name)) {
                continue;   // die Mod fehlt - die Stufe faellt weg
            }
            Block block = ForgeRegistries.BLOCKS.getValue(name);
            if (block == null || block == Blocks.AIR || meta < 0 || meta > 15) {
                continue;
            }
            out.add(block.getStateFromMeta(meta));
        }
        return out;
    }
}
