package net.milchmann77.milifi.compat.waystones;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntFunction;
import java.util.function.Predicate;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * Orte, deren Waystone der Server noch nicht kennt - damit der Waystone-Kompass auch zur
 * naechsten Stadt zeigt, die noch gar nicht erzeugt ist.
 *
 * Terra++-Welten mit The Sky Is The Limit (Modul terraplusplus_structures): Dort steht je
 * echtem Ort ein Dorf, dessen Waystone den Namen des Ortes traegt, hoechstens drei Chunks neben
 * dem Ortspunkt. Die Ortsliste fragt milifi ueber Reflection: TerraStructures.STRUCTURES (Welt
 * -> CubicStructures), dessen Feld places (Terrain.Places) und Places.near(chunkX, chunkZ,
 * radius in Chunks), Ergebnis Terrain.Place mit x, z (Bloecke) und name. Das liest nur Daten im
 * Speicher - anders als /locate, das Doerfer erst plant und dabei bis zu 5 s wartet.
 *
 * Immer der naechste Ort, egal wie weit (Alessandro, 10.12.2026: vom Nullmeridian im Atlantik
 * zeigte der Kompass nach Visp, 3866 km, statt zur Kueste Afrikas): Findet sich im Quadrat bis
 * 16 km keiner sicher, sucht milifi in der ganzen Liste (Everything - die Felder x, z, cells und
 * data von TerraGemeinden, ein Durchgang ueber rund 225.000 Orte, etwa 2 ms). Was die Suche
 * findet, merkt sich Scan je Spieler, und es gilt, solange es sicher reicht.
 *
 * Andere Welten ohne Cubic Chunks: das naechste Dorf, das noch nicht erzeugt ist
 * (World.findNearestStructure("Village", ..., true)) - in Revelation-- hat jedes Dorf einen
 * Waystone (Generate in Villages = 1.0). Cubic-Chunks-Welten ohne Ortsliste fragt milifi nicht
 * (dort entscheidet der Generator, und das kann dauern).
 */
final class WaystoneTowns {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String STRUCTURES = "net.milchmann77.tsitl.compat.terraplusplus.TerraStructures";
    static final String PLACES = "net.milchmann77.tsitl.compat.structures.Terrain$Places";
    static final String PLACE = "net.milchmann77.tsitl.compat.structures.Terrain$Place";
    static final String GEMEINDEN = "net.milchmann77.tsitl.compat.terraplusplus.TerraGemeinden";
    /** Suchradien in Chunks (Quadrat): 1 km, 4 km, 16 km. */
    static final int[] RADII = {64, 256, 1024};
    /** Erste Suche in der ganzen Liste: so viele naechste Orte; zaehlt keiner davon, achtmal so viele. */
    static final int SCAN_FIRST = 64;
    /** TerraGemeinden.cells: (Zelle << 20) | Index. */
    static final long INDEX_MASK = (1L << 20) - 1L;

    /** Ein Ort: Ortspunkt (Bloecke) und Name. */
    static final class Town {
        final int x;
        final int z;
        final String name;

        Town(int x, int z, String name) {
            this.x = x;
            this.z = z;
            this.name = name == null ? "" : name;
        }

        double dist2(double px, double pz) {
            double dx = x + 0.5D - px;
            double dz = z + 0.5D - pz;
            return dx * dx + dz * dz;
        }
    }

    /**
     * Die ganze Ortsliste: Ortspunkte (x, z in Bloecken) und Namen je Index; cells nennt die Orte,
     * die in der Welt liegen (wie TerraGemeinden: (Zelle << 20) | Index - Orte ausserhalb der
     * Projektion fehlen dort, ihr x/z ist 0).
     */
    static class Everything {
        final int[] x;
        final int[] z;
        final long[] cells;
        final IntFunction<String> names;

        Everything(int[] x, int[] z, long[] cells, IntFunction<String> names) {
            this.x = x;
            this.z = z;
            this.cells = cells;
            this.names = names;
        }

        double dist2(int i, double px, double pz) {
            double dx = x[i] + 0.5D - px;
            double dz = z[i] + 0.5D - pz;
            return dx * dx + dz * dz;
        }

        Town town(int i) {
            return new Town(x[i], z[i], names.apply(i));
        }

        /** Die Indizes der k naechsten Orte, nach Abstand sortiert - ein Durchgang, Max-Heap mit k Plaetzen. */
        int[] nearest(double px, double pz, int k) {
            int cap = Math.max(1, Math.min(k, cells.length));
            double[] hd = new double[cap];
            int[] hi = new int[cap];
            int size = 0;
            for (long cell : cells) {
                int i = (int) (cell & INDEX_MASK);
                if (i >= x.length || i >= z.length) {
                    continue;
                }
                double d = dist2(i, px, pz);
                int c;
                if (size < cap) {
                    c = size++;
                    while (c > 0) {
                        int parent = (c - 1) >> 1;
                        if (hd[parent] >= d) {
                            break;
                        }
                        hd[c] = hd[parent];
                        hi[c] = hi[parent];
                        c = parent;
                    }
                } else if (d < hd[0]) {
                    c = siftDown(hd, hi, size, d);
                } else {
                    continue;
                }
                hd[c] = d;
                hi[c] = i;
            }
            // Heapsort: der groesste nach hinten, bis alles aufsteigend steht
            for (int end = size - 1; end > 0; end--) {
                double d = hd[end];
                int i = hi[end];
                hd[end] = hd[0];
                hi[end] = hi[0];
                int c = siftDown(hd, hi, end, d);
                hd[c] = d;
                hi[c] = i;
            }
            return Arrays.copyOf(hi, size);
        }

        /** Platz fuer d, von der Wurzel abwaerts im Max-Heap [0, size) - die Groesseren ruecken auf. */
        private static int siftDown(double[] hd, int[] hi, int size, double d) {
            int c = 0;
            while (true) {
                int child = 2 * c + 1;
                if (child >= size) {
                    return c;
                }
                if (child + 1 < size && hd[child + 1] > hd[child]) {
                    child++;
                }
                if (hd[child] <= d) {
                    return c;
                }
                hd[c] = hd[child];
                hi[c] = hi[child];
                c = child;
            }
        }
    }

    /**
     * Die letzte Suche in der ganzen Liste (je Spieler): von wo, die naechsten Orte von dort und wie
     * weit der letzte davon lag (reach; unendlich, wenn alle Orte dabei waren).
     */
    static final class Scan {
        long[] cells;
        double x;
        double z;
        int[] order;
        double reach;
        /** Wie oft die ganze Liste durchgesehen wurde (fuer Tests und das Log). */
        int scans;
    }

    private static boolean tsitlLooked;
    private static Field structuresField;
    private static Field placesField;
    private static Method nearMethod;
    private static Field placeX;
    private static Field placeZ;
    private static Field placeName;
    private static final Map<Class<?>, Method> CUBIC = new WeakHashMap<Class<?>, Method>();

    // die ganze Liste (TerraGemeinden)
    private static Class<?> allType;
    private static Field allX;
    private static Field allZ;
    private static Field allCells;
    private static Field allData;
    private static Method allName;
    private static boolean allBroken;

    private WaystoneTowns() {
    }

    /** Die Ortsliste von The Sky Is The Limit fuer diese Welt, oder null. */
    static Object places(World world) {
        if (!lookUpTsitl()) {
            return null;
        }
        try {
            Map<?, ?> all = (Map<?, ?>) structuresField.get(null);
            Object structures = all == null ? null : all.get(world);
            if (structures == null) {
                return null;
            }
            if (placesField == null || !placesField.getDeclaringClass().isInstance(structures)) {
                Field field = structures.getClass().getDeclaredField("places");
                field.setAccessible(true);
                placesField = field;
            }
            return placesField.get(structures);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken(e);
            return null;
        }
    }

    /** Die Orte im Quadrat um den Chunk (cx, cz) mit radius Chunks. */
    static List<Town> query(Object places, int cx, int cz, int radius) {
        try {
            List<?> raw = (List<?>) nearMethod.invoke(places, cx, cz, radius);
            if (raw == null || raw.isEmpty()) {
                return Collections.emptyList();
            }
            List<Town> towns = new ArrayList<Town>(raw.size());
            for (Object place : raw) {
                Object name = placeName.get(place);
                towns.add(new Town(placeX.getInt(place), placeZ.getInt(place), name == null ? "" : name.toString()));
            }
            return towns;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken(e);
            return Collections.emptyList();
        }
    }

    /**
     * Die ganze Ortsliste hinter places (TerraGemeinden), oder null: andere Ortsliste (etwa die leere,
     * wenn tsitl die Orte nicht in die Welt setzen konnte) oder Felder nicht wie erwartet.
     */
    static Everything everything(Object places) {
        if (allBroken || places == null) {
            return null;
        }
        Class<?> type = places.getClass();
        try {
            if (type != allType) {
                if (!GEMEINDEN.equals(type.getName())) {
                    return null;
                }
                Field fx = type.getDeclaredField("x");
                Field fz = type.getDeclaredField("z");
                Field fc = type.getDeclaredField("cells");
                Field fd = type.getDeclaredField("data");
                if (fx.getType() != int[].class || fz.getType() != int[].class || fc.getType() != long[].class) {
                    throw new NoSuchFieldException("x, z, cells mit anderen Typen");
                }
                Method name = fd.getType().getDeclaredMethod("name", int.class);
                fx.setAccessible(true);
                fz.setAccessible(true);
                fc.setAccessible(true);
                fd.setAccessible(true);
                name.setAccessible(true);
                allX = fx;
                allZ = fz;
                allCells = fc;
                allData = fd;
                allName = name;
                allType = type;
            }
            int[] xs = (int[]) allX.get(places);
            int[] zs = (int[]) allZ.get(places);
            long[] cells = (long[]) allCells.get(places);
            final Object data = allData.get(places);
            if (xs == null || zs == null || cells == null || data == null) {
                return null;
            }
            final Method name = allName;
            return new Everything(xs, zs, cells, new IntFunction<String>() {
                @Override
                public String apply(int i) {
                    try {
                        Object n = name.invoke(data, i);
                        return n == null ? "" : n.toString();
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    } catch (InvocationTargetException e) {
                        throw new IllegalStateException(e.getCause());
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            allBroken = true;
            LOG.warn("Waystone-Kompass: die ganze Ortsliste von The Sky Is The Limit ist nicht wie erwartet ({}) - "
                    + "der Kompass sucht Orte nur im Umkreis von 16 km.", e.toString());
            return null;
        }
    }

    /** Der naechste Ort, der zaehlt (skip: schon durch einen Waystone vertreten, oder leer). */
    static Town nearest(World world, double px, double pz, Predicate<Town> skip, Scan scan) {
        final Object places = places(world);
        if (places == null) {
            return null;
        }
        final int cx = MathHelper.floor(px) >> 4;
        final int cz = MathHelper.floor(pz) >> 4;
        IntFunction<List<Town>> square = new IntFunction<List<Town>>() {
            @Override
            public List<Town> apply(int radius) {
                return query(places, cx, cz, radius);
            }
        };
        Town town = nearest(square, null, px, pz, skip, scan);
        if (town != null && isSure(town, px, pz)) {
            return town;
        }
        // im Quadrat bis 16 km keiner sicher: die ganze Liste
        Everything all = everything(places);
        if (all == null) {
            return town;
        }
        try {
            return nearestEverywhere(all, px, pz, skip, scan);
        } catch (RuntimeException e) {
            allBroken = true;
            LOG.warn("Waystone-Kompass: die ganze Ortsliste von The Sky Is The Limit ist nicht wie erwartet ({}) - "
                    + "der Kompass sucht Orte nur im Umkreis von 16 km.", e.toString());
            return town;
        }
    }

    /** Liegt der Ort so nah, dass ihn schon das groesste Quadrat sicher als naechsten findet? */
    static boolean isSure(Town town, double px, double pz) {
        double sure = (RADII[RADII.length - 1] - 1) * 16.0D;
        return town.dist2(px, pz) <= sure * sure;
    }

    /**
     * Der naechste Ort, der zaehlt - erst mit wachsendem Suchquadrat. Ein Ort im Quadrat mit radius
     * Chunks ist sicher der naechste, wenn er naeher liegt als (radius - 1) * 16 Bloecke: jeder
     * naehere laege dann auch im Quadrat. Sonst wird weiter gesucht. Findet sich so keiner sicher,
     * gilt mit all die ganze Liste, ohne all der naechste im groessten Quadrat.
     */
    static Town nearest(IntFunction<List<Town>> query, Everything all, final double px, final double pz,
            Predicate<Town> skip, Scan scan) {
        Town fallback = null;
        for (int i = 0; i < RADII.length; i++) {
            int radius = RADII[i];
            List<Town> towns = new ArrayList<Town>(query.apply(radius));
            Collections.sort(towns, new Comparator<Town>() {
                @Override
                public int compare(Town a, Town b) {
                    return Double.compare(a.dist2(px, pz), b.dist2(px, pz));
                }
            });
            double sure = (radius - 1) * 16.0D;
            for (Town town : towns) {
                if (skip != null && skip.test(town)) {
                    continue;
                }
                if (town.dist2(px, pz) <= sure * sure) {
                    return town;
                }
                fallback = town;
                break;
            }
        }
        if (all != null) {
            return nearestEverywhere(all, px, pz, skip, scan);
        }
        return fallback;
    }

    /**
     * Der naechste Ort der ganzen Liste, der zaehlt. Aus der letzten Suche (scan): Jeder Ort, der
     * nicht unter den gemerkten ist, lag dort mindestens reach weit weg, ist jetzt also mindestens
     * reach minus den Weg seitdem weit weg. Liegt ein gemerkter, der zaehlt, naeher, ist er sicher
     * der naechste - sonst sucht ein neuer Durchgang die SCAN_FIRST naechsten (zaehlt keiner davon,
     * achtmal so viele).
     */
    static Town nearestEverywhere(Everything all, double px, double pz, Predicate<Town> skip, Scan scan) {
        if (scan != null && scan.cells == all.cells && scan.order != null) {
            double mx = px - scan.x;
            double mz = pz - scan.z;
            double moved = Math.sqrt(mx * mx + mz * mz);
            int[] order = scan.order;
            double[] d = new double[order.length];
            for (int j = 0; j < order.length; j++) {
                d[j] = all.dist2(order[j], px, pz);
            }
            boolean[] tried = new boolean[order.length];
            Town best = null;
            double bestD = 0.0D;
            while (best == null) {
                int pick = -1;
                for (int j = 0; j < order.length; j++) {
                    if (!tried[j] && (pick < 0 || d[j] < d[pick])) {
                        pick = j;
                    }
                }
                if (pick < 0) {
                    break;
                }
                tried[pick] = true;
                Town town = all.town(order[pick]);
                if (skip == null || !skip.test(town)) {
                    best = town;
                    bestD = d[pick];
                }
            }
            if (best != null && Math.sqrt(bestD) <= scan.reach - moved) {
                return best;
            }
            if (best == null && scan.reach == Double.POSITIVE_INFINITY) {
                return null;   // alle Orte waren dabei, keiner zaehlt
            }
        }
        for (int k = SCAN_FIRST; k > 0; k = k > Integer.MAX_VALUE / 8 ? -1 : k * 8) {
            int[] order = all.nearest(px, pz, k);
            boolean complete = order.length < k;
            if (scan != null) {
                scan.cells = all.cells;
                scan.x = px;
                scan.z = pz;
                scan.order = order;
                scan.reach = complete || order.length == 0 ? Double.POSITIVE_INFINITY
                        : Math.sqrt(all.dist2(order[order.length - 1], px, pz));
                scan.scans++;
            }
            for (int i : order) {
                Town town = all.town(i);
                if (skip == null || !skip.test(town)) {
                    return town;
                }
            }
            if (complete) {
                return null;
            }
        }
        return null;
    }

    /** Vanilla-Doerfer suchen? Nur in Welten ohne Cubic Chunks. */
    static boolean villages(World world) {
        return !cubic(world);
    }

    /** Das naechste Dorf, das noch nicht erzeugt ist; null, wenn keins. */
    static BlockPos village(WorldServer world, BlockPos from) {
        return world.findNearestStructure("Village", from, true);
    }

    /** Ist das eine Cubic-Chunks-Welt (ICubicWorld.isCubicWorld)? */
    static boolean cubic(World world) {
        Class<?> type = world.getClass();
        Method method;
        synchronized (CUBIC) {
            if (CUBIC.containsKey(type)) {
                method = CUBIC.get(type);
            } else {
                try {
                    method = type.getMethod("isCubicWorld");
                } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                    method = null;
                }
                CUBIC.put(type, method);
            }
        }
        if (method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(world));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Die Felder und Methoden von The Sky Is The Limit - einmal gesucht. */
    private static boolean lookUpTsitl() {
        if (tsitlLooked) {
            return nearMethod != null;
        }
        tsitlLooked = true;
        Class<?> structures;
        try {
            structures = Class.forName(STRUCTURES);
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
        try {
            Field field = structures.getDeclaredField("STRUCTURES");
            field.setAccessible(true);
            Class<?> places = Class.forName(PLACES);
            Class<?> place = Class.forName(PLACE);
            Method near = places.getMethod("near", int.class, int.class, int.class);
            placeX = place.getField("x");
            placeZ = place.getField("z");
            placeName = place.getField("name");
            structuresField = field;
            nearMethod = near;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Waystone-Kompass: die Ortsliste von The Sky Is The Limit ist nicht wie erwartet ({}) - "
                    + "der Kompass kennt nur Waystones.", e.toString());
            return false;
        }
    }

    private static void broken(Throwable e) {
        if (nearMethod != null || structuresField != null) {
            LOG.warn("Waystone-Kompass: die Ortsliste von The Sky Is The Limit ist nicht wie erwartet ({}) - "
                    + "der Kompass kennt nur Waystones.", e.toString());
        }
        nearMethod = null;
        structuresField = null;
    }
}
