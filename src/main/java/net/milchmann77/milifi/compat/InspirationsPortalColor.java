package net.milchmann77.milifi.compat;

import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Inspirations faerbt Netherportale nach dem Block darunter. Damit sich die Farbe aendert, haengt
 * TweaksClientProxy.onWorldLoad einen Lauscher (PortalColorHandler) an jede Welt der Dimension 0
 * und -1 - im Einzelspieler also auch an die Welten des eingebauten Servers. Dort laeuft er im
 * Server-Thread und liest Minecraft.renderGlobal des Clients. BetterPortals setzt das beim Anlegen
 * einer neuen Ansicht kurz auf null; erzeugt der Server in dem Moment Gelaende, stuerzt er ab
 * ("Exception ticking world", NullPointerException in PortalColorHandler.notifyBlockUpdate,
 * Bericht vom 7.12.2026) und das Spiel friert ein.
 *
 * core/InspirationsTransformer laesst onWorldLoad deshalb nur noch Client-Welten bedienen. Auf
 * den Server-Welten brauchte es den Lauscher nie: Jede Blockaenderung kommt auch in der
 * Client-Welt an, und dort faerbt er das Portal wie bisher um.
 */
public final class InspirationsPortalColor {

    private InspirationsPortalColor() {
    }

    /** Darf Inspirations an diese Welt seinen Portalfarben-Lauscher haengen? Nur an Client-Welten. */
    public static boolean clientWorld(WorldEvent event) {
        World world = event.getWorld();
        return world != null && world.isRemote;
    }
}
