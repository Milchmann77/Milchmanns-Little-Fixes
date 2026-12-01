package net.milchmann77.milifi.compat.ic2;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Die Verluste im Energienetz von IndustrialCraft 2 - aufgerufen aus dessen
 * Klassen, die core/Ic2Transformer umschreibt. Jeder Wert, den IC2 dort als
 * Verlust ausgibt, geht hier durch und wird mit "IC2 cables without loss?"
 * zu 0:
 *
 *   CableType.loss                 Verlust je Block der Kabel (auch im Tooltip)
 *   TileEntityClassicCable         dasselbe fuer die klassischen Kabel
 *     .getConductionLoss(type, n)
 *   Node.getInnerLoss              was das Netz je Knoten abzieht: Kabel aller
 *   (ic2.core.energy und .grid)    Mods (IEnergyConductor), Quellen und Verbraucher
 */
public final class CableLoss {

    private CableLoss() {
    }

    public static double loss(double loss) {
        return Milchmann77ConfigHandler.ic2CablesLossless ? 0.0D : loss;
    }
}
