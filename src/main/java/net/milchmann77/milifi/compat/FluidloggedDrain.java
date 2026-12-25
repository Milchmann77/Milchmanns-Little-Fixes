package net.milchmann77.milifi.compat;

import net.minecraftforge.fluids.FluidStack;

/**
 * Fluidlogged API (3.2.0) ersetzt BlockFluidClassic.drain durch einen eigenen Haken
 * (PluginBlockFluidClassic$Hooks.drain). Fuer einen gewoehnlichen Fluessigkeitsblock gibt
 * der den FluidStack des Blocks selbst heraus (BlockFluidClassic.stack) - keine Kopie, wie
 * Forge sie liefert, sondern dasselbe Objekt fuer jeden Block dieser Fluessigkeit. Wer das
 * Ergebnis behaelt und spaeter dessen Menge aendert, aendert damit, was jeder Block der
 * Fluessigkeit beim Leeren hergibt.
 *
 * Genau das tat die Pumpe von QuarryPlus: Sie legt das Ergebnis in ihren Speicher und
 * zaehlt die naechsten Bloecke darauf. Mit jedem Oelblock rechnete sie "Eintrag + Block",
 * also das Objekt plus sich selbst: 1000, 2000, 4000 ... mB, nach 30 Bloecken lief die Zahl
 * genau auf 0 ueber. Danach gab jeder Oelblock 0 mB her, die Pumpe ersetzte ihn trotzdem -
 * das Oel war geloescht.
 *
 * core/FluidloggedTransformer laesst jedes Ergebnis des Hakens durch copy() laufen.
 */
public final class FluidloggedDrain {

    private FluidloggedDrain() {
    }

    /** Eigene Kopie des Ergebnisses, null bleibt null. */
    public static FluidStack copy(FluidStack stack) {
        return stack == null ? null : stack.copy();
    }
}
