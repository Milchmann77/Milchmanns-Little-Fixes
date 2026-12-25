package net.milchmann77.milifi.compat.ir;

import net.milchmann77.milifi.util.TickGuard;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Haelt das Fahrdraht-Netz (CatenaryGrid) auf dem Server aktuell: am Ende jedes Welt-Ticks
 * arbeitet es seine Liste ab, und jede Blockaenderung an einem Gleisblock von Immersive
 * Railroading oder am Hauptblock eines bekannten Stuecks wird vorgemerkt.
 */
public final class CatenaryEvents {

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        try {
            CatenaryGrid.tick(event.world);
        } catch (RuntimeException e) {
            TickGuard.fail("Fahrdraht-Netz", e);
        }
    }

    @SubscribeEvent
    public void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getWorld().isRemote) {
            return;
        }
        try {
            CatenaryGrid.blockChanged(event.getWorld(), event.getPos(), event.getState());
        } catch (RuntimeException e) {
            TickGuard.fail("Fahrdraht-Netz", e);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            CatenaryGrid.unload(event.getWorld());
        }
    }
}
