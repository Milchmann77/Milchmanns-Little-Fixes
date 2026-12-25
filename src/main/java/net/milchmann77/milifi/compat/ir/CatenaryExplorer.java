package net.milchmann77.milifi.compat.ir;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.util.math.BlockPos;

/**
 * Sucht in der Welt, welche Gleisstuecke mit Fahrdraht sich beruehren, und traegt das in den
 * CatenaryGraph ein. Die Welt sieht es nur ueber RailView (im Spiel CatenaryGrid.WorldRails,
 * im Test eine Attrappe).
 *
 * Ein Stueck erkunden: alle Bloecke einsammeln, die zu ihm gehoeren (auch dort, wo ein anderes
 * Gleis darueber gebaut ist - eine Kreuzung oder ein Mast auf dem Gleis), dann um jeden Block
 * bis SIDE Bloecke zur Seite und height Bloecke nach oben und unten nach anderen Stuecken mit
 * Fahrdraht suchen. So haengt ein Mast neben dem Gleis am Gleis mit eingebautem Draht, und ein
 * Draht, der als eigenes "Gleis" in der Hoehe liegt, am Mast darunter.
 */
final class CatenaryExplorer {

    /** Ergebnis von explore. */
    static final int EXPLORED = 0;
    static final int REMOVED = 1;
    static final int DEFERRED = 2;

    /** Was ueber ein Gleisstueck bekannt ist (ueber seinen Hauptblock). */
    static final class Piece {
        /** Gleisart, z. B. "immersiverailroading:track/rails_wire.json". */
        final String track;
        /** Form des Stuecks (Art, Laenge, Winkel, Lage ...). */
        final int signature;

        Piece(String track, int signature) {
            this.track = track;
            this.signature = signature;
        }
    }

    /** Hauptblock nicht geladen: weiss man nicht. */
    static final Piece UNLOADED = new Piece(null, 0);

    /** feederPiece: ueber dem Unterwerk ist etwas nicht geladen, spaeter nochmal (nur gleich mit ==). */
    static final BlockPos UNKNOWN = new BlockPos(0, Integer.MIN_VALUE, 0);

    /** Die Welt, so weit die Suche sie braucht. */
    interface RailView {
        /** Ist der Chunk dieses Blocks geladen? */
        boolean loaded(int x, int y, int z);

        /** Hauptblock (Schluessel) des obersten Gleisstuecks an dieser Stelle, oder null. */
        BlockPos top(int x, int y, int z);

        /** Hauptblock des Stuecks, das hier darunter liegt (Kreuzung, Mast auf dem Gleis), oder null. */
        BlockPos replaced(int x, int y, int z);

        /** Das Stueck mit diesem Hauptblock: UNLOADED, null wenn es nicht (mehr) da ist. */
        Piece piece(BlockPos key);
    }

    /** Hoechstens so viele Bloecke je Stueck (ein sehr langes freies Gleis ist ueber 1000 lang). */
    static final int MAX_BLOCKS = 16384;
    /**
     * So viele Bloecke zur Seite gelten Stuecke noch als verbunden - ein Mast darf mit einem
     * Block Abstand neben dem Gleis stehen.
     */
    static final int SIDE = 2;

    final RailView view;
    final CatenaryGraph graph;
    final Predicate<String> catenaryTrack;
    final int height;
    /** Wie viele Stellen zuletzt angesehen wurden (fuer das Zeitbudget je Tick). */
    int lookups;

    CatenaryExplorer(RailView view, CatenaryGraph graph, Predicate<String> catenaryTrack, int height) {
        this.view = view;
        this.graph = graph;
        this.catenaryTrack = catenaryTrack;
        this.height = Math.max(1, height);
    }

    /** Hat dieses Stueck Fahrdraht? Bekannte Knoten ja, sonst nach der Gleisart (nur wenn geladen). */
    boolean catenary(BlockPos key, Map<BlockPos, Boolean> cache) {
        if (key == null) {
            return false;
        }
        if (graph.has(key)) {
            return true;
        }
        Boolean known = cache == null ? null : cache.get(key);
        if (known == null) {
            Piece p = view.piece(key);
            known = Boolean.valueOf(p != null && p != UNLOADED && p.track != null && catenaryTrack.test(p.track));
            if (cache != null) {
                cache.put(key, known);
            }
        }
        return known.booleanValue();
    }

    /**
     * Ein Stueck pruefen und seine Nachbarn suchen. REMOVED: es ist weg oder hat keinen
     * Fahrdraht mehr (aus dem Netz genommen). DEFERRED: sein Hauptblock ist nicht geladen.
     */
    int explore(BlockPos key) {
        lookups = 0;
        Piece me = view.piece(key);
        if (me == UNLOADED) {
            return DEFERRED;
        }
        if (me == null || me.track == null || !catenaryTrack.test(me.track)) {
            graph.removeNode(key);
            return REMOVED;
        }
        boolean complete = true;
        // 1. Bloecke des Stuecks
        Set<BlockPos> blocks = new LinkedHashSet<BlockPos>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<BlockPos>();
        Set<BlockPos> seen = new HashSet<BlockPos>();
        BlockPos start = key.toImmutable();
        blocks.add(start);
        seen.add(start);
        todo.add(start);
        while (!todo.isEmpty()) {
            BlockPos b = todo.poll();
            int bx = b.getX();
            int by = b.getY();
            int bz = b.getZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        int x = bx + dx;
                        int y = by + dy;
                        int z = bz + dz;
                        BlockPos n = new BlockPos(x, y, z);
                        if (!seen.add(n)) {
                            continue;
                        }
                        lookups++;
                        if (!view.loaded(x, y, z)) {
                            complete = false;
                            continue;
                        }
                        if (belongs(key, x, y, z)) {
                            if (blocks.size() >= MAX_BLOCKS) {
                                complete = false;
                                continue;
                            }
                            blocks.add(n);
                            todo.add(n);
                        }
                    }
                }
            }
        }
        // 2. Spalten rund um die Bloecke: SIDE zur Seite, height nach oben und unten
        Map<Long, int[]> columns = new HashMap<Long, int[]>();
        for (BlockPos b : blocks) {
            int bx = b.getX();
            int by = b.getY();
            int bz = b.getZ();
            for (int dx = -SIDE; dx <= SIDE; dx++) {
                for (int dz = -SIDE; dz <= SIDE; dz++) {
                    Long c = Long.valueOf(column(bx + dx, bz + dz));
                    int[] range = columns.get(c);
                    if (range == null) {
                        columns.put(c, new int[] {by, by});
                    } else {
                        range[0] = Math.min(range[0], by);
                        range[1] = Math.max(range[1], by);
                    }
                }
            }
        }
        Set<BlockPos> found = new LinkedHashSet<BlockPos>();
        Map<BlockPos, Boolean> cache = new HashMap<BlockPos, Boolean>();
        for (Map.Entry<Long, int[]> column : columns.entrySet()) {
            int x = (int) (column.getKey().longValue() >> 32);
            int z = (int) column.getKey().longValue();
            int from = column.getValue()[0] - height;
            int to = column.getValue()[1] + height;
            for (int y = from; y <= to; y++) {
                lookups++;
                if (!view.loaded(x, y, z)) {
                    complete = false;
                    continue;
                }
                BlockPos t = view.top(x, y, z);
                if (t == null) {
                    continue;
                }
                if (!t.equals(key) && catenary(t, cache)) {
                    found.add(t.toImmutable());
                }
                BlockPos r = view.replaced(x, y, z);
                if (r != null && !r.equals(key) && catenary(r, cache)) {
                    found.add(r.toImmutable());
                }
            }
        }
        graph.explored(key, me.signature, found, complete);
        return EXPLORED;
    }

    /** Spalte (x, z) als Zahl: je 32 Bit, verlustfrei. */
    static long column(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    /** Gehoert dieser Block zum Stueck key - oben oder darunter? */
    private boolean belongs(BlockPos key, int x, int y, int z) {
        BlockPos t = view.top(x, y, z);
        if (t == null) {
            return false;
        }
        return t.equals(key) || key.equals(view.replaced(x, y, z));
    }

    /**
     * Das Stueck mit Fahrdraht ueber einem Unterwerk: in der Spalte darueber bis height + 1
     * Bloecke hoch das erste - ein Mast, ein Gleis mit Draht, oder ein Draht ueber einem Gleis
     * ohne. null, wenn keins da ist; UNKNOWN, wenn ein Teil davon nicht geladen ist.
     */
    BlockPos feederPiece(int x, int y, int z) {
        Map<BlockPos, Boolean> cache = new HashMap<BlockPos, Boolean>();
        boolean unknown = false;
        for (int up = y + 1; up <= y + 1 + height; up++) {
            if (!view.loaded(x, up, z)) {
                return UNKNOWN;
            }
            BlockPos t = view.top(x, up, z);
            if (t == null) {
                continue;
            }
            if (catenary(t, cache)) {
                return t.toImmutable();
            }
            unknown |= view.piece(t) == UNLOADED;
            BlockPos r = view.replaced(x, up, z);
            if (r != null && catenary(r, cache)) {
                return r.toImmutable();
            }
            unknown |= r != null && view.piece(r) == UNLOADED;
        }
        return unknown ? UNKNOWN : null;
    }
}
