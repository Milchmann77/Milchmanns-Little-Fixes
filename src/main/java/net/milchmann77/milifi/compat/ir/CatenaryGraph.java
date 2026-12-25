package net.milchmann77.milifi.compat.ir;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.util.math.BlockPos;

/**
 * Das gemerkte Fahrdraht-Netz einer Welt, ohne Zugriff auf die Welt (das macht CatenaryGrid).
 *
 * Knoten sind Gleisstuecke von Immersive Railroading mit Fahrdraht - Gleise mit eingebautem
 * Draht, Maste, Draehte als eigenes "Gleis" -, als Schluessel dient die Position ihres
 * Hauptblocks (unveraenderliche BlockPos). Kanten verbinden Stuecke, die sich beruehren.
 * Ein Unterwerk haengt an dem Stueck ueber ihm und speist alles, was ueber Kanten damit
 * verbunden ist - auch wenn ein Teil der Strecke gerade nicht geladen ist.
 *
 * Bis 26w51 waren die Schluessel gepackte Zahlen wie BlockPos.toLong() - darin hat y nur 12 Bit
 * (-2048 bis 2047). Mit Cubic Chunks (Ende bei y 59.000) lag jedes Stueck dann 57.344 Bloecke zu
 * tief. Gespeichert wird seitdem jede Position als drei Zahlen (Format 2); Format 1 wird noch
 * gelesen (fuer Hoehen bis 2047 verlustfrei).
 *
 * Ein Stueck ist "erkundet", wenn seine Nachbarn einmal abgesucht wurden; die Signatur merkt
 * sich seine Form, damit ein an derselben Stelle neu gebautes Stueck neu erkundet wird.
 */
final class CatenaryGraph {

    private final Map<BlockPos, Set<BlockPos>> adjacency = new HashMap<BlockPos, Set<BlockPos>>();
    private final Map<BlockPos, Integer> explored = new HashMap<BlockPos, Integer>();
    /** Unterwerk (Position) -> Stueck, an dem es haengt. */
    private final Map<BlockPos, BlockPos> feeders = new HashMap<BlockPos, BlockPos>();
    private int version;

    private int componentVersion = -1;
    private final Map<BlockPos, Integer> component = new HashMap<BlockPos, Integer>();
    private final List<BlockPos[]> componentFeeders = new ArrayList<BlockPos[]>();
    private final List<Integer> componentSizes = new ArrayList<Integer>();

    static final BlockPos[] NO_POSITIONS = new BlockPos[0];

    // ------------------------------------------------------------------
    // Abfragen
    // ------------------------------------------------------------------

    /** Zaehlt bei jeder Aenderung hoch (fuer Zwischenspeicher der Loks). */
    int version() {
        return version;
    }

    boolean has(BlockPos node) {
        return node != null && adjacency.containsKey(node);
    }

    boolean explored(BlockPos node) {
        return node != null && explored.containsKey(node);
    }

    /** Gemerkte Signatur eines erkundeten Stuecks, sonst null. */
    Integer signature(BlockPos node) {
        return explored.get(node);
    }

    int nodeCount() {
        return adjacency.size();
    }

    int edgeCount() {
        int sum = 0;
        for (Set<BlockPos> n : adjacency.values()) {
            sum += n.size();
        }
        return sum / 2;
    }

    Set<BlockPos> nodes() {
        return Collections.unmodifiableSet(adjacency.keySet());
    }

    Set<BlockPos> neighbours(BlockPos node) {
        Set<BlockPos> n = adjacency.get(node);
        return n == null ? Collections.<BlockPos>emptySet() : Collections.unmodifiableSet(n);
    }

    /** Stueck, an dem dieses Unterwerk haengt, oder null. */
    BlockPos feederNode(BlockPos feeder) {
        return feeders.get(feeder);
    }

    Set<BlockPos> feederPositions() {
        return Collections.unmodifiableSet(feeders.keySet());
    }

    /** Alle Unterwerke, die eines dieser Stuecke speisen (jedes nur einmal). */
    BlockPos[] feedersFor(BlockPos[] nodes) {
        if (nodes == null || nodes.length == 0) {
            return NO_POSITIONS;
        }
        components();
        Set<Integer> seen = new HashSet<Integer>();
        List<BlockPos[]> parts = new ArrayList<BlockPos[]>();
        int total = 0;
        for (BlockPos node : nodes) {
            Integer c = node == null ? null : component.get(node);
            if (c != null && seen.add(c)) {
                BlockPos[] f = componentFeeders.get(c.intValue());
                parts.add(f);
                total += f.length;
            }
        }
        if (parts.size() == 1) {
            return parts.get(0).clone();
        }
        BlockPos[] all = new BlockPos[total];
        int i = 0;
        for (BlockPos[] f : parts) {
            System.arraycopy(f, 0, all, i, f.length);
            i += f.length;
        }
        return all;
    }

    /** Wie viele Stuecke mit diesem zusammenhaengen (es selbst eingeschlossen), 0 wenn unbekannt. */
    int componentSize(BlockPos node) {
        components();
        Integer c = node == null ? null : component.get(node);
        return c == null ? 0 : componentSizes.get(c.intValue()).intValue();
    }

    /** Alle Stuecke, die mit diesem zusammenhaengen. */
    Set<BlockPos> componentOf(BlockPos node) {
        Set<BlockPos> all = new LinkedHashSet<BlockPos>();
        if (!has(node)) {
            return all;
        }
        ArrayDeque<BlockPos> todo = new ArrayDeque<BlockPos>();
        todo.add(node);
        all.add(node);
        while (!todo.isEmpty()) {
            for (BlockPos n : adjacency.get(todo.poll())) {
                if (all.add(n)) {
                    todo.add(n);
                }
            }
        }
        return all;
    }

    private void components() {
        if (componentVersion == version) {
            return;
        }
        component.clear();
        componentFeeders.clear();
        componentSizes.clear();
        ArrayDeque<BlockPos> todo = new ArrayDeque<BlockPos>();
        for (BlockPos start : adjacency.keySet()) {
            if (component.containsKey(start)) {
                continue;
            }
            Integer id = Integer.valueOf(componentSizes.size());
            int size = 0;
            component.put(start, id);
            todo.add(start);
            while (!todo.isEmpty()) {
                BlockPos n = todo.poll();
                size++;
                for (BlockPos m : adjacency.get(n)) {
                    if (!component.containsKey(m)) {
                        component.put(m, id);
                        todo.add(m);
                    }
                }
            }
            componentSizes.add(Integer.valueOf(size));
            componentFeeders.add(NO_POSITIONS);
        }
        Map<Integer, List<BlockPos>> byComponent = new HashMap<Integer, List<BlockPos>>();
        for (Map.Entry<BlockPos, BlockPos> e : feeders.entrySet()) {
            Integer c = component.get(e.getValue());
            if (c != null) {
                List<BlockPos> list = byComponent.get(c);
                if (list == null) {
                    list = new ArrayList<BlockPos>();
                    byComponent.put(c, list);
                }
                list.add(e.getKey());
            }
        }
        for (Map.Entry<Integer, List<BlockPos>> e : byComponent.entrySet()) {
            List<BlockPos> list = e.getValue();
            componentFeeders.set(e.getKey().intValue(), list.toArray(new BlockPos[list.size()]));
        }
        componentVersion = version;
    }

    // ------------------------------------------------------------------
    // Aenderungen (Positionen werden unveraenderlich gemacht)
    // ------------------------------------------------------------------

    /** Ein Stueck mit Fahrdraht bekannt machen (noch nicht erkundet). */
    boolean addNode(BlockPos node) {
        BlockPos n = node.toImmutable();
        if (adjacency.containsKey(n)) {
            return false;
        }
        adjacency.put(n, new HashSet<BlockPos>());
        version++;
        return true;
    }

    void addEdge(BlockPos a, BlockPos b) {
        if (a.equals(b)) {
            return;
        }
        BlockPos ia = a.toImmutable();
        BlockPos ib = b.toImmutable();
        addNode(ia);
        addNode(ib);
        if (adjacency.get(ia).add(ib)) {
            adjacency.get(ib).add(ia);
            version++;
        }
    }

    private void removeEdge(BlockPos a, BlockPos b) {
        Set<BlockPos> na = adjacency.get(a);
        Set<BlockPos> nb = adjacency.get(b);
        boolean changed = false;
        if (na != null) {
            changed |= na.remove(b);
        }
        if (nb != null) {
            changed |= nb.remove(a);
        }
        if (changed) {
            version++;
        }
    }

    /**
     * Ergebnis einer Erkundung eintragen. complete: alles war geladen, dann ersetzen die
     * gefundenen Nachbarn die alten; sonst kommen sie nur dazu (ein nicht geladener Nachbar
     * ist deshalb nicht weg).
     */
    void explored(BlockPos node, int signature, Collection<BlockPos> found, boolean complete) {
        BlockPos n = node.toImmutable();
        addNode(n);
        if (complete) {
            for (BlockPos old : new ArrayList<BlockPos>(adjacency.get(n))) {
                if (!found.contains(old)) {
                    removeEdge(n, old);
                }
            }
        }
        for (BlockPos m : found) {
            addEdge(n, m);
        }
        Integer before = explored.put(n, Integer.valueOf(signature));
        if (before == null || before.intValue() != signature) {
            version++;
        }
    }

    /** Neu erkunden lassen (die Form hat sich geaendert): Kanten weg, nicht mehr erkundet. */
    void forget(BlockPos node) {
        Set<BlockPos> around = adjacency.get(node);
        if (around != null) {
            for (BlockPos m : new ArrayList<BlockPos>(around)) {
                removeEdge(node, m);
            }
        }
        if (explored.remove(node) != null) {
            version++;
        }
    }

    /** Das Stueck gibt es nicht mehr (oder es hat keinen Fahrdraht): weg samt Kanten und Unterwerken. */
    void removeNode(BlockPos node) {
        if (!adjacency.containsKey(node)) {
            return;
        }
        forget(node);
        adjacency.remove(node);
        feeders.values().removeIf(v -> v.equals(node));
        version++;
    }

    /** Ein Unterwerk an ein Stueck haengen (das Stueck wird dabei bekannt). */
    void attachFeeder(BlockPos feeder, BlockPos node) {
        BlockPos n = node.toImmutable();
        addNode(n);
        BlockPos before = feeders.put(feeder.toImmutable(), n);
        if (before == null || !before.equals(n)) {
            version++;
        }
    }

    void detachFeeder(BlockPos feeder) {
        if (feeders.remove(feeder) != null) {
            version++;
        }
    }

    // ------------------------------------------------------------------
    // Speichern
    // ------------------------------------------------------------------

    /** Feste Reihenfolge zweier Positionen (jede Kante nur einmal speichern). */
    static int compare(BlockPos a, BlockPos b) {
        if (a.getX() != b.getX()) {
            return Integer.compare(a.getX(), b.getX());
        }
        if (a.getY() != b.getY()) {
            return Integer.compare(a.getY(), b.getY());
        }
        return Integer.compare(a.getZ(), b.getZ());
    }

    void write(NBTTagCompound tag) {
        List<BlockPos> nodes = new ArrayList<BlockPos>(adjacency.keySet());
        List<BlockPos> edges = new ArrayList<BlockPos>();
        for (Map.Entry<BlockPos, Set<BlockPos>> e : adjacency.entrySet()) {
            for (BlockPos b : e.getValue()) {
                if (compare(e.getKey(), b) < 0) {
                    edges.add(e.getKey());
                    edges.add(b);
                }
            }
        }
        List<BlockPos> exploredNodes = new ArrayList<BlockPos>(explored.size());
        int[] signatures = new int[explored.size()];
        int i = 0;
        for (Map.Entry<BlockPos, Integer> e : explored.entrySet()) {
            exploredNodes.add(e.getKey());
            signatures[i++] = e.getValue().intValue();
        }
        List<BlockPos> feederPairs = new ArrayList<BlockPos>(feeders.size() * 2);
        for (Map.Entry<BlockPos, BlockPos> e : feeders.entrySet()) {
            feederPairs.add(e.getKey());
            feederPairs.add(e.getValue());
        }
        tag.setInteger("Format", 2);
        tag.setTag("Nodes", new NBTTagIntArray(ints(nodes)));
        tag.setTag("Edges", new NBTTagIntArray(ints(edges)));
        tag.setTag("Explored", new NBTTagIntArray(ints(exploredNodes)));
        tag.setTag("Signatures", new NBTTagIntArray(signatures));
        tag.setTag("Feeders", new NBTTagIntArray(ints(feederPairs)));
    }

    void read(NBTTagCompound tag) {
        adjacency.clear();
        explored.clear();
        feeders.clear();
        version++;
        int format = tag.getInteger("Format");
        if (format != 1 && format != 2) {
            return;
        }
        BlockPos[] nodes = positions(tag, "Nodes", format);
        for (BlockPos node : nodes) {
            addNode(node);
        }
        BlockPos[] edges = positions(tag, "Edges", format);
        for (int i = 0; i + 1 < edges.length; i += 2) {
            addEdge(edges[i], edges[i + 1]);
        }
        BlockPos[] exploredNodes = positions(tag, "Explored", format);
        int[] signatures = tag.getIntArray("Signatures");
        for (int i = 0; i < exploredNodes.length && i < signatures.length; i++) {
            addNode(exploredNodes[i]);
            explored.put(exploredNodes[i], Integer.valueOf(signatures[i]));
        }
        BlockPos[] feederPairs = positions(tag, "Feeders", format);
        for (int i = 0; i + 1 < feederPairs.length; i += 2) {
            attachFeeder(feederPairs[i], feederPairs[i + 1]);
        }
    }

    /** Positionen als je drei int (x, y, z). */
    static int[] ints(List<BlockPos> positions) {
        int[] out = new int[positions.size() * 3];
        int i = 0;
        for (BlockPos p : positions) {
            out[i++] = p.getX();
            out[i++] = p.getY();
            out[i++] = p.getZ();
        }
        return out;
    }

    /** Positionen aus einem Eintrag: Format 2 je drei int, Format 1 je zwei int (eine gepackte Zahl). */
    static BlockPos[] positions(NBTTagCompound tag, String name, int format) {
        int[] ints = tag.getIntArray(name);
        if (format == 1) {
            BlockPos[] out = new BlockPos[ints.length / 2];
            for (int i = 0; i < out.length; i++) {
                out[i] = oldKey((long) ints[2 * i] << 32 | ints[2 * i + 1] & 0xFFFFFFFFL);
            }
            return out;
        }
        BlockPos[] out = new BlockPos[ints.length / 3];
        for (int i = 0; i < out.length; i++) {
            out[i] = new BlockPos(ints[3 * i], ints[3 * i + 1], ints[3 * i + 2]);
        }
        return out;
    }

    /** Ein Schluessel aus Format 1 (26 Bit x, 12 Bit y, 26 Bit z wie BlockPos.toLong). */
    static BlockPos oldKey(long key) {
        return new BlockPos((int) (key >> 38), (int) (key << 26 >> 52), (int) (key << 38 >> 38));
    }
}
