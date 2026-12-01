package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementCompound;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.ElementOreDict;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Welche radioaktiven Elemente in etwas stecken - fuer das Symbol, das der
 * Geigerzaehler von allem Strahlenden zum Spieler schweben laesst ("U", "Th" ...):
 *
 * - milifis eigene Sachen (IElementItem: Barren, Staub, Bloecke, Brennstaebe,
 *   Kernbrennstoff, aufgebrauchte Staebe ...),
 * - alles im OreDict, was ein radioaktives Element ist, auch von anderen Mods,
 * - Desh mit seinem Einsteinium (element/ElementCompound),
 * - die Fluessigkeit in Zellen, Eimern und Tanks (Radon ...),
 * - die Kernstoffe und Brennstaebe von IC2: Uran, Plutonium, bei MOX beides
 *   (compat/ic2/Ic2Radioactive).
 *
 * Erze nicht - wie bei der Strahlung (RadioactiveItems). Nur Elemente, die
 * selbst strahlen: Das Ruthenium aus einem aufgebrauchten Technetiumstab
 * zaehlt nicht.
 */
public final class RadioactiveElements {

    /** Hoechstens so viele Elemente je Quelle, die staerksten - mehr schickt der Server nicht. */
    public static final int MAX_PER_SOURCE = 4;

    public static final Element[] NONE = new Element[0];

    /**
     * Je Gegenstand (Item und Metadaten) seine Elemente, ohne die Fluessigkeit
     * darin. Server und Client fragen gleichzeitig (Einzelspieler: zwei Threads).
     */
    private static final Map<Long, Element[]> CACHE = new ConcurrentHashMap<Long, Element[]>();

    private RadioactiveElements() {
    }

    /** Die radioaktiven Elemente dieses Stapels, nach Ordnungszahl - leer, wenn keins. */
    public static Element[] of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return NONE;
        }
        long key = ((long) Item.getIdFromItem(stack.getItem()) << 16) | (stack.getMetadata() & 0xFFFF);
        Element[] fixed = CACHE.get(key);
        if (fixed == null) {
            fixed = lookup(stack);
            CACHE.put(key, fixed);
        }
        // Was in einem Tank oder Eimer ist, aendert sich - darum jedes Mal neu.
        Element fluid = fluidIn(stack);
        if (fluid == null || Arrays.asList(fixed).contains(fluid)) {
            return fixed;
        }
        Element[] all = Arrays.copyOf(fixed, fixed.length + 1);
        all[fixed.length] = fluid;
        Arrays.sort(all);
        return all;
    }

    /** Das radioaktive Element einer Fluessigkeit - null, wenn sie keins ist. */
    @Nullable
    public static Element of(@Nullable FluidStack fluid) {
        if (fluid == null || fluid.amount <= 0 || fluid.getFluid() == null) {
            return null;
        }
        return radioactive(ElementOreDict.fluid(fluid.getFluid().getName()));
    }

    /** Nimmt die Elemente des Stapels mit dieser Dosis auf - je Element zaehlt die staerkste. */
    public static void add(@Nullable ItemStack stack, Dose dose, Map<Element, Dose> into) {
        if (dose == null || !dose.any()) {
            return;
        }
        for (Element e : of(stack)) {
            add(e, dose, into);
        }
    }

    public static void add(@Nullable Element e, Dose dose, Map<Element, Dose> into) {
        if (e == null || dose == null || !dose.any()) {
            return;
        }
        Dose before = into.get(e);
        into.put(e, before == null ? dose : before.max(dose));
    }

    /**
     * Die staerksten Elemente, hoechstens MAX_PER_SOURCE, als Ordnungszahlen -
     * so gehen sie an den Client (GeigerNetwork). Bei gleicher Dosis das
     * leichtere zuerst.
     */
    public static byte[] strongest(Map<Element, Dose> found) {
        List<Map.Entry<Element, Dose>> entries = new ArrayList<Map.Entry<Element, Dose>>(found.entrySet());
        entries.sort((a, b) -> {
            int stronger = compare(b.getValue(), a.getValue());
            return stronger != 0 ? stronger : Integer.compare(a.getKey().z, b.getKey().z);
        });
        int count = Math.min(entries.size(), MAX_PER_SOURCE);
        byte[] z = new byte[count];
        for (int i = 0; i < count; i++) {
            z[i] = (byte) entries.get(i).getKey().z;
        }
        return z;
    }

    /** Wie Dose.max: groesser, wenn a mehr Schaden macht, bei gleichem, wenn es laenger wirkt. */
    static int compare(Dose a, Dose b) {
        int damage = Float.compare(a.damage(), b.damage());
        return damage != 0 ? damage : Integer.compare(a.seconds, b.seconds);
    }

    /** Aus den Ordnungszahlen im Paket wieder Elemente - Unsinn faellt weg. */
    public static Element[] fromZ(@Nullable byte[] z) {
        if (z == null || z.length == 0) {
            return NONE;
        }
        List<Element> found = new ArrayList<Element>(z.length);
        for (byte b : z) {
            Element e = radioactive(Element.byZ(b & 0xFF));
            if (e != null && !found.contains(e)) {
                found.add(e);
            }
        }
        return found.toArray(new Element[0]);
    }

    /** Vergisst, was ueber die Gegenstaende bekannt ist - nach dem Laden der Elemente. */
    public static void clear() {
        CACHE.clear();
    }

    private static Element[] lookup(ItemStack stack) {
        Set<Element> found = EnumSet.noneOf(Element.class);
        if (stack.getItem() instanceof IElementItem) {
            IElementItem item = (IElementItem) stack.getItem();
            if (item.form(stack) != ElementForm.ORE) {
                addIfRadioactive(item.element(stack), found);
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
            if (match != null && !match.isOre()) {
                addIfRadioactive(match.element, found);
            }
        }
        for (ElementCompound.Match match : ElementCompound.of(stack)) {
            if (!match.isOre()) {
                addIfRadioactive(match.compound.radiates, found);
            }
        }
        if (RadioactiveItems.ic2()) {
            try {
                net.milchmann77.milifi.compat.ic2.Ic2Radioactive.elements(stack, found);
            } catch (LinkageError e) {
                // ein IC2 ohne diese Klassen: dann eben nur, was milifi kennt
            }
        }
        return found.isEmpty() ? NONE : found.toArray(new Element[0]);
    }

    @Nullable
    private static Element fluidIn(ItemStack stack) {
        // Erst fragen, ob es ueberhaupt ein Behaelter ist - getFluidContained kopiert den Stapel.
        if (!stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return null;
        }
        return of(FluidUtil.getFluidContained(stack));
    }

    private static void addIfRadioactive(@Nullable Element e, Set<Element> into) {
        Element r = radioactive(e);
        if (r != null) {
            into.add(r);
        }
    }

    @Nullable
    private static Element radioactive(@Nullable Element e) {
        return e != null && e.radioactive() ? e : null;
    }
}
