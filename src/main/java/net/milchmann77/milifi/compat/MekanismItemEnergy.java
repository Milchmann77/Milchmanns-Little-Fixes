package net.milchmann77.milifi.compat;

import javax.annotation.Nullable;

import mekanism.api.energy.IEnergizedItem;
import mekanism.common.config.MekanismConfig;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.item.ItemStack;

/**
 * Energie in Items von Mekanism (Energiewuerfel, Energietafeln ...) direkt ueber Mekanisms eigene Schnittstelle
 * (IEnergizedItem): Joule als Kommazahl, in RF umgerechnet mit Mekanisms Faktor (general.TO_FORGE). Ueber Forge Energy
 * kaeme hoechstens 2^31-1 an - Mekanism kappt dort (ForgeEnergyItemWrapper.getEnergyStored ->
 * MekanismUtils.clampToInt), ein Energiewuerfel mit 2^64 RF zeigte in der E-Lok so viel wie ein Akku mit 2^31-1. Der
 * kreative Wuerfel meldet Double.MAX_VALUE.
 * <p>
 * Nur aufrufen, wenn Mekanism geladen ist - ohne Mekanism wird diese Klasse nie geladen. Geht etwas schief (andere
 * Mekanism-Version), schaltet sie sich ab, und es gilt wieder Forge Energy.
 */
public final class MekanismItemEnergy {

    /** Nach einem Fehler aus Mekanism: nur noch Forge Energy. */
    private static volatile boolean off;

    private MekanismItemEnergy() {
    }

    /** {gespeichert, Fassungsvermoegen} in RF - null, wenn es kein Item von Mekanism ist (dann gilt Forge Energy). */
    @Nullable
    public static double[] energy(ItemStack stack) {
        if (off || stack == null || stack.isEmpty() || !(stack.getItem() instanceof IEnergizedItem)) {
            return null;
        }
        try {
            IEnergizedItem item = (IEnergizedItem) stack.getItem();
            double perJoule = MekanismConfig.current().general.TO_FORGE.val();
            if (!(perJoule > 0.0D) || Double.isInfinite(perJoule)) {
                return null;
            }
            double stored = item.getEnergy(stack) * perJoule;
            double capacity = item.getMaxEnergy(stack) * perJoule;
            if (Double.isNaN(stored) || Double.isNaN(capacity)) {
                return null;
            }
            return new double[] {Math.max(0.0D, stored), Math.max(0.0D, capacity)};
        } catch (RuntimeException | LinkageError e) {
            off = true;
            TickGuard.fail("Akkus (Mekanism)", e);
            return null;
        }
    }
}
