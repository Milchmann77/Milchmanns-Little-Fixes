package net.milchmann77.milifi.compat.ir;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import cam72cam.immersiverailroading.items.nbt.RailSettings;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.tile.TileRailBase;
import cam72cam.immersiverailroading.util.PlacementInfo;
import cam72cam.immersiverailroading.util.RailInfo;
import cam72cam.mod.block.BlockEntity;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.tileentity.TileEntitySubstation;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * Das Fahrdraht-Netz einer Welt (Dimension): welche Gleisstuecke mit Fahrdraht zusammenhaengen
 * und welche Unterwerke an ihnen haengen. Gespeichert in data/milifi_catenary.dat der
 * Dimension, damit eine Lok auch Strom bekommt, wenn die Strecke zum Unterwerk gerade nicht
 * geladen ist - das Unterwerk selbst muss geladen sein.
 *
 * Gefuellt wird es nach und nach (CatenaryExplorer, je Tick mit Zeitbudget):
 * - ein Unterwerk haengt sich an das Stueck mit Fahrdraht ueber ihm (Mast, Gleis mit Draht);
 * - von dort, und von jedem Stueck, unter dem eine E-Lok faehrt, werden die geladenen
 *   Nachbarn erkundet;
 * - neu gebaute Stuecke (Blockaenderung an einem Gleisblock) werden gleich erkundet;
 * - abgebaute oder umgebaute Stuecke fallen heraus, sobald sie geprueft werden (Blockaenderung
 *   am Hauptblock, regelmaessig reihum, beim Erkunden).
 */
public final class CatenaryGrid extends WorldSavedData {

    public static final String NAME = "milifi_catenary";
    /** Erkunden je Tick: hoechstens so viele Stellen ansehen (wird ein Stueck fertig, darf es mehr sein). */
    static final int LOOKUP_BUDGET = 40000;
    /** Geaenderte Bloecke je Tick. */
    static final int TOUCH_BUDGET = 512;
    /** Hoechstens so viele geaenderte Bloecke vormerken. */
    static final int TOUCH_MAX = 100000;
    /** Alle so viele Ticks werden ein paar Stuecke geprueft und die Unterwerke neu angehaengt. */
    static final int VALIDATE_EVERY = 20;
    static final int VALIDATE_COUNT = 16;

    private static final Map<World, CatenaryGrid> GRIDS = new WeakHashMap<World, CatenaryGrid>();
    private static Block railBlock;
    private static Block railGag;
    private static boolean railLooked;

    final CatenaryGraph graph = new CatenaryGraph();
    private final ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
    private final Set<BlockPos> queued = new HashSet<BlockPos>();
    private final Set<BlockPos> touched = new LinkedHashSet<BlockPos>();
    private List<BlockPos> validation = new ArrayList<BlockPos>();
    private int validationIndex;
    private int savedVersion = Integer.MIN_VALUE;

    public CatenaryGrid(String name) {
        super(name);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        graph.read(tag);
        savedVersion = graph.version();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        graph.write(tag);
        return tag;
    }

    // ------------------------------------------------------------------
    // Zugriff
    // ------------------------------------------------------------------

    /** Das Netz dieser Welt (nur auf dem Server aufrufen). */
    static CatenaryGrid get(World world) {
        CatenaryGrid grid = GRIDS.get(world);
        if (grid == null) {
            MapStorage storage = world.getPerWorldStorage();
            grid = (CatenaryGrid) storage.getOrLoadData(CatenaryGrid.class, NAME);
            if (grid == null) {
                grid = new CatenaryGrid(NAME);
                storage.setData(NAME, grid);
            }
            GRIDS.put(world, grid);
        }
        return grid;
    }

    /** Nach jeder Aenderung: speichern lassen. */
    private void changed() {
        if (graph.version() != savedVersion) {
            savedVersion = graph.version();
            markDirty();
        }
    }

    CatenaryExplorer explorer(World world) {
        return new CatenaryExplorer(new WorldRails(world), graph, ElectricTrains::catenary,
                Milchmann77ConfigHandler.irCatenaryHeight);
    }

    /** Zaehlt bei jeder Aenderung des Netzes hoch. */
    static int version(World world) {
        return get(world).graph.version();
    }

    /**
     * Fuer eine Lok unter dem Fahrdraht: die Unterwerke, die diese Stuecke speisen. Noch nicht
     * erkundete Stuecke werden gleich erkundet - eine Lok auf einem neuen Stueck findet so
     * sofort den Anschluss an das Stueck, von dem sie kommt.
     */
    static BlockPos[] feeders(World world, BlockPos[] pieces) {
        CatenaryGrid grid = get(world);
        BlockPos[] feeders = grid.feeders(pieces.length == 0 ? null : grid.explorer(world), pieces);
        grid.changed();
        return feeders;
    }

    BlockPos[] feeders(CatenaryExplorer explorer, BlockPos[] pieces) {
        for (BlockPos piece : pieces) {
            if (!graph.explored(piece)) {
                graph.addNode(piece);
                exploreNow(explorer, piece);
            }
        }
        return graph.feedersFor(pieces);
    }

    /** Ein Unterwerk wurde abgebaut. */
    public static void feederRemoved(World world, BlockPos pos) {
        CatenaryGrid grid = get(world);
        grid.graph.detachFeeder(pos.toImmutable());
        grid.changed();
    }

    /** Was ein Rechtsklick auf ein Unterwerk zeigt. */
    public static final class Status {
        public final boolean attached;
        /** Gleisstuecke mit Fahrdraht im Netz. */
        public final int pieces;
        /** Unterwerke im Netz, davon geladen. */
        public final int feeders;
        public final int loadedFeeders;

        Status(boolean attached, int pieces, int feeders, int loadedFeeders) {
            this.attached = attached;
            this.pieces = pieces;
            this.feeders = feeders;
            this.loadedFeeders = loadedFeeders;
        }
    }

    /** Unterwerk jetzt anhaengen, sein Netz neu absuchen lassen und Zahlen dazu. */
    public static Status status(World world, BlockPos pos) {
        CatenaryGrid grid = get(world);
        BlockPos piece = grid.status(grid.explorer(world), pos.toImmutable());
        grid.changed();
        if (piece == null) {
            return new Status(false, 0, 0, 0);
        }
        BlockPos[] feeders = grid.graph.feedersFor(new BlockPos[] {piece});
        return new Status(true, grid.graph.componentSize(piece), feeders.length,
                TileEntitySubstation.countLoaded(world, feeders));
    }

    /** Unterwerk anhaengen und sein Netz neu absuchen lassen; das Stueck ueber ihm oder null. */
    BlockPos status(CatenaryExplorer explorer, BlockPos feeder) {
        attach(explorer, feeder);
        BlockPos piece = graph.feederNode(feeder);
        if (piece == null) {
            return null;
        }
        if (!graph.explored(piece)) {
            exploreNow(explorer, piece);
        }
        rescan(explorer, piece);
        return piece;
    }

    // ------------------------------------------------------------------
    // Ereignisse (CatenaryEvents)
    // ------------------------------------------------------------------

    /** Ende jedes Server-Ticks einer Welt. */
    static void tick(World world) {
        CatenaryGrid grid = GRIDS.get(world);
        if (grid != null) {
            grid.update(world);
        } else if (!TileEntitySubstation.loadedPositions(world).isEmpty()) {
            get(world).update(world);
        }
    }

    /** Ein Block hat sich geaendert (NeighborNotifyEvent): Gleisbloecke und Hauptbloecke merken. */
    static void blockChanged(World world, BlockPos pos, IBlockState state) {
        boolean rail = isRail(state.getBlock());
        CatenaryGrid grid = rail ? get(world) : GRIDS.get(world);
        if (grid == null) {
            return;
        }
        BlockPos key = pos.toImmutable();
        if (rail || grid.graph.has(key)) {
            grid.touch(key);
        }
    }

    /** Diesen Block beim naechsten Tick ansehen. */
    void touch(BlockPos key) {
        if (touched.size() < TOUCH_MAX) {
            touched.add(key.toImmutable());
        }
    }

    static void unload(World world) {
        GRIDS.remove(world);
    }

    static boolean isRail(Block block) {
        if (!railLooked) {
            railLooked = true;
            railBlock = lookup("block_rail");
            railGag = lookup("block_rail_gag");
        }
        return block != null && (block == railBlock || block == railGag);
    }

    private static Block lookup(String name) {
        Block block = Block.REGISTRY.getObject(new ResourceLocation("immersiverailroading", name));
        return block == Blocks.AIR ? null : block;
    }

    // ------------------------------------------------------------------
    // Arbeit je Tick
    // ------------------------------------------------------------------

    void update(World world) {
        update(explorer(world), world.getTotalWorldTime(), TileEntitySubstation.loadedPositions(world));
        changed();
    }

    /** Die Arbeit eines Ticks; feeders: die geladenen Unterwerke. */
    void update(CatenaryExplorer explorer, long time, Collection<BlockPos> feeders) {
        // 1. geaenderte Bloecke
        int n = 0;
        Iterator<BlockPos> it = touched.iterator();
        while (it.hasNext() && n++ < TOUCH_BUDGET) {
            BlockPos key = it.next();
            it.remove();
            touch(explorer, key);
        }
        // 2. Unterwerke anhaengen, Stuecke pruefen
        if (time % VALIDATE_EVERY == 0) {
            for (BlockPos feeder : new ArrayList<BlockPos>(feeders)) {
                attach(explorer, feeder);
            }
            validate(explorer, VALIDATE_COUNT);
        }
        // 3. erkunden
        int budget = LOOKUP_BUDGET;
        while (!queue.isEmpty() && budget > 0) {
            BlockPos piece = queue.poll();
            queued.remove(piece);
            exploreNow(explorer, piece);
            budget -= Math.max(1, explorer.lookups);
        }
    }

    /** Noch zu erkunden (fuer Tests). */
    int pending() {
        return queue.size() + touched.size();
    }

    private void enqueue(BlockPos piece) {
        BlockPos p = piece.toImmutable();
        if (queued.add(p)) {
            queue.add(p);
        }
    }

    /** Erkunden, und die geladenen, noch unbekannten Nachbarn vormerken. */
    private void exploreNow(CatenaryExplorer explorer, BlockPos piece) {
        if (explorer.explore(piece) == CatenaryExplorer.EXPLORED) {
            for (BlockPos k : new ArrayList<BlockPos>(graph.neighbours(piece))) {
                if (!graph.explored(k) && explorer.view.loaded(k.getX(), k.getY(), k.getZ())) {
                    enqueue(k);
                }
            }
        }
    }

    /** Ein Gleisblock oder der Hauptblock eines bekannten Stuecks hat sich geaendert. */
    private void touch(CatenaryExplorer explorer, BlockPos key) {
        if (graph.has(key)) {
            enqueue(key);
        }
        int x = key.getX();
        int y = key.getY();
        int z = key.getZ();
        CatenaryExplorer.RailView view = explorer.view;
        if (!view.loaded(x, y, z)) {
            return;
        }
        BlockPos top = view.top(x, y, z);
        if (top == null) {
            return;
        }
        if (graph.has(top)) {
            CatenaryExplorer.Piece p = view.piece(top);
            Integer sig = graph.signature(top);
            if (p != null && p != CatenaryExplorer.UNLOADED && (sig == null || sig.intValue() != p.signature)) {
                enqueue(top);
            }
        } else if (explorer.catenary(top, null)) {
            graph.addNode(top);
            enqueue(top);
        }
    }

    /** Ein Unterwerk an das Stueck ueber ihm haengen (oder abhaengen, wenn dort keins mehr ist). */
    private void attach(CatenaryExplorer explorer, BlockPos feeder) {
        BlockPos piece = explorer.feederPiece(feeder.getX(), feeder.getY(), feeder.getZ());
        if (piece == CatenaryExplorer.UNKNOWN) {
            return;
        }
        if (piece == null) {
            graph.detachFeeder(feeder);
            return;
        }
        graph.attachFeeder(feeder, piece);
        if (!graph.explored(piece)) {
            enqueue(piece);
        }
    }

    /** Alle geladenen Stuecke eines Netzes neu erkunden lassen. */
    private void rescan(CatenaryExplorer explorer, BlockPos piece) {
        for (BlockPos k : graph.componentOf(piece)) {
            if (explorer.view.loaded(k.getX(), k.getY(), k.getZ())) {
                enqueue(k);
            }
        }
    }

    /** Ein paar Stuecke reihum pruefen: noch da, noch mit Fahrdraht, noch dieselbe Form? */
    private void validate(CatenaryExplorer explorer, int count) {
        if (validationIndex >= validation.size()) {
            validation = new ArrayList<BlockPos>(graph.nodes());
            validationIndex = 0;
        }
        for (int i = 0; i < count && validationIndex < validation.size(); i++) {
            BlockPos k = validation.get(validationIndex++);
            if (!graph.has(k)) {
                continue;
            }
            CatenaryExplorer.Piece p = explorer.view.piece(k);
            if (p == CatenaryExplorer.UNLOADED) {
                continue;
            }
            if (p == null || p.track == null || !explorer.catenaryTrack.test(p.track)) {
                graph.removeNode(k);
                continue;
            }
            Integer sig = graph.signature(k);
            if (sig == null || sig.intValue() != p.signature) {
                enqueue(k);
            }
        }
    }

    // ------------------------------------------------------------------
    // Die Welt fuer den CatenaryExplorer
    // ------------------------------------------------------------------

    /** Gleise von Immersive Railroading in einer geladenen Welt, ohne Chunks zu laden. */
    static final class WorldRails implements CatenaryExplorer.RailView {
        private final World world;
        private boolean cubeKnown;
        private int cubeX;
        private int cubeY;
        private int cubeZ;
        private boolean lastLoaded;
        private boolean railKnown;
        private int railX;
        private int railY;
        private int railZ;
        private TileRailBase lastRail;

        WorldRails(World world) {
            this.world = world;
        }

        /** Ueber oder unter der Bauhoehe ist nichts - das zaehlt als geladen. */
        @Override
        public boolean loaded(int x, int y, int z) {
            int cx = x >> 4;
            int cy = y >> 4;
            int cz = z >> 4;
            if (!cubeKnown || cx != cubeX || cy != cubeY || cz != cubeZ) {
                cubeKnown = true;
                cubeX = cx;
                cubeY = cy;
                cubeZ = cz;
                BlockPos pos = new BlockPos(x, y, z);
                lastLoaded = world.isOutsideBuildHeight(pos) || world.isBlockLoaded(pos);
            }
            return lastLoaded;
        }

        /** Der Gleisblock an dieser Stelle (der Chunk muss geladen sein). */
        private TileRailBase rail(int x, int y, int z) {
            if (railKnown && x == railX && y == railY && z == railZ) {
                return lastRail;
            }
            railKnown = true;
            railX = x;
            railY = y;
            railZ = z;
            lastRail = null;
            BlockPos pos = new BlockPos(x, y, z);
            if (world.isOutsideBuildHeight(pos)) {
                return null;
            }
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof cam72cam.mod.block.tile.TileEntity) {
                BlockEntity be = ((cam72cam.mod.block.tile.TileEntity) te).instance();
                if (be instanceof TileRailBase) {
                    lastRail = (TileRailBase) be;
                }
            }
            return lastRail;
        }

        @Override
        public BlockPos top(int x, int y, int z) {
            TileRailBase rail = rail(x, y, z);
            return rail == null ? null : key(rail.getParent());
        }

        @Override
        public BlockPos replaced(int x, int y, int z) {
            TileRailBase rail = rail(x, y, z);
            if (rail == null || rail.getReplaced() == null) {
                return null;
            }
            TileRailBase below = rail.getReplacedTile();
            return below == null ? null : key(below.getParent());
        }

        @Override
        public CatenaryExplorer.Piece piece(BlockPos key) {
            int x = key.getX();
            int y = key.getY();
            int z = key.getZ();
            if (!loaded(x, y, z)) {
                return CatenaryExplorer.UNLOADED;
            }
            TileRailBase rail = rail(x, y, z);
            TileRail part = null;
            // der Hauptblock selbst, oder unter einem Gleis, das darueber gebaut ist
            for (int depth = 0; rail != null && depth < 4; depth++) {
                if (rail instanceof TileRail && ((TileRail) rail).info != null) {
                    if (key.equals(key(rail.getParent()))) {
                        return piece((TileRail) rail);
                    }
                    if (part == null) {
                        part = (TileRail) rail;
                    }
                }
                rail = rail.getReplaced() == null ? null : rail.getReplacedTile();
            }
            // Teilstueck eines langen Gleises: Immersive Railroading teilt es (BuilderCubicCurve, Sehne ueber 158);
            // der Hauptblock jedes weiteren Teils zeigt aufs erste Stueck, seine uebrigen Bloecke aber auf ihn
            // (bis 26w51 galt so ein Teil als "kein Gleis" - ein langer Draht hatte hinter dem ersten Teil
            // keinen Strom)
            return part == null ? null : piece(part);
        }

        private static CatenaryExplorer.Piece piece(TileRail rail) {
            return new CatenaryExplorer.Piece(rail.info.settings.track, signature(rail.info));
        }

        /** Position eines Hauptblocks als Schluessel (null bleibt null). */
        static BlockPos key(Vec3i pos) {
            return pos == null ? null : new BlockPos(pos.x, pos.y, pos.z);
        }
    }

    /** Form eines Stuecks - aendert sich, wenn an derselben Stelle anders gebaut wird. */
    static int signature(RailInfo info) {
        RailSettings s = info.settings;
        int h = 17;
        h = 31 * h + (s.track == null ? 0 : s.track.hashCode());
        h = 31 * h + (s.type == null ? 0 : s.type.name().hashCode());
        h = 31 * h + s.length;
        h = 31 * h + Float.floatToIntBits(s.degrees);
        h = 31 * h + Float.floatToIntBits(s.curvosity);
        h = 31 * h + (s.gauge == null ? 0 : Double.hashCode(s.gauge.value()));
        h = 31 * h + placement(info.placementInfo);
        h = 31 * h + placement(info.customInfo);
        return h;
    }

    private static int placement(PlacementInfo p) {
        if (p == null) {
            return 0;
        }
        int h = Float.floatToIntBits(p.yaw);
        h = 31 * h + (p.direction == null ? 0 : p.direction.name().hashCode());
        h = 31 * h + vec(p.placementPosition);
        h = 31 * h + vec(p.control);
        return h;
    }

    private static int vec(Vec3d v) {
        if (v == null) {
            return 0;
        }
        return (Double.hashCode(v.x) * 31 + Double.hashCode(v.y)) * 31 + Double.hashCode(v.z);
    }
}
