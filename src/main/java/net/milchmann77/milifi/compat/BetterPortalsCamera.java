package net.milchmann77.milifi.compat;

import net.minecraft.entity.Entity;

/**
 * BetterPortals haelt fuer jede Welt, die man durch ein Portal sieht, eine eigene "Ansicht" mit
 * eigener Kamera (Minecraft.renderViewEntity). Die Kamera bekommt eine Ansicht aber erst, wenn
 * BetterPortals sie zum ersten Mal zeichnet. Kommt vorher ein Geraeusch aus jener Welt an
 * (SPacketSoundEffect), misst WorldClient.playSound den Abstand zur Kamera - und die ist null:
 * Absturz "Error executing task" mit NullPointerException in WorldClient.playSound (Bericht vom
 * 7.12.2026). core/BetterPortalsTransformer laesst ClientState.restoreState deshalb hierueber
 * gehen: solange eine Ansicht keine Kamera hat, nimmt sie ihren eigenen Spieler.
 */
public final class BetterPortalsCamera {

    private BetterPortalsCamera() {
    }

    /** Die Kamera einer Ansicht - oder ihr Spieler, solange sie noch keine hat. */
    public static Entity camera(Entity camera, Entity player) {
        return camera != null ? camera : player;
    }
}
