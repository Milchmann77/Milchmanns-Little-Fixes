package net.milchmann77.milifi.compat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.johni0702.minecraft.view.impl.client.ClientState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * BetterPortals: Solange ein Gang durchs Portal vom Server noch nicht bestaetigt ist, tauscht
 * ClientWorldsManagerImpl.updateState fuer JEDES Paket einer anderen Ansicht die Spieler der
 * Ansichten hin und wieder zurueck (ClientState.swapThePlayer). Dabei setzt es sie mit
 * World.spawnEntity neu in ihre Welten - jedes Mal ein EntityJoinWorldEvent, und alle Mods
 * glauben, der Spieler betrete die Welt:
 *
 * - Immersive Petroleum geht dann alle Rezepte des Spiels durch (EventHandler.onEntityJoiningWorld,
 *   auf dem Client ganz umsonst),
 * - iChunUtil haengt jedes Mal eine neue unsichtbare Entity an den Spieler.
 *
 * Mit mehreren unbestaetigten Wechseln (hin und her, waehrend der Server haengt) sind das
 * Dutzende Ereignisse je Paket. Der Client arbeitet dann minutenlang Pakete ab und steht
 * (Thread-Dumps vom 7.12.2026, 04:19 und 04:20: Client-Thread in Immersive Petroleums
 * Rezeptschleife, aufgerufen aus swapThePlayer; 1987 + 662 iChunUtil-Entities um 02:42).
 *
 * core/BetterPortalsTransactionTransformer leitet die swapThePlayer-Aufrufe in updateState
 * hierher. Waehrend so eines Tauschs bricht onJoin das EntityJoinWorldEvent fuer Spieler auf dem
 * Client ganz am Anfang ab. Forge ruft die uebrigen Empfaenger dann nicht mehr auf. Spieler setzt
 * World.spawnEntity trotzdem in die Welt (fuer sie zaehlt das Abbrechen nicht), und Welt-Lauscher
 * wie Universal Mod Core erfahren davon wie bisher ueber onEntityAdded.
 *
 * Der echte Wechsel durchs Portal (makeMainView) bleibt, wie er ist, mit Ereignis.
 */
public final class BetterPortalsSwap {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** > 0, solange updateState Spieler tauscht (nur Haupt-Thread). */
    private static int quiet;
    private static long skipped;
    private static boolean reported;

    private BetterPortalsSwap() {
    }

    /** Statt view.swapThePlayer$bp_master_view(other, posRot) in ClientWorldsManagerImpl.updateState. */
    public static void swap(Object view, Object other, boolean posRot) {
        quiet++;
        try {
            Call.swap(view, other, posRot);
        } finally {
            quiet--;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinWorldEvent event) {
        if (quiet > 0 && event.getWorld() != null && event.getWorld().isRemote && event.getEntity() instanceof EntityPlayer) {
            event.setCanceled(true);
            skipped++;
            if (!reported && skipped >= 100) {
                reported = true;
                LOG.info("BetterPortals: Spielerwechsel beim Verarbeiten von Paketen loesen kein EntityJoinWorldEvent mehr aus "
                        + "(bisher {} uebergangen).", skipped);
            }
        }
    }

    static int quiet() {
        return quiet;
    }

    /** Eigene Klasse: ClientState wird erst geladen, wenn wirklich getauscht wird. */
    private static final class Call {
        static void swap(Object view, Object other, boolean posRot) {
            ((ClientState) view).swapThePlayer$bp_master_view((ClientState) other, posRot);
        }
    }
}
