package net.milchmann77.milifi.compat.waystones;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Sucht alle SCAN_TICKS Ticks die geladenen TileEntities jeder Welt nach Waystones ab und
 * fuehrt damit WaystoneIndex: neue und umbenannte eintragen, fehlende streichen.
 *
 * Waystones kennt milifi nur ueber Reflection (TileWaystone.isDummy und getWaystoneName, beide
 * oeffentlich) - eine Abhaengigkeit zum Bauen braucht es nicht. Die obere Haelfte eines
 * Waystones hat ein eigenes TileWaystone mit isDummy = true; das zaehlt nicht.
 *
 * Nur angemeldet, wenn Waystones geladen ist (CommonProxy).
 */
public final class WaystoneEvents {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TILE = "net.blay09.mods.waystones.block.TileWaystone";
    /** So oft (Ticks) wird jede Welt abgesucht. */
    static final int SCAN_TICKS = 40;

    private static Class<?> tile;
    private static Method isDummy;
    private static Method getName;
    private static boolean broken;

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        if ((world.getTotalWorldTime() + world.provider.getDimension()) % SCAN_TICKS != 0) {
            return;
        }
        try {
            scan(world);
        } catch (RuntimeException e) {
            TickGuard.fail("Waystone-Kompass", e);
        }
    }

    /** Ein Durchgang ueber alle geladenen TileEntities dieser Welt. */
    static void scan(World world) {
        if (!init()) {
            return;
        }
        Set<BlockPos> present = new HashSet<BlockPos>();
        WaystoneIndex index = null;
        List<TileEntity> loaded = world.loadedTileEntityList;
        for (int i = 0; i < loaded.size(); i++) {
            TileEntity te = loaded.get(i);
            if (te == null || te.isInvalid() || !tile.isInstance(te) || dummy(te)) {
                continue;
            }
            BlockPos pos = te.getPos().toImmutable();
            present.add(pos);
            if (index == null) {
                index = WaystoneIndex.get(world);
            }
            index.put(pos, name(te));
        }
        if (index == null) {
            index = WaystoneIndex.get(world);
        }
        final World w = world;
        index.seen(new java.util.function.Predicate<BlockPos>() {
            @Override
            public boolean test(BlockPos pos) {
                return w.isBlockLoaded(pos);
            }
        }, present);
    }

    /** Die Klasse und die beiden Methoden von Waystones - einmal gesucht. */
    static boolean init() {
        if (tile != null) {
            return true;
        }
        if (broken) {
            return false;
        }
        try {
            Class<?> type = Class.forName(TILE);
            isDummy = type.getMethod("isDummy");
            getName = type.getMethod("getWaystoneName");
            tile = type;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            broken = true;
            LOG.warn("Waystone-Kompass: Waystones ist nicht wie erwartet ({}) - der Kompass kennt nur Orte.", e.toString());
            return false;
        }
    }

    /** Ist das ein Waystone von Waystones? */
    static boolean isWaystone(TileEntity te) {
        return init() && te != null && tile.isInstance(te) && !dummy(te);
    }

    private static boolean dummy(TileEntity te) {
        try {
            return Boolean.TRUE.equals(isDummy.invoke(te));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    static String name(TileEntity te) {
        try {
            Object name = getName.invoke(te);
            return name == null ? "" : name.toString();
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }
}
