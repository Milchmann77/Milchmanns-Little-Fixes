package net.milchmann77.milifi.util;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.client.CPacketPlayer;

/**
 * Aus NetHandlerPlayServer.processPlayer statt this.player.move(PLAYER, x, y, z) - eingebaut von
 * core/TeleportMoveTransformer.
 * <p>
 * Ein Schritt ueber 64 Bloecke in einem einzigen Paket ist kein Gehen, sondern ein Sprung, den der Server so nicht
 * kannte. Minecraft prueft fuer ihn die Kollisionen auf dem ganzen Weg - ueber Millionen Bloecke (Terra++, Cubic
 * Chunks, MalisisCore) stand der Server dafuer Stunden still, mit TPS 0. Hier steht der Spieler ohne diese Pruefung
 * gleich dort, wo der Client ist. Dorthin setzt ihn processPlayer danach ohnehin, und es prueft dort weiter, ob er in
 * Bloecken steckt (dann zurueck an die alte Stelle, wie bisher).
 * <p>
 * Anderen Spielern laesst Minecraft hoechstens etwa 39 Bloecke je Paket durch (Elytren, fuenf Pakete in einem Tick);
 * weiter kommen nur der Besitzer des Einzelspielers und Spieler gleich nach einem Dimensionswechsel.
 */
public final class TeleportMoveGuard {

    /** Ab dieser Laenge (in Bloecken) gilt ein Schritt als Sprung. */
    public static final double MAX_STEP = 64.0D;

    /** So viele Spruenge kommen ins Log, danach keine mehr. */
    static final int REPORTS = 10;

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static int reported;

    private TeleportMoveGuard() {
    }

    /**
     * Wie player.move(type, x, y, z), nur ein Schritt ueber {@link #MAX_STEP} Bloecke setzt den Spieler ohne
     * Kollisionspruefung an die Stelle aus dem Paket (bei einem Paket nur mit Blickrichtung: er bleibt, wo er ist).
     */
    public static void move(EntityPlayerMP player, MoverType type, double x, double y, double z,
                            CPacketPlayer packet) {
        double step = x * x + y * y + z * z;
        if (!(step > MAX_STEP * MAX_STEP)) {
            player.move(type, x, y, z);
            return;
        }
        player.setPosition(packet.getX(player.posX), packet.getY(player.posY), packet.getZ(player.posZ));
        if (reported < REPORTS) {
            reported++;
            LOG.info("Bewegung: {} kam in einem Schritt {} Bloecke weit - wie ein Sprung uebernommen, ohne "
                    + "Kollisionspruefung auf dem ganzen Weg{}", player.getName(), (long) Math.sqrt(step),
                    reported == REPORTS ? " (weitere Spruenge kommen nicht mehr ins Log)." : ".");
        }
    }
}
