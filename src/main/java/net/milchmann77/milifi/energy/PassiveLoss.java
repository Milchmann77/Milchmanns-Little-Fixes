package net.milchmann77.milifi.energy;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Kein passiver Energieverlust - die Haken fuer Railcraft und EnderIO (core/PassiveLossTransformer; Galacticraft in
 * compat/gc/GcStandby). Beide Werte gehen nur durch diese Methoden, so zeigen auch Tooltips und Anzeigen 0:
 * <pre>
 *   Railcraft  RailcraftConfig.chargeLossMultiplier() - mit ihm verliert jedes Ladungsnetz je Tick die Verluste
 *              aller seiner Bloecke (Kabel, Gleise, Akkus, Maschinen) aus seinen Akkus. Die Config laesst nur bis 0,2
 *              herunter, hier 0.
 *   EnderIO    AbstractPoweredMachineEntity.getPowerLossPerTick() - die "einfachen" Maschinen (Simple Alloy Smelter,
 *              SAG Mill, Stirling Generator, Wired Charger) verlieren damit jeden Tick etwas aus ihrem Speicher.
 * </pre>
 * Wirkungsgrade bleiben, wie sie sind (ein Railcraft-Akku gibt beim Entladen weniger heraus, als hineinging) - das
 * ist kein Verlust im Leerlauf.
 * Gilt sofort, ohne Neustart. Braucht keine andere Mod.
 */
public final class PassiveLoss {

    private PassiveLoss() {
    }

    /** Statt des Multiplikators fuer die Verluste der Ladungsnetze von Railcraft. */
    public static float railcraftLoss(float multiplier) {
        return Milchmann77ConfigHandler.noPassiveEnergyLoss ? 0.0F : multiplier;
    }

    /** Statt des Verlusts je Tick einer Maschine von EnderIO. */
    public static float enderioLoss(float lossPerTick) {
        return Milchmann77ConfigHandler.noPassiveEnergyLoss ? 0.0F : lossPerTick;
    }
}
