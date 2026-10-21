package net.milchmann77.milifi.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import moze_intel.projecte.api.ProjectEAPI;
import moze_intel.projecte.api.event.EMCRemapEvent;
import moze_intel.projecte.config.CustomEMCParser;
import moze_intel.projecte.emc.EMCMapper;
import moze_intel.projecte.emc.SimpleStack;
import moze_intel.projecte.emc.json.NSSItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * EMC fuer die Materie-Bumerangs - nach demselben Muster wie MatterEmc fuer
 * die Materie-Werkzeuge.
 *
 * Eigentlich rechnet ProjectE EMC aus den Rezepten selbst aus. Hat es die
 * Werte aber vorab erzeugt (pregenerate in config/ProjectE/mapping.cfg),
 * fehlen sie fuer alles Neue. Nach jeder Neuberechnung (EMCRemapEvent) wird
 * deshalb nachgetragen, was fehlt: aus dem guenstigsten Rezept, Summe der
 * Zutaten geteilt durch die Stueckzahl. Stufe fuer Stufe, denn jeder
 * Bumerang braucht den vorigen als Zutat.
 *
 * Wer einem Bumerang in config/ProjectE/custom_emc.json ausdruecklich 0
 * gegeben hat, behaelt die 0.
 */
public final class BoomerangEmc {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private BoomerangEmc() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(BoomerangEmc.class);
    }

    @SubscribeEvent
    public static void onRemap(EMCRemapEvent event) {
        try {
            Map<Item, Long> found = fill(MatterBoomerangs.all(), CraftingManager.REGISTRY,
                    new ToLongFunction<ItemStack>() {
                        @Override
                        public long applyAsLong(ItemStack stack) {
                            return ProjectEAPI.getEMCProxy().getValue(stack);
                        }
                    }, zeroed());
            for (Map.Entry<Item, Long> entry : found.entrySet()) {
                EMCMapper.emc.put(new SimpleStack(entry.getKey().getRegistryName(), 0), entry.getValue());
            }
            if (!found.isEmpty()) {
                LOG.info("EMC: {} Materie-Bumerangs hatte ProjectE nicht berechnet - aus den Rezepten nachgetragen.",
                        found.size());
            }
        } catch (RuntimeException e) {
            LOG.warn("EMC: Die Materie-Bumerangs konnten nicht nachgetragen werden.", e);
        }
    }

    /**
     * Die fehlenden Werte, in der Reihenfolge, in der sie sich ergeben haben.
     * Was schon EMC hat oder ausdruecklich auf 0 steht, bleibt draussen, ein
     * Bumerang ohne bezahlbares Rezept auch.
     *
     * @param emc    der Wert eines Stapels laut ProjectE, 0 fuer keinen
     * @param zeroed Registry-Namen, die in custom_emc.json 0 bekommen haben
     */
    static Map<Item, Long> fill(List<Item> items, Iterable<IRecipe> recipes, ToLongFunction<ItemStack> emc,
                                Set<String> zeroed) {
        Map<Item, List<IRecipe>> byOutput = new HashMap<Item, List<IRecipe>>();
        for (Item item : items) {
            byOutput.put(item, new ArrayList<IRecipe>());
        }
        for (IRecipe recipe : recipes) {
            ItemStack output = recipe.getRecipeOutput();
            if (!output.isEmpty() && byOutput.containsKey(output.getItem())) {
                byOutput.get(output.getItem()).add(recipe);
            }
        }

        Map<Item, Long> found = new LinkedHashMap<Item, Long>();
        List<Item> open = new ArrayList<Item>();
        for (Item item : items) {
            if (emc.applyAsLong(new ItemStack(item)) <= 0 && !zeroed.contains(String.valueOf(item.getRegistryName()))) {
                open.add(item);
            }
        }
        // Immer wieder durch, solange sich etwas ergibt: der Bumerang einer
        // Stufe wird erst bezahlbar, wenn der vorige einen Wert hat.
        boolean progress = true;
        while (progress && !open.isEmpty()) {
            progress = false;
            for (Iterator<Item> it = open.iterator(); it.hasNext();) {
                Item item = it.next();
                long cost = cheapest(byOutput.get(item), emc, found);
                if (cost > 0) {
                    found.put(item, cost);
                    it.remove();
                    progress = true;
                }
            }
        }
        return found;
    }

    private static long cheapest(List<IRecipe> recipes, ToLongFunction<ItemStack> emc, Map<Item, Long> found) {
        long best = 0;
        for (IRecipe recipe : recipes) {
            long cost;
            try {
                cost = cost(recipe, emc, found);
            } catch (RuntimeException e) {
                continue;   // ein fremdes Rezept, das sich nicht befragen laesst
            }
            if (cost > 0 && (best == 0 || cost < best)) {
                best = cost;
            }
        }
        return best;
    }

    /** Was die Zutaten kosten, je Stueck des Ergebnisses - 0, wenn eine Zutat keinen Wert hat. */
    static long cost(IRecipe recipe, ToLongFunction<ItemStack> emc, Map<Item, Long> found) {
        long sum = 0;
        boolean any = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.apply(ItemStack.EMPTY)) {
                continue;   // leeres Feld im Raster
            }
            ItemStack[] stacks = ingredient.getMatchingStacks();
            long cheapest = 0;
            for (ItemStack stack : stacks) {
                long value = net(stack, emc, found);
                if (value > 0 && (cheapest == 0 || value < cheapest)) {
                    cheapest = value;
                }
            }
            if (cheapest <= 0) {
                return 0;   // diese Zutat hat keinen Wert - das Rezept zaehlt nicht
            }
            try {
                sum = Math.addExact(sum, cheapest);
            } catch (ArithmeticException e) {
                return 0;
            }
            any = true;
        }
        return any ? sum / Math.max(1, recipe.getRecipeOutput().getCount()) : 0;
    }

    /** Der Wert einer Zutat, abzueglich dessen, was im Raster zurueckbleibt (Eimer und dergleichen). */
    private static long net(ItemStack stack, ToLongFunction<ItemStack> emc, Map<Item, Long> found) {
        long value = value(stack, emc, found);
        if (value <= 0) {
            return 0;
        }
        if (stack.getItem().hasContainerItem(stack)) {
            ItemStack container = stack.getItem().getContainerItem(stack);
            if (!container.isEmpty()) {
                value -= value(container, emc, found);
            }
        }
        return value > 0 ? value : 0;
    }

    private static long value(ItemStack stack, ToLongFunction<ItemStack> emc, Map<Item, Long> found) {
        Long computed = found.get(stack.getItem());
        if (computed != null) {
            return computed;
        }
        ItemStack probe = stack.getMetadata() == OreDictionary.WILDCARD_VALUE
                ? new ItemStack(stack.getItem(), 1, 0) : stack;
        return emc.applyAsLong(probe);
    }

    /** Registry-Namen, denen custom_emc.json ausdruecklich 0 gibt. */
    private static Set<String> zeroed() {
        Set<String> zeroed = new HashSet<String>();
        if (CustomEMCParser.currentEntries == null || CustomEMCParser.currentEntries.entries == null) {
            return zeroed;
        }
        for (CustomEMCParser.CustomEMCEntry entry : CustomEMCParser.currentEntries.entries) {
            if (entry.emc <= 0 && entry.nss instanceof NSSItem) {
                NSSItem item = (NSSItem) entry.nss;
                if (item.damage == 0 || item.damage == OreDictionary.WILDCARD_VALUE) {
                    zeroed.add(item.itemName);
                }
            }
        }
        return zeroed;
    }
}
