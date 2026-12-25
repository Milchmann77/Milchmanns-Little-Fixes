package net.milchmann77.milifi.compat;

import java.util.Iterator;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * Pumpe von QuarryPlus (TilePump, "Pumpe Plus"): Ihr Speicher ist eine Liste von
 * FluidStacks, je Fluessigkeit einer. Was sie an Rohre und Tanks daneben abgibt, nimmt sie
 * immer vom ersten Eintrag (ohne Zuordnung je Seite). Ein Eintrag mit 0 mB vorne hielt
 * deshalb alles auf: Er gab nichts her, blieb aber stehen, und Erdgas, Wasser usw. stauten
 * sich dahinter. Entstanden ist er aus dem Fehler mit Fluidlogged API (compat/FluidloggedDrain),
 * gespeichert wurde er mit der Welt.
 *
 * core/QuarryPlusPumpTransformer ruft
 *   cleanUp(liquids)   am Ende von readFromNBT: Eintraege ohne Inhalt (0 mB oder weniger,
 *                      Fluessigkeit nicht mehr im Spiel) fallen weg;
 *   pumped(stack)      gleich nach handler.drain(...) in drainBlock: Die Pumpe bekommt eine
 *                      eigene Kopie, ohne Inhalt nichts.
 * In Cubic-Chunks-Welten pumpt TSITL mit einem eigenen Nachbau (CubicLiquidRemover), der
 * genauso kopiert.
 */
public final class QuarryPlusPump {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private QuarryPlusPump() {
    }

    /** Eintraege ohne Inhalt aus dem Speicher einer Pumpe nehmen. */
    public static void cleanUp(List<FluidStack> liquids) {
        if (liquids == null) {
            return;
        }
        for (Iterator<FluidStack> it = liquids.iterator(); it.hasNext();) {
            FluidStack stack = it.next();
            if (stack == null || stack.amount <= 0) {
                it.remove();
                LOG.info("QuarryPlus: leeren Eintrag aus dem Speicher einer Pumpe entfernt ({}).", describe(stack));
            }
        }
    }

    /** Ergebnis beim Leeren eines Blocks: eigene Kopie, ohne Inhalt null (dann speichert die Pumpe nichts). */
    public static FluidStack pumped(FluidStack stack) {
        return stack == null || stack.amount <= 0 ? null : stack.copy();
    }

    private static String describe(FluidStack stack) {
        if (stack == null) {
            return "Fluessigkeit nicht mehr im Spiel";
        }
        Fluid fluid = stack.getFluid();
        return (fluid != null ? fluid.getName() : "?") + ", " + stack.amount + " mB";
    }
}
