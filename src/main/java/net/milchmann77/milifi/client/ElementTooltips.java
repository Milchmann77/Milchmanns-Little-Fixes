package net.milchmann77.milifi.client;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementOreDict;
import net.milchmann77.milifi.element.ElementRadiation;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Das chemische Symbol unter dem Namen - bei allem, was im OreDict als Element
 * steht, auch bei Gegenstaenden und Bloecken anderer Mods, und bei Tanks und
 * Eimern mit einem Element: "Cu" unter Kupferbarren, "U" unter Uranerz, "U" und
 * das Strahlenzeichen unter Uranbarren - das Zeichen nur bei dem, was wirklich
 * strahlt (siehe ElementRadiation; Erze strahlen nicht).
 */
public final class ElementTooltips {

    /** Strahlenzeichen U+2622 */
    public static final String RADIOACTIVE = "\u2622";

    /** Je Gegenstand (Item und Metadaten) seine Elemente aus milifi und dem OreDict. */
    private static final Map<Long, Set<Element>> CACHE = new HashMap<Long, Set<Element>>();

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onTooltip(ItemTooltipEvent event) {
        if (!Milchmann77ConfigHandler.elementSymbolTooltips || event.getItemStack().isEmpty()) {
            return;
        }
        String line = line(event.getItemStack());
        if (!line.isEmpty()) {
            List<String> tooltip = event.getToolTip();
            tooltip.add(Math.min(1, tooltip.size()), line);
        }
    }

    /** Die Zeile fuer einen Gegenstand, "" wenn er kein Element ist. */
    public static String line(ItemStack stack) {
        long key = ((long) Item.getIdFromItem(stack.getItem()) << 16) | (stack.getMetadata() & 0xFFFF);
        Set<Element> elements = CACHE.get(key);
        if (elements == null) {
            elements = Collections.unmodifiableSet(elements(stack));
            CACHE.put(key, elements);
        }
        // Was in einem Tank oder Eimer ist, aendert sich - darum jedes Mal neu.
        Element fluid = fluidElement(stack);
        if (fluid != null && !elements.contains(fluid)) {
            TreeSet<Element> withFluid = new TreeSet<Element>(elements);
            withFluid.add(fluid);
            elements = withFluid;
        }
        return format(elements, ElementRadiation.doseOf(stack).any());
    }

    /** Das Element einer Fluessigkeit im Gegenstand (Eimer, Tank), sonst null. */
    static Element fluidElement(ItemStack stack) {
        FluidStack fluid = FluidUtil.getFluidContained(stack);
        return fluid != null && fluid.getFluid() != null ? ElementOreDict.fluid(fluid.getFluid().getName()) : null;
    }

    /** Die Elemente eines Gegenstands nach Ordnungszahl - aus milifi selbst oder dem OreDict. */
    static TreeSet<Element> elements(ItemStack stack) {
        TreeSet<Element> found = new TreeSet<Element>();
        if (stack.getItem() instanceof IElementItem) {
            Element e = ((IElementItem) stack.getItem()).element(stack);
            if (e != null) {
                found.add(e);
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
            if (match != null) {
                found.add(match.element);
            }
        }
        return found;
    }

    /** "Sc", "Ag, Pb" oder "U" mit Strahlenzeichen - gelb, wie die Formeln bei GregTech. */
    public static String format(Iterable<Element> elements, boolean radioactive) {
        StringBuilder symbols = new StringBuilder();
        for (Element e : elements) {
            if (symbols.length() > 0) {
                symbols.append(", ");
            }
            symbols.append(e.symbol);
        }
        if (symbols.length() == 0) {
            return "";
        }
        return TextFormatting.YELLOW + symbols.toString() + (radioactive ? " " + RADIOACTIVE : "");
    }
}
