package net.milchmann77.milifi.map;

import java.util.Map;

import com.google.common.collect.HashMultiset;
import com.google.common.collect.Iterables;
import com.google.common.collect.Multiset;
import com.google.common.collect.Multisets;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.MapData;

/**
 * Rechnet einzelne Pixel einer Vanilla-Karte neu - genau so, wie Minecraft es
 * tut, wenn jemand die Karte in der Hand haelt (ItemMap.updateMapData), nur fuer
 * ein Pixel statt fuer den ganzen Kreis um den Spieler.
 *
 * Ein Pixel deckt 1 << scale Bloecke im Quadrat ab. Seine Farbe ist die
 * haeufigste Kartenfarbe der obersten Bloecke darin. Die Helligkeit kommt vom
 * Hoehenunterschied zum Pixel noerdlich davon (bei Wasser von der Wassertiefe),
 * dazu ein Schachbrett-Rauschen ((x + z) & 1). Deshalb muss nach einer Aenderung
 * auch das Pixel suedlich davon neu gerechnet werden.
 *
 * Anders als Minecraft laedt das hier nie einen Chunk: liegt ein Pixel in einem
 * Chunk, der nicht geladen ist, bleibt es, wie es ist.
 */
public final class MapPixels {

    /** Oberste Bloecke eines Pixels: Durchschnittshoehe, Farbe, Wassertiefe. */
    static final class Column {
        final double height;
        final MapColor color;
        final int depth;

        Column(double height, MapColor color, int depth) {
            this.height = height;
            this.color = color;
            this.depth = depth;
        }
    }

    /**
     * Fester Aufwand je gelesenem Pixel (Chunk suchen, Farben zaehlen), in
     * Spalten gerechnet: gemessen kostet ein Pixel so viel wie gut 15 Spalten.
     */
    static final int PIXEL_COST = 16;

    private MapPixels() {
    }

    /** Wie viele Bloecke (Spalten) ein Pixel dieser Karte abdeckt. */
    static int columnsPerPixel(MapData data) {
        int size = 1 << data.scale;
        return size * size;
    }

    /**
     * Die Spalte von Pixel (px, pz); pz darf -1 sein (die Reihe noerdlich der
     * Karte, Minecraft braucht sie fuer die Helligkeit der obersten Reihe).
     * null, wenn der Chunk nicht geladen oder leer ist.
     */
    static Column sample(World world, MapData data, int px, int pz) {
        int size = 1 << data.scale;
        int blockX = (data.xCenter / size + px - 64) * size;
        int blockZ = (data.zCenter / size + pz - 64) * size;
        Chunk chunk = loadedChunk(world, blockX >> 4, blockZ >> 4);
        if (chunk == null || chunk.isEmpty()) {
            return null;
        }
        int inX = blockX & 15;
        int inZ = blockZ & 15;
        Multiset<MapColor> colors = HashMultiset.create();
        int depth = 0;
        double height = 0.0D;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                int y = chunk.getHeightValue(dx + inX, dz + inZ) + 1;
                IBlockState state = Blocks.AIR.getDefaultState();
                if (y <= 1) {
                    state = Blocks.BEDROCK.getDefaultState();
                } else {
                    // Von der Hoehenkarte abwaerts bis zum ersten Block mit Kartenfarbe.
                    do {
                        --y;
                        state = chunk.getBlockState(dx + inX, y, dz + inZ);
                        pos.setPos((chunk.x << 4) + dx + inX, y, (chunk.z << 4) + dz + inZ);
                    } while (state.getMapColor(world, pos) == MapColor.AIR && y > 0);
                    if (y > 0 && state.getMaterial().isLiquid()) {
                        // Wassertiefe: Fluessigkeit zaehlen bis zum ersten festen Block.
                        int below = y - 1;
                        IBlockState under;
                        do {
                            under = chunk.getBlockState(dx + inX, below--, dz + inZ);
                            ++depth;
                        } while (below > 0 && under.getMaterial().isLiquid());
                    }
                }
                height += (double) y / (double) (size * size);
                colors.add(state.getMapColor(world, pos));
            }
        }
        depth /= size * size;
        MapColor color = Iterables.getFirst(Multisets.copyHighestCountFirst(colors), MapColor.AIR);
        return new Column(height, color, depth);
    }

    /**
     * Rechnet Pixel (px, pz) neu und traegt es ein, wenn es sich geaendert hat.
     * Unerkundete Pixel (0) bleiben leer, ausser reveal ist an.
     *
     * cache: schon gelesene Spalten dieses Durchgangs (Schluessel key(px, pz)),
     * damit die Nachbarn nicht doppelt gelesen werden.
     *
     * @return der Aufwand dafuer (fuer das Budget pro Tick): gelesene Spalten
     *         plus PIXEL_COST je gelesenem Pixel
     */
    static int update(World world, MapData data, int px, int pz, boolean reveal, Map<Integer, Column> cache) {
        if (px < 0 || px >= 128 || pz < 0 || pz >= 128) {
            return 0;
        }
        int index = px + pz * 128;
        byte old = data.colors[index];
        if (old == 0 && !reveal) {
            return 0;
        }
        int[] read = new int[1];
        Column here = column(world, data, px, pz, cache, read);
        if (here == null) {
            return read[0];
        }
        Column north = column(world, data, px, pz - 1, cache, read);
        int noise = (px + pz) & 1;
        int shade;
        if (north != null) {
            double slope = (here.height - north.height) * 4.0D / (double) ((1 << data.scale) + 4)
                    + ((double) noise - 0.5D) * 0.4D;
            shade = 1;
            if (slope > 0.6D) {
                shade = 2;
            }
            if (slope < -0.6D) {
                shade = 0;
            }
        } else {
            // Nachbar nicht geladen: die bisherige Helligkeit behalten.
            shade = old != 0 ? (old & 3) : 1;
        }
        if (here.color == MapColor.WATER) {
            double deep = (double) here.depth * 0.1D + (double) noise * 0.2D;
            shade = 1;
            if (deep < 0.5D) {
                shade = 2;
            }
            if (deep > 0.9D) {
                shade = 0;
            }
        }
        byte now = (byte) (here.color.colorIndex * 4 + shade);
        if (now != old) {
            data.colors[index] = now;
            // Markiert die Karte zum Speichern und das Pixel fuer alle, die sie sehen.
            data.updateMapData(px, pz);
        }
        return read[0];
    }

    /**
     * Der Chunk, wenn er geladen ist, sonst null. Auf dem Server am Speicher vorbei
     * gelesen: getLoadedChunk haelt einen Chunk, der gerade entladen werden soll,
     * wieder fest - das soll eine Karte nicht tun.
     */
    static Chunk loadedChunk(World world, int chunkX, int chunkZ) {
        IChunkProvider provider = world.getChunkProvider();
        if (provider instanceof ChunkProviderServer) {
            return ((ChunkProviderServer) provider).id2ChunkMap.get(ChunkPos.asLong(chunkX, chunkZ));
        }
        return provider.getLoadedChunk(chunkX, chunkZ);
    }

    static int key(int px, int pz) {
        return px * 256 + (pz + 1);
    }

    private static Column column(World world, MapData data, int px, int pz, Map<Integer, Column> cache, int[] read) {
        Integer k = Integer.valueOf(key(px, pz));
        if (cache.containsKey(k)) {
            return cache.get(k);
        }
        Column c = sample(world, data, px, pz);
        read[0] += columnsPerPixel(data) + PIXEL_COST;
        cache.put(k, c);
        return c;
    }
}
