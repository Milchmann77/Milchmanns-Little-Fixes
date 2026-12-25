package net.milchmann77.milifi.compat.cubic;

import java.lang.reflect.Field;

import io.github.opencubicchunks.cubicchunks.api.world.ICubeProviderServer;
import io.github.opencubicchunks.cubicchunks.api.world.ICubicWorldServer;
import io.github.opencubicchunks.cubicchunks.api.worldgen.ICubeGenerator;
import io.github.opencubicchunks.cubicchunks.core.server.CubeProviderServer;
import io.github.opencubicchunks.cubicchunks.core.server.ICubicPlayerList;
import io.github.opencubicchunks.cubicchunks.core.worldgen.generator.vanilla.VanillaCompatibilityGenerator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.world.WorldServer;

/**
 * Voraussage fuer DimensionEntry: Wie viele Wuerfel entstehen voraussichtlich neu, wenn
 * ein Spieler an einer Stelle ankommt? Cubic Chunks laedt um ihn einen Quader -
 * waagrecht die Sichtweite des Servers (in Chunks), senkrecht die vertikale Sichtweite
 * (in Wuerfeln) - und schickt ihm einen Wuerfel erst, wenn er fertig bevoelkert ist.
 * Was dafuer entsteht, haengt am Generator:
 * <ul>
 * <li>Vanilla-Kompatibilitaet (Mystcraft, RFTools - Generatoren fuer 256 Bloecke hohe
 * Chunks): Ein Wuerfel im Weltbereich (Wuerfel 0 bis 15) ist erst fertig, wenn seine
 * Saeule und die Nachbarsaeulen bevoelkert sind, und dafuer muessen deren Nachbarn
 * ganz erzeugt sein. Also: eine Saeule mehr ringsum, jede ganz (16 Wuerfel), dazu die
 * Teile des Quaders darueber und darunter.</li>
 * <li>sonst: der Quader und ein Wuerfel ringsum.</li>
 * </ul>
 * Gezaehlt wird nur, was es noch nicht gibt (geladen oder gespeichert). Nur laden, wenn
 * Cubic Chunks da ist.
 */
final class CubeForecast {

    /** Fragt, was es schon gibt. */
    interface Lookup {
        /** Gibt es die Saeule (geladen oder gespeichert)? Ohne sie gibt es keinen ihrer Wuerfel. */
        boolean column(int x, int z);

        /** Gibt es den Wuerfel (geladen oder gespeichert)? */
        boolean cube(int x, int y, int z);
    }

    /** Hoehe der Welt bei Vanilla-Kompatibilitaet, wenn der Generator sie nicht nennt. */
    static final int VANILLA_CUBES = 16;

    /** Waagrechte Sichtweite in Chunks. */
    final int horizontal;
    /** Senkrechte Sichtweite in Wuerfeln. */
    final int vertical;
    /** Der Wuerfel der Ankunft. */
    final int cx;
    final int cy;
    final int cz;
    /** Vanilla-Kompatibilitaet: Hoehe der Welt in Wuerfeln, sonst 0. */
    final int worldCubes;

    CubeForecast(int horizontal, int vertical, int cx, int cy, int cz, int worldCubes) {
        this.horizontal = Math.max(0, horizontal);
        this.vertical = Math.max(0, vertical);
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.worldCubes = Math.max(0, worldCubes);
    }

    /** Fuer eine Ankunft im Block (x, y, z) dieser Welt, mit den Sichtweiten des Servers. */
    static CubeForecast at(WorldServer world, int x, int y, int z) {
        MinecraftServer server = world.getMinecraftServer();
        return new CubeForecast(horizontal(server), vertical(server), x >> 4, y >> 4, z >> 4, worldCubes(world));
    }

    /** Fuer eine Welt, die es noch nicht gibt (neues Zeitalter): Vanilla-Kompatibilitaet, Ankunft in Hoehe y. */
    static CubeForecast fresh(MinecraftServer server, int y) {
        return new CubeForecast(horizontal(server), vertical(server), 0, y >> 4, 0, VANILLA_CUBES);
    }

    static int horizontal(MinecraftServer server) {
        PlayerList list = server == null ? null : server.getPlayerList();
        return list == null ? 10 : Math.max(1, list.getViewDistance());
    }

    static int vertical(MinecraftServer server) {
        PlayerList list = server == null ? null : server.getPlayerList();
        return list instanceof ICubicPlayerList ? Math.max(1, ((ICubicPlayerList) list).getVerticalViewDistance()) : 8;
    }

    /** Vanilla-Kompatibilitaet? Dann die Hoehe der Welt in Wuerfeln, sonst 0. */
    static int worldCubes(WorldServer world) {
        ICubeGenerator generator = ((ICubicWorldServer) world).getCubeGenerator();
        if (generator instanceof BilledCubeGenerator) {
            generator = ((BilledCubeGenerator) generator).wrapped();
        }
        if (!(generator instanceof VanillaCompatibilityGenerator)) {
            return 0;
        }
        try {
            Field height = VanillaCompatibilityGenerator.class.getDeclaredField("worldHeightCubes");
            height.setAccessible(true);
            int cubes = height.getInt(generator);
            return cubes > 0 ? cubes : VANILLA_CUBES;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return VANILLA_CUBES;
        }
    }

    /** Was Cubic Chunks in dieser Welt schon hat. */
    static Lookup lookup(WorldServer world) {
        final ICubeProviderServer cubes = ((ICubicWorldServer) world).getCubeCache();
        final CubeProviderServer core = cubes instanceof CubeProviderServer ? (CubeProviderServer) cubes : null;
        return new Lookup() {
            @Override
            public boolean column(int x, int z) {
                return core == null || core.getLoadedColumn(x, z) != null || core.getCubeIO().columnExists(x, z);
            }

            @Override
            public boolean cube(int x, int y, int z) {
                return cubes.isCubeGenerated(x, y, z);
            }
        };
    }

    // ------------------------------------------------------------------
    // Zaehlen
    // ------------------------------------------------------------------

    private boolean compat() {
        return worldCubes > 0;
    }

    /** Beruehrt der Quader den Weltbereich (Wuerfel 0 bis Hoehe-1)? */
    private boolean hitsWorld() {
        return compat() && cy + vertical >= 0 && cy - vertical <= worldCubes - 1;
    }

    /** Wie weit ringsum Saeulen dazukommen. */
    private int ring() {
        return compat() && !hitsWorld() ? 0 : 1;
    }

    /**
     * Die senkrechten Bereiche einer Saeule, je {von, bis}; inner: innerhalb der Sichtweite,
     * sonst eine der Saeulen ringsum.
     */
    private int[][] ranges(boolean inner) {
        int low = cy - vertical;
        int high = cy + vertical;
        if (!compat()) {
            return new int[][] {{low - 1, high + 1}};
        }
        if (!hitsWorld()) {
            return inner ? new int[][] {{low, high}} : new int[0][];
        }
        int top = worldCubes - 1;
        if (!inner) {
            return new int[][] {{0, top}};
        }
        int[][] all = new int[3][];
        int n = 0;
        all[n++] = new int[] {0, top};
        if (low < 0) {
            all[n++] = new int[] {low, -1};
        }
        if (high > top) {
            all[n++] = new int[] {top + 1, high};
        }
        int[][] used = new int[n][];
        System.arraycopy(all, 0, used, 0, n);
        return used;
    }

    private static long length(int[][] ranges) {
        long sum = 0L;
        for (int[] r : ranges) {
            sum += (long) r[1] - r[0] + 1L;
        }
        return sum;
    }

    /** Wie viele Wuerfel hoechstens neu entstehen - wenn es dort noch gar nichts gibt. */
    long upperBound() {
        long inner = 2L * horizontal + 1L;
        long outer = inner + 2L * ring();
        long innerColumns = inner * inner;
        long ringColumns = outer * outer - innerColumns;
        return innerColumns * length(ranges(true)) + ringColumns * length(ranges(false));
    }

    /**
     * Wie viele Wuerfel es dort noch nicht gibt. Hoert auf, sobald es mehr als stopAbove
     * sind (dann ist die Antwort nur "mehr als stopAbove").
     */
    long missing(Lookup lookup, long stopAbove) {
        int[][] inner = ranges(true);
        int[][] outer = ranges(false);
        int reach = horizontal + ring();
        long count = 0L;
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                boolean in = Math.abs(x - cx) <= horizontal && Math.abs(z - cz) <= horizontal;
                int[][] ranges = in ? inner : outer;
                if (ranges.length == 0) {
                    continue;
                }
                if (!lookup.column(x, z)) {
                    count += length(ranges);
                } else {
                    for (int[] r : ranges) {
                        for (int y = r[0]; y <= r[1]; y++) {
                            if (!lookup.cube(x, y, z)) {
                                count++;
                            }
                        }
                    }
                }
                if (count > stopAbove) {
                    return count;
                }
            }
        }
        return count;
    }
}
