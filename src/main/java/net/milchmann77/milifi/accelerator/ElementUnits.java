package net.milchmann77.milifi.accelerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.element.ElementFluids;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.ElementOreDict;
import net.milchmann77.milifi.element.Elements;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Was beim Schwerionenbeschleuniger als "ein Element" zaehlt:
 *
 * - feste Elemente: ein Barren oder ein Staub - von milifi oder jeder anderen
 *   Mod, nach dem OreDict (ingotX, dustX), bei Nichtmetallen auch das Stueck
 *   oder der Kristall (itemSilicon, gemX) und der blosse Name (quicksilver von
 *   Thaumcraft). Erze, Bloecke und Nuggets nicht. Das gilt auch fuer Elemente,
 *   die eigentlich fluessig sind: Quecksilber als ingotMercury oder quicksilver.
 *   Was unter so einem Namen steht, aber kein Element ist - die Leine, die
 *   manche Mods unter "lead" eintragen (ElementOreDict) -, zaehlt nicht, auch
 *   nicht in JEI und nicht als Ergebnis.
 * - Gase und Fluessigkeiten: 1000 mB der Fluessigkeit des Elements (Neon,
 *   Stickstoff, liquidoxygen, IC2s ic2hydrogen ...), aus Eimer, Zelle oder Rohr - oder 1000 mB
 *   eines Gases von Mekanism (hydrogen, oxygen, chlorine, sodium, lithium,
 *   liquidosmium ...), aus Gastank oder Druckrohr (MekanismGas). Deuterium und
 *   Tritium zaehlen als Wasserstoff - es sind seine Isotope, wie Helium-3 beim
 *   Helium.
 *
 * Heraus kommt ein festes Element als Staub (gibt es keinen, als Barren), ein
 * Gas oder eine Fluessigkeit als Fluessigkeit - gibt es die im Modpack nicht,
 * als Gegenstand (Quecksilber als quicksilver oder ingotMercury, asFluid).
 */
public final class ElementUnits {

    /** So viel ist ein Element als Gas oder Fluessigkeit. */
    public static final int FLUID_UNIT = 1000;

    private ElementUnits() {
    }

    /** Was als ein festes Element zaehlt: Barren, Staub, Stueck, Kristall und der blosse Name (quicksilver). */
    static final String[] SOLID_PREFIXES = {"ingot", "dust", "item", "gem", ""};

    /** In dieser Reihenfolge wird ein Element als Gegenstand ausgegeben. */
    static final String[] OUTPUT_PREFIXES = {"dust", "ingot", "item", "gem", ""};

    /** Das Element eines Barrens oder Staubs (oder itemSilicon, gemX) - sonst null. */
    @Nullable
    public static Element of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof IElementItem) {
            IElementItem item = (IElementItem) stack.getItem();
            ElementForm form = item.form(stack);
            if (form == ElementForm.INGOT || form == ElementForm.DUST) {
                // Nur die echten Barren und Staeube - Brennstaebe und Co. sind auch IElementItem.
                if (stack.getItem() == ElementContent.ingot || stack.getItem() == ElementContent.dust) {
                    return item.element(stack);
                }
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
            if (match != null && java.util.Arrays.asList(SOLID_PREFIXES).contains(match.prefix)) {
                return match.element;
            }
        }
        return null;
    }

    /** Das Element einer Fluessigkeit - sonst null. */
    @Nullable
    public static Element of(@Nullable FluidStack fluid) {
        if (fluid == null || fluid.getFluid() == null) {
            return null;
        }
        return named(fluid.getFluid().getName());
    }

    /**
     * Das Element hinter dem Namen einer Fluessigkeit oder eines Gases
     * (ElementOreDict.fluid: hydrogen, liquidoxygen, helium3 ...), dazu
     * Deuterium und Tritium als Wasserstoff - sonst null.
     */
    @Nullable
    public static Element named(@Nullable String name) {
        if (name == null) {
            return null;
        }
        Element e = ElementOreDict.fluid(name);
        if (e != null) {
            return e;
        }
        String n = name.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        int colon = n.indexOf(':');
        if (colon >= 0) {
            n = n.substring(colon + 1);
        }
        if (n.startsWith("ic2") && n.length() > 3) {
            // IC2s Fluessigkeiten: ic2hydrogen, ic2oxygen - nur hier, nicht beim Suchen,
            // was es im Modpack schon gibt (ElementPresence).
            Element ic2 = ElementOreDict.fluid(n.substring(3));
            if (ic2 != null) {
                return ic2;
            }
            n = n.substring(3);
        }
        if (n.startsWith("liquid")) {
            n = n.substring("liquid".length());
        }
        return "deuterium".equals(n) || "tritium".equals(n) ? Element.HYDROGEN : null;
    }

    /** Gas oder Fluessigkeit bei Raumtemperatur - kommt in einen Tank. */
    public static boolean fluid(Element e) {
        return e.phase != Element.Phase.SOLID;
    }

    /**
     * Als Fluessigkeit ausgeben (und in JEI zeigen)? Nur, wenn es das Element
     * als Fluessigkeit im Modpack gibt - sonst als Gegenstand, wie Quecksilber,
     * das es oft nur als quicksilver oder ingotMercury gibt.
     */
    public static boolean asFluid(Element e) {
        return fluid(e) && fluidOf(e) != null;
    }

    /** Die Fluessigkeit eines Gases oder einer Fluessigkeit - die von milifi oder eine gleichnamige. */
    @Nullable
    public static Fluid fluidOf(Element e) {
        Fluid fluid = ElementFluids.fluid(e);
        if (fluid != null) {
            return fluid;
        }
        for (String name : new String[] {e.key(), "liquid" + e.key(), e.key() + "_gas", "liquid_" + e.key()}) {
            fluid = FluidRegistry.getFluid(name);
            if (fluid != null) {
                return fluid;
            }
        }
        return null;
    }

    /**
     * So viele Elemente als Gegenstand: Staub, sonst Barren, Stueck, Kristall
     * oder der blosse Name (quicksilver) - je unter allen Schreibweisen des
     * Elements. Leer, wenn es keinen gibt.
     */
    public static ItemStack item(Element e, int count) {
        if (Elements.isActive(e) && e.hasDust()) {
            return ElementContent.stack(e, ElementForm.DUST, count);
        }
        ItemStack found = ItemStack.EMPTY;
        for (String prefix : OUTPUT_PREFIXES) {
            for (String name : e.oreNames()) {
                found = first(e, oreName(prefix, name));
                if (!found.isEmpty()) {
                    break;
                }
            }
            if (!found.isEmpty()) {
                break;
            }
        }
        if (found.isEmpty() && Elements.isActive(e) && e.hasIngot()) {
            found = ElementContent.stack(e, ElementForm.INGOT, 1);
        }
        if (!found.isEmpty()) {
            found.setCount(count);
        }
        return found;
    }

    /** Gibt es das Element im Modpack - als Fluessigkeit oder Gegenstand? */
    public static boolean available(Element e) {
        return asFluid(e) || !item(e, 1).isEmpty();
    }

    /** ingot + Mercury, beim blossen Namen kleingeschrieben: quicksilver. */
    static String oreName(String prefix, String name) {
        return prefix.isEmpty() ? name.toLowerCase(Locale.ROOT) : prefix + name;
    }

    /**
     * Alle Barren und Staeube (Stuecke, Kristalle) eines Elements - fuer JEI.
     * Nur, was die Maschine auch als dieses Element annimmt (unit).
     */
    public static List<ItemStack> items(Element e) {
        List<ItemStack> all = new ArrayList<ItemStack>();
        List<String> names = new ArrayList<String>();
        for (String prefix : SOLID_PREFIXES) {
            for (String n : e.oreNames()) {
                names.add(oreName(prefix, n));
            }
        }
        for (String name : names) {
            for (ItemStack stack : OreDictionary.getOres(name, false)) {
                ItemStack copy = unit(stack, e);
                if (!copy.isEmpty()) {
                    all.add(copy);
                }
            }
        }
        if (all.isEmpty()) {
            ItemStack own = item(e, 1);
            if (!own.isEmpty()) {
                all.add(own);
            }
        }
        return all;
    }

    private static ItemStack first(Element e, String oreName) {
        for (ItemStack stack : OreDictionary.getOres(oreName, false)) {
            ItemStack copy = unit(stack, e);
            if (!copy.isEmpty()) {
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Ein Stueck davon (Joker-Metadaten auf 0) - aber nur, wenn die Maschine es
     * auch als dieses Element annimmt (of), sonst leer. So zeigt JEI keine
     * Leine als Blei, nur weil sie unter "lead" steht, und so kommt sie auch
     * nie als Blei heraus.
     */
    private static ItemStack unit(ItemStack stack, Element e) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack copy = stack.copy();
        if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
            copy.setItemDamage(0);
        }
        copy.setCount(1);
        return of(copy) == e ? copy : ItemStack.EMPTY;
    }
}
