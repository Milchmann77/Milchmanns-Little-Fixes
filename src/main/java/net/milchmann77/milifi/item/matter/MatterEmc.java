package net.milchmann77.milifi.item.matter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import moze_intel.projecte.api.ProjectEAPI;
import moze_intel.projecte.api.event.EMCRemapEvent;
import moze_intel.projecte.config.CustomEMCParser;
import moze_intel.projecte.emc.EMCMapper;
import moze_intel.projecte.emc.SimpleStack;
import moze_intel.projecte.emc.json.NSSItem;
import net.milchmann77.milifi.init.MilifiMatterTools;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Sorgt dafuer, dass die Materie-Werkzeuge und -Ruestungen EMC haben.
 *
 * Eigentlich rechnet ProjectE den EMC selbst aus den Rezepten aus, und unsere
 * Rezepte sind ganz gewoehnliche. Das greift aber nicht immer - zum Beispiel,
 * wenn in config/ProjectE/mapping.cfg "pregenerate" an ist: Dann holt ProjectE
 * die Werte aus pregenerated_emc.json und rechnet gar nicht mehr neu, und eine
 * Datei von vor diesen Werkzeugen kennt sie nicht.
 *
 * Deshalb schauen wir nach jeder Berechnung nach - EMCRemapEvent kommt auch,
 * wenn die Werte aus der Datei stammen. Hat ein Teil dann keinen EMC, rechnen
 * wir ihn so aus, wie ProjectE es mit dem Rezept getan haette: alle Zutaten
 * zusammen, zurueckbleibende Behaelter wieder abgezogen, geteilt durch die
 * Stueckzahl, und von mehreren Rezepten das guenstigste. Was ProjectE schon
 * kennt, bleibt, wie es ist, und was in custom_emc.json auf 0 steht, bleibt
 * ohne EMC.
 *
 * Hat eine Zutat selbst keinen EMC - etwa die Magenta-Materie -, geht das
 * nicht. Welche Zutaten fehlen, steht dann im Log.
 *
 * WICHTIG: Nur registrieren, wenn ProjectE geladen ist.
 */
public final class MatterEmc {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private MatterEmc() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(MatterEmc.class);
    }

    /** Kommt, sobald ProjectE mit dem EMC fertig ist - beim Serverstart und nach /projecte reloadEMC. */
    @SubscribeEvent
    public static void onRemap(EMCRemapEvent event) {
        List<Item> items = MilifiMatterTools.all();
        if (items.isEmpty()) {
            return;
        }
        try {
            report(fill(items, CraftingManager.REGISTRY, zeroed()), items.size());
        } catch (RuntimeException | LinkageError e) {
            // Innereien von ProjectE koennen sich aendern - dann lieber ohne EMC als ein Absturz.
            LOG.warn("EMC: Die Materie-Werkzeuge und -Ruestungen konnten nicht nachgetragen werden.", e);
        }
    }

    /** Was beim Nachtragen herauskam - fuer das Log und die Tests. */
    static final class Result {
        /** Hatte ProjectE schon. */
        int known;
        /** Haben wir aus den Rezepten nachgetragen. */
        int added;
        /** Stehen in custom_emc.json auf 0 und bleiben deshalb ohne. */
        int zeroed;
        /** Bleiben ohne EMC. */
        final List<Item> missing = new ArrayList<Item>();
        /** Fremde Zutaten ohne EMC, als "name|meta" - daran liegt es dann. */
        final Set<String> lacking = new LinkedHashSet<String>();
    }

    /**
     * Traegt fuer jedes Teil ohne EMC den Wert aus seinen Rezepten ein.
     *
     * @param items   unsere Teile, Stufe fuer Stufe
     * @param recipes alle Rezepte - nur die fuer unsere Teile zaehlen
     * @param zeroed  Registry-Namen, die ausdruecklich ohne EMC bleiben sollen
     */
    static Result fill(List<Item> items, Iterable<IRecipe> recipes, Set<String> zeroed) {
        Set<Item> ours = new HashSet<Item>(items);
        Map<Item, List<IRecipe>> byOutput = new HashMap<Item, List<IRecipe>>();
        for (IRecipe recipe : recipes) {
            ItemStack out;
            try {
                out = recipe.getRecipeOutput();
            } catch (RuntimeException e) {
                continue;   // ein kaputtes Rezept einer anderen Mod - betrifft uns nicht
            }
            if (!out.isEmpty() && ours.contains(out.getItem())) {
                List<IRecipe> list = byOutput.get(out.getItem());
                if (list == null) {
                    list = new ArrayList<IRecipe>();
                    byOutput.put(out.getItem(), list);
                }
                list.add(recipe);
            }
        }

        Result result = new Result();
        List<Item> open = new ArrayList<Item>();
        for (Item item : items) {
            if (value(new ItemStack(item)) > 0) {
                result.known++;
            } else if (zeroed.contains(String.valueOf(item.getRegistryName()))) {
                result.zeroed++;
            } else {
                open.add(item);
            }
        }

        // Jedes Teil braucht das der Stufe davor. Solange noch eines
        // dazukommt, eine weitere Runde.
        boolean progress = true;
        while (progress && !open.isEmpty()) {
            progress = false;
            for (Iterator<Item> it = open.iterator(); it.hasNext();) {
                Item item = it.next();
                long value = cheapest(byOutput.get(item), null, ours);
                if (value > 0) {
                    EMCMapper.emc.put(new SimpleStack(item.getRegistryName(), 0), value);
                    result.added++;
                    it.remove();
                    progress = true;
                }
            }
        }

        // Was jetzt noch offen ist, bleibt ohne - die fremden Zutaten ohne
        // EMC dazu merken, damit im Log steht, woran es liegt.
        for (Item item : open) {
            result.missing.add(item);
            if (byOutput.containsKey(item)) {
                cheapest(byOutput.get(item), result.lacking, ours);
            } else {
                result.lacking.add("kein Rezept fuer " + item.getRegistryName());
            }
        }
        return result;
    }

    /** Das guenstigste Rezept je Stueck, oder 0, wenn sich keines berechnen laesst. */
    private static long cheapest(List<IRecipe> recipes, Set<String> lacking, Set<Item> ours) {
        long best = 0;
        if (recipes != null) {
            for (IRecipe recipe : recipes) {
                long cost;
                try {
                    cost = cost(recipe, lacking, ours);
                } catch (RuntimeException e) {
                    continue;   // laesst sich nicht auswerten - wie bei ProjectE einfach auslassen
                }
                if (cost > 0 && (best == 0 || cost < best)) {
                    best = cost;
                }
            }
        }
        return best;
    }

    /**
     * Was ein Rezept je Stueck kostet - 0, wenn einer Zutat der EMC fehlt.
     * Wie bei ProjectE: steht eine Zutat fuer mehrere Sachen (Ore Dictionary),
     * zaehlt die guenstigste davon.
     */
    private static long cost(IRecipe recipe, Set<String> lacking, Set<Item> ours) {
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            // Eine Rezeptart, die ihre Zutaten nicht verraet.
            return 0;
        }
        long sum = 0;
        boolean complete = true;
        try {
            for (Ingredient ingredient : ingredients) {
                ItemStack[] stacks = ingredient.getMatchingStacks();
                if (stacks.length == 0) {
                    continue;   // leeres Feld
                }
                Long best = null;
                for (ItemStack stack : stacks) {
                    Long net = net(stack);
                    if (net != null && (best == null || net < best)) {
                        best = net;
                    }
                }
                if (best == null) {
                    complete = false;
                    if (lacking != null && !ours.contains(stacks[0].getItem())) {
                        lacking.add(stacks[0].getItem().getRegistryName() + "|" + stacks[0].getMetadata());
                    }
                } else {
                    sum = Math.addExact(sum, best);
                }
            }
        } catch (ArithmeticException e) {
            return 0;   // zu gross fuer einen long - rechnet ProjectE auch nicht
        }
        int count = recipe.getRecipeOutput().getCount();
        return complete && sum > 0 ? sum / Math.max(1, count) : 0;
    }

    /** EMC einer Zutat abzueglich des Behaelters, der im Raster zurueckbleibt; null, wenn einer fehlt. */
    private static Long net(ItemStack stack) {
        long value = value(stack);
        if (value <= 0) {
            return null;
        }
        if (stack.getMetadata() != OreDictionary.WILDCARD_VALUE && stack.getItem().hasContainerItem(stack)) {
            ItemStack container = stack.getItem().getContainerItem(stack);
            if (!container.isEmpty()) {
                long back = value(container);
                if (back <= 0) {
                    return null;
                }
                return value - back;
            }
        }
        return value;
    }

    /** Der EMC laut ProjectE; bei "jede Sorte" (Wildcard) der der ersten Sorte. */
    private static long value(ItemStack stack) {
        if (stack.getMetadata() == OreDictionary.WILDCARD_VALUE) {
            stack = new ItemStack(stack.getItem(), 1, 0);
        }
        return ProjectEAPI.getEMCProxy().getValue(stack);
    }

    /** Was in custom_emc.json ausdruecklich auf 0 steht, soll ohne EMC bleiben. */
    static Set<String> zeroed() {
        Set<String> names = new HashSet<String>();
        CustomEMCParser.CustomEMCFile file = CustomEMCParser.currentEntries;
        if (file == null || file.entries == null) {
            return names;
        }
        for (CustomEMCParser.CustomEMCEntry entry : file.entries) {
            if (entry.emc == 0 && entry.nss instanceof NSSItem) {
                NSSItem nss = (NSSItem) entry.nss;
                if (nss.damage == 0 || nss.damage == OreDictionary.WILDCARD_VALUE) {
                    names.add(nss.itemName);
                }
            }
        }
        return names;
    }

    static void report(Result result, int total) {
        if (result.added > 0) {
            LOG.info("EMC: {} von {} Materie-Teilen hatte ProjectE nicht berechnet (pregenerate in "
                    + "config/ProjectE/mapping.cfg?) - aus den Rezepten nachgetragen.", result.added, total);
        }
        if (result.zeroed > 0) {
            LOG.info("EMC: In custom_emc.json auf 0 und damit ohne EMC: {} Materie-Teil(e).", result.zeroed);
        }
        if (!result.missing.isEmpty()) {
            LOG.warn("EMC: {} von {} Materie-Teilen bleiben ohne EMC, darunter {}. Ohne EMC sind diese Zutaten: {}",
                    result.missing.size(), total, result.missing.get(0).getRegistryName(),
                    result.lacking.isEmpty() ? "keine fremden - es haengt an Teilen, die in custom_emc.json auf 0 stehen"
                            : String.join(", ", result.lacking));
        } else if (result.added == 0 && result.zeroed == 0) {
            LOG.info("EMC: Alle {} Materie-Teile haben EMC.", total);
        }
    }
}
