package net.milchmann77.milifi.client;

import net.milchmann77.milifi.compat.CyclicReach;
import net.minecraft.client.Minecraft;

/**
 * EntityRenderer.getMouseOver, statt 3.0 (Kreativ: 6.0): bis wohin das
 * Fadenkreuz Wesen anvisiert - plus, was die Reichweite-Verzauberung dazugibt
 * (compat/CyclicReach). Der ReachTransformer setzt den Aufruf ein.
 */
public final class ReachClient {

    private ReachClient() {
    }

    public static double entityReach(double vanilla) {
        Minecraft mc = Minecraft.getMinecraft();
        return vanilla + CyclicReach.extra(mc == null ? null : mc.player);
    }
}
