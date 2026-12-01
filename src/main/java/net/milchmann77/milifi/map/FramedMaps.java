package net.milchmann77.milifi.map;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Karten in einem Rahmen aktualisieren sich selbst.
 *
 * In Minecraft zeichnet eine Karte nur weiter, solange jemand sie in der Hand
 * haelt und in der Gegend ist. Ein Rahmen zeigt nur den gespeicherten Stand -
 * eine Kartenwand bleibt also fuer immer, wie sie war.
 *
 * Hier merkt sich der Server, welche Karten in Rahmen haengen
 * (FramedMapRegistry, auch fuer Rahmen in nicht geladenen Chunks). Aendert sich
 * im Gebiet so einer Karte ein Block an der Oberflaeche, wird das Pixel neu
 * gerechnet - und das suedlich davon, dessen Helligkeit vom Nachbarn abhaengt
 * (MapPixels, dieselbe Rechnung wie in Minecraft). Den Rest erledigt Minecraft:
 * Wer die Karte sieht - im Rahmen, in der Hand, im Inventar -, bekommt die
 * geaenderten Pixel geschickt, auch die Gaeste im LAN.
 *
 * Nur schon erkundete Pixel werden neu gerechnet, unerkundete bleiben leer
 * (Config). Nether-Karten nicht: dort zeigt Minecraft ohnehin nur Rauschen.
 * Chunks werden dafuer nie geladen.
 */
public final class FramedMaps {

    /** Alle so viele Ticks wird nachgesehen, was die geladenen Rahmen zeigen. */
    private static final int SCAN_INTERVAL = 20;
    /**
     * Hoechstens so viel Arbeit pro Tick (MapPixels.update: Spalten plus ein Anteil
     * je Pixel) - gemessen etwa 2 bis 3 ms, egal welcher Massstab. Der Rest folgt
     * im naechsten Tick; das trifft nur grosse Umbauten auf einmal (Explosionen).
     */
    private static final int WORK_PER_TICK = 65536;

    /** Rahmen in geladenen Chunks, je Welt. */
    private final Map<World, Set<EntityItemFrame>> frames = new WeakHashMap<World, Set<EntityItemFrame>>();
    /** Welche Karte ein Rahmen zuletzt zeigte - so faellt auf, wenn sie abgenommen wird. */
    private final Map<EntityItemFrame, Integer> shown = new WeakHashMap<EntityItemFrame, Integer>();
    /** Karten, die gerade ein geladener Rahmen zeigt. */
    private final Set<Integer> inLoadedFrames = new HashSet<Integer>();
    /** Karten, die ein Rahmen nicht mehr zeigt - beim naechsten Nachsehen vielleicht vergessen. */
    private final Set<Integer> lost = new HashSet<Integer>();
    /** Noch zu rechnende Pixel je Karte (Bit px + pz * 128). */
    private final Map<Integer, BitSet> dirty = new LinkedHashMap<Integer, BitSet>();

    private FramedMapRegistry registry;
    /** Die Daten der gemerkten Karten; null = beim naechsten Bedarf neu laden. */
    private Map<Integer, MapData> maps;
    private int ticks;

    // ------------------------------------------------------------------
    // Welten
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        World world = event.getWorld();
        if (world.isRemote || !(world instanceof WorldServer)) {
            return;
        }
        if (world.provider.getDimension() == 0) {
            reset();
            registry = FramedMapRegistry.get(world);
        }
        world.addEventListener(new Listener(world));
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        frames.remove(world);
        if (world.provider.getDimension() == 0) {
            // Der Server faehrt herunter (im Einzelspieler kann gleich die naechste Welt kommen).
            reset();
        }
    }

    private void reset() {
        frames.clear();
        shown.clear();
        inLoadedFrames.clear();
        lost.clear();
        dirty.clear();
        registry = null;
        maps = null;
        ticks = 0;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || registry == null) {
            return;
        }
        if (++ticks % SCAN_INTERVAL == 0) {
            scanFrames();
        }
        if (!Milchmann77ConfigHandler.framedMapsUpdate) {
            dirty.clear();
            return;
        }
        process();
    }

    // ------------------------------------------------------------------
    // Welche Karten haengen im Rahmen?
    // ------------------------------------------------------------------

    private static int mapId(EntityItemFrame frame) {
        ItemStack stack = frame.getDisplayedItem();
        return !stack.isEmpty() && stack.getItem() instanceof ItemMap ? stack.getMetadata() : -1;
    }

    private void frameAdded(World world, EntityItemFrame frame) {
        Set<EntityItemFrame> set = frames.get(world);
        if (set == null) {
            set = Collections.newSetFromMap(new WeakHashMap<EntityItemFrame, Boolean>());
            frames.put(world, set);
        }
        set.add(frame);
        int id = mapId(frame);
        if (id >= 0) {
            shown.put(frame, Integer.valueOf(id));
            inLoadedFrames.add(Integer.valueOf(id));
            register(id);
        }
    }

    private void frameRemoved(World world, EntityItemFrame frame) {
        Set<EntityItemFrame> set = frames.get(world);
        if (set != null) {
            set.remove(frame);
        }
        Integer before = shown.remove(frame);
        // Nur ein zerstoerter Rahmen gibt seine Karte her - ein entladener haengt noch.
        if (before != null && frame.isDead) {
            lost.add(before);
        }
    }

    private void scanFrames() {
        Set<Integer> seen = new HashSet<Integer>();
        for (Set<EntityItemFrame> set : frames.values()) {
            for (Iterator<EntityItemFrame> it = set.iterator(); it.hasNext();) {
                EntityItemFrame frame = it.next();
                if (frame.isDead) {
                    continue;
                }
                int id = mapId(frame);
                Integer before = shown.get(frame);
                if (id >= 0) {
                    seen.add(Integer.valueOf(id));
                    shown.put(frame, Integer.valueOf(id));
                    register(id);
                } else if (before != null) {
                    shown.remove(frame);
                }
                if (before != null && before.intValue() != id) {
                    lost.add(before);
                }
            }
        }
        inLoadedFrames.clear();
        inLoadedFrames.addAll(seen);
        for (Integer id : lost) {
            // Haengt sie noch in einem anderen geladenen Rahmen, bleibt sie gemerkt.
            if (!seen.contains(id) && registry.remove(id.intValue())) {
                maps = null;
                dirty.remove(id);
            }
        }
        lost.clear();
    }

    private void register(int id) {
        if (registry != null && registry.add(id)) {
            maps = null;
        }
    }

    private Map<Integer, MapData> maps() {
        if (maps == null) {
            maps = new LinkedHashMap<Integer, MapData>();
            World overworld = DimensionManager.getWorld(0);
            if (overworld != null && registry != null) {
                List<Integer> gone = new ArrayList<Integer>();
                for (Integer id : registry.ids()) {
                    MapData data = (MapData) overworld.loadData(MapData.class, "map_" + id);
                    if (data != null) {
                        maps.put(id, data);
                    } else {
                        gone.add(id);
                    }
                }
                for (Integer id : gone) {
                    registry.remove(id.intValue());
                }
            }
        }
        return maps;
    }

    // ------------------------------------------------------------------
    // Ein Block hat sich geaendert
    // ------------------------------------------------------------------

    private void blockChanged(World world, BlockPos pos) {
        if (registry == null || !Milchmann77ConfigHandler.framedMapsUpdate || world.provider.isNether()) {
            return;
        }
        MinecraftServer server = world.getMinecraftServer();
        if (server != null && !server.isCallingFromMinecraftThread()) {
            return;
        }
        Map<Integer, MapData> all = maps();
        if (all.isEmpty()) {
            return;
        }
        int dimension = world.provider.getDimension();
        int relevant = -1;
        for (Map.Entry<Integer, MapData> entry : all.entrySet()) {
            MapData data = entry.getValue();
            if (data.dimension != dimension) {
                continue;
            }
            if (!Milchmann77ConfigHandler.framedMapsWhileUnloaded && !inLoadedFrames.contains(entry.getKey())) {
                continue;
            }
            int size = 1 << data.scale;
            int px = Math.floorDiv(pos.getX(), size) - data.xCenter / size + 64;
            int pz = Math.floorDiv(pos.getZ(), size) - data.zCenter / size + 64;
            // Reihe -1 (noerdlich der Karte) zaehlt fuer die Helligkeit der obersten Reihe.
            if (px < 0 || px > 127 || pz < -1 || pz > 127) {
                continue;
            }
            if (relevant < 0) {
                relevant = atSurface(world, pos) ? 1 : 0;
            }
            if (relevant == 0) {
                return;
            }
            BitSet bits = dirty.get(entry.getKey());
            if (bits == null) {
                bits = new BitSet(128 * 128);
                dirty.put(entry.getKey(), bits);
            }
            if (pz >= 0) {
                bits.set(px + pz * 128);
            }
            if (pz + 1 <= 127) {
                bits.set(px + (pz + 1) * 128);
            }
        }
    }

    /**
     * Kann die Aenderung auf der Karte zu sehen sein? Die Karte zeigt nur die
     * obersten Bloecke - was tief unter der Oberflaeche passiert (Hoehlen, Minen),
     * aendert nichts. Unter Wasser zaehlt auch der Grund: von der Wassertiefe
     * haengt die Helligkeit ab.
     */
    private static boolean atSurface(World world, BlockPos pos) {
        Chunk chunk = MapPixels.loadedChunk(world, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return false;
        }
        int x = pos.getX() & 15;
        int z = pos.getZ() & 15;
        int height = chunk.getHeightValue(x, z);
        if (pos.getY() >= height - 2) {
            return true;
        }
        IBlockState top = chunk.getBlockState(x, height - 1, z);
        return top.getMaterial().isLiquid() && pos.getY() >= height - 14;
    }

    // ------------------------------------------------------------------
    // Pixel neu rechnen
    // ------------------------------------------------------------------

    private void process() {
        if (dirty.isEmpty()) {
            return;
        }
        boolean reveal = Milchmann77ConfigHandler.framedMapsRevealNew;
        Map<Integer, MapData> all = maps();
        int budget = WORK_PER_TICK;
        for (Iterator<Map.Entry<Integer, BitSet>> it = dirty.entrySet().iterator(); it.hasNext() && budget > 0;) {
            Map.Entry<Integer, BitSet> entry = it.next();
            MapData data = all.get(entry.getKey());
            WorldServer world = data == null ? null : DimensionManager.getWorld(data.dimension);
            if (world == null || world.provider.isNether()) {
                it.remove();
                continue;
            }
            BitSet bits = entry.getValue();
            Map<Integer, MapPixels.Column> cache = new HashMap<Integer, MapPixels.Column>();
            for (int i = bits.nextSetBit(0); i >= 0 && budget > 0; i = bits.nextSetBit(i + 1)) {
                budget -= MapPixels.update(world, data, i % 128, i / 128, reveal, cache) + 1;
                bits.clear(i);
            }
            if (bits.isEmpty()) {
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------
    // Horcht in jeder Welt des Servers auf Bloecke und Rahmen
    // ------------------------------------------------------------------

    private final class Listener implements IWorldEventListener {

        private final World world;

        Listener(World world) {
            this.world = world;
        }

        @Override
        public void notifyBlockUpdate(World worldIn, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
            // Gleicher Zustand: nur ein TileEntity meldet sich (Maschinen, staendig) - auf der Karte aendert das nichts.
            if (oldState != newState) {
                blockChanged(world, pos);
            }
        }

        @Override
        public void onEntityAdded(Entity entity) {
            if (entity instanceof EntityItemFrame) {
                frameAdded(world, (EntityItemFrame) entity);
            }
        }

        @Override
        public void onEntityRemoved(Entity entity) {
            if (entity instanceof EntityItemFrame) {
                frameRemoved(world, (EntityItemFrame) entity);
            }
        }

        @Override
        public void notifyLightSet(BlockPos pos) {
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        }

        @Override
        public void playSoundToAllNearExcept(EntityPlayer player, SoundEvent sound, SoundCategory category,
                double x, double y, double z, float volume, float pitch) {
        }

        @Override
        public void playRecord(SoundEvent sound, BlockPos pos) {
        }

        @Override
        public void spawnParticle(int particleID, boolean ignoreRange, double x, double y, double z,
                double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, boolean minimiseParticleLevel, double x, double y,
                double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        }

        @Override
        public void broadcastSound(int soundID, BlockPos pos, int data) {
        }

        @Override
        public void playEvent(EntityPlayer player, int type, BlockPos blockPosIn, int data) {
        }

        @Override
        public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        }
    }
}
