package net.milchmann77.milifi.util;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementOreDict;
import net.milchmann77.milifi.element.ElementRadiation;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;

/**
 * Welche Gegenstaende strahlen und wie stark - fuer den Geigerzaehler und die
 * Strahlung in der Naehe (RadiationSources):
 *
 * - alles, was bei milifi strahlt (ElementRadiation): die radioaktiven
 *   Elemente als Barren, Staub und Block, auch aus anderen Mods ueber das
 *   OreDict, die Brennstaebe samt Kernbrennstoff, Zellen und Eimer mit Radon;
 * - dazu, was IC2 selbst strahlen laesst: Uran, Plutonium, MOX, die Haeufchen
 *   und Pellets, aufgebrauchte Staebe und die Brennstaebe (compat/ic2/Ic2Radioactive).
 *
 * Erze nicht: Sie strahlen bei milifi nicht, und wo sie im Boden stecken,
 * zeigt die Nadel. Gleich, ob die Strahlung in der Config Schaden macht -
 * radioaktiv bleibt radioaktiv.
 */
public final class RadioactiveItems {

    /** Ist IC2 da? Erst beim ersten Gebrauch gefragt. */
    private static volatile Boolean ic2;

    private RadioactiveItems() {
    }

    public static boolean is(ItemStack stack) {
        return dose(stack).any();
    }

    /** Was der Stapel abgibt - wie im Inventar, egal wie viele es sind. */
    public static Dose dose(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Dose.NONE;
        }
        Dose dose = ElementRadiation.doseOf(stack);
        if (ic2()) {
            try {
                dose = dose.max(net.milchmann77.milifi.compat.ic2.Ic2Radioactive.dose(stack));
            } catch (LinkageError e) {
                // ein IC2 ohne diese Klassen: dann eben nur, was milifi kennt
                ic2 = Boolean.FALSE;
            }
        }
        return dose;
    }

    /** Eine radioaktive Fluessigkeit, etwa Radon im Tank? */
    public static boolean is(FluidStack fluid) {
        return dose(fluid).any();
    }

    /** Wie ein Eimer davon. */
    public static Dose dose(FluidStack fluid) {
        if (fluid == null || fluid.amount <= 0 || fluid.getFluid() == null) {
            return Dose.NONE;
        }
        Element e = ElementOreDict.fluid(fluid.getFluid().getName());
        return ElementRadiation.dose(e, false);
    }

    /** Auch fuer RadioactiveElements. */
    static boolean ic2() {
        Boolean known = ic2;
        if (known == null) {
            boolean loaded;
            try {
                loaded = Loader.isModLoaded("ic2");
            } catch (RuntimeException | LinkageError e) {
                loaded = false;
            }
            known = loaded;
            ic2 = known;
        }
        return known;
    }
}
