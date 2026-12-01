package net.milchmann77.milifi.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Logger;

import cofh.thermalexpansion.util.managers.machine.FurnaceManager;
import cofh.thermalexpansion.util.managers.machine.PulverizerManager;
import cofh.thermalexpansion.util.managers.machine.SmelterManager;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementByproducts;
import net.milchmann77.milifi.element.ElementByproducts.Machine;
import net.milchmann77.milifi.element.ElementByproducts.Slot;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.element.ElementForm;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Thermal Expansion: die hinzugefuegten Elemente im Pulverizer, im Induction
 * Smelter und im Redstone Furnace - wie die Erze von Thermal Foundation - und
 * die Nebenprodukte.
 *
 * Erst in milifis postInit. Thermal Expansion hat seine Standardrezepte fuer
 * alles im OreDict dann schon angelegt (in seiner postInit), milifis Elemente
 * aber noch nicht gekannt; deren Rezepte kommen deshalb alle von hier, genau
 * nach dem Muster von Thermal Expansion:
 *
 *   Pulverizer       Erz -> 2 Staub (+ Nebenprodukt), Barren -> Staub
 *   Induction Smelter Erz + Sand -> 2 Barren + 5 % Reiche Schlacke
 *                     Erz + Reiche Schlacke -> 3 Barren + 75 % Schlacke
 *                     Erz + Zinnober -> 3 Barren + Nebenprodukt (sonst 75 % Reiche Schlacke)
 *                     Staub + Sand -> Barren + 25 % Schlacke
 *   Redstone Furnace  Erz -> Barren (Nichtmetalle: Staub), Staub -> Barren
 *
 * Den Redstone Furnace braucht es eigens: Thermal Expansion uebernimmt die
 * Ofenrezepte nur einmal, in seiner postInit - milifis kommen spaeter.
 *
 * Die Augments arbeiten mit genau diesen Rezepten und zeigen sie in JEI in
 * eigenen Reitern: der Tectonic Initiator (Petrotheum) im Pulverizer und der
 * Pyro-Concentrator (Pyrotheum) im Induction Smelter bei Erzen, die
 * Erzaufbereitung im Redstone Furnace ebenso.
 *
 * Ein Nebenprodukt an einem fremden Erz (Uran, Zink, Salpeter ...) ersetzt nur
 * ein Rezept, das noch keine Zweitausgabe hat - Thermals eigene Verwandte
 * (Kupfer -> Gold, Nickel -> Platin) bleiben unangetastet.
 *
 * Nur laden, wenn Thermal Expansion da ist - die Klasse braucht dessen Klassen.
 */
public final class ThermalElements {

    static final int ORE_ENERGY = 4000;
    static final int INGOT_ENERGY = 2000;
    static final int DUST_ENERGY = 1000;
    static final int ORE_MULTIPLIER = 2;
    static final int ORE_MULTIPLIER_SPECIAL = 3;

    /** Wie FurnaceManager.DEFAULT_ENERGY; Staub braucht drei Viertel davon, wie bei Thermal Expansion. */
    static final int FURNACE_ENERGY = 2000;

    private ThermalElements() {
    }

    /** Legt alle Rezepte an und gibt zurueck, welches Nebenprodukt wohin kam. */
    public static Map<Element, Slot> register(Collection<Element> active, Logger log) {
        ItemStack sand = new ItemStack(Blocks.SAND);
        ItemStack cinnabar = material("crystalCinnabar", 866);
        ItemStack richSlag = material("crystalSlagRich", 865);
        ItemStack slag = material("crystalSlag", 864);

        int recipes = 0;
        for (Element e : active) {
            recipes += standard(e, sand, cinnabar, richSlag, slag);
            recipes += furnace(e);
        }

        List<Element> needed = new ArrayList<Element>();
        for (Element e : active) {
            if (e.origin == Element.Origin.BYPRODUCT && e.hasDust()) {
                needed.add(e);
            }
        }
        final ItemStack flux = cinnabar;
        final ItemStack rich = richSlag;
        Map<Element, Slot> plan = ElementByproducts.assign(needed, slot -> free(slot, flux, rich));
        for (Map.Entry<Element, Slot> entry : plan.entrySet()) {
            if (apply(entry.getValue(), entry.getKey(), flux)) {
                recipes++;
            }
        }
        for (Element e : needed) {
            if (!plan.containsKey(e)) {
                log.warn("Elemente: Fuer {} ist kein Erz mit freiem Platz da - es faellt nirgends als Nebenprodukt an.",
                        e.oreName);
            }
        }
        log.info("Elemente: {} Rezepte fuer Thermal Expansion, {} Nebenprodukte verteilt.", recipes, plan.size());
        return plan;
    }

    /** Ein Gegenstand von Thermal Foundation: aus dem OreDict, sonst thermalfoundation:material. */
    public static ItemStack material(String oreName, int meta) {
        NonNullList<ItemStack> ores = OreDictionary.getOres(oreName, false);
        if (!ores.isEmpty()) {
            ItemStack stack = ores.get(0).copy();
            stack.setCount(1);
            return stack;
        }
        Item item = Item.REGISTRY.getObject(new ResourceLocation("thermalfoundation", "material"));
        return item != null ? new ItemStack(item, 1, meta) : ItemStack.EMPTY;
    }

    /** Die Standardrezepte eines Elements; gibt zurueck, wie viele dazukamen. */
    static int standard(Element e, ItemStack sand, ItemStack cinnabar, ItemStack richSlag, ItemStack slag) {
        int added = 0;
        ItemStack dust = ElementContent.stack(e, ElementForm.DUST, 1);
        if (dust.isEmpty()) {
            return 0;
        }
        ItemStack ingot = ElementContent.stack(e, ElementForm.INGOT, 1);
        if (!ingot.isEmpty()) {
            added += count(PulverizerManager.addRecipe(INGOT_ENERGY, ingot, dust.copy()));
            added += count(SmelterManager.addRecipe(DUST_ENERGY, dust, sand, ingot.copy(), slag, 25));
        }
        if (e.hasOre()) {
            ItemStack ore = ElementContent.stack(e, ElementForm.ORE, 1);
            added += count(PulverizerManager.addRecipe(ORE_ENERGY, ore, copy(dust, ORE_MULTIPLIER)));
            if (!ingot.isEmpty()) {
                added += count(SmelterManager.addRecipe(ORE_ENERGY, ore, sand, copy(ingot, ORE_MULTIPLIER),
                        richSlag, 5));
                if (!richSlag.isEmpty()) {
                    added += count(SmelterManager.addRecipe(ORE_ENERGY, ore, richSlag,
                            copy(ingot, ORE_MULTIPLIER_SPECIAL), slag, 75));
                }
                if (!cinnabar.isEmpty()) {
                    added += count(SmelterManager.addRecipe(ORE_ENERGY, ore, cinnabar,
                            copy(ingot, ORE_MULTIPLIER_SPECIAL), richSlag, 75));
                }
            }
        }
        return added;
    }

    /**
     * Der Redstone Furnace: wie die Ofenrezepte von Minecraft (ElementRecipes),
     * mit der Energie, die Thermal Expansion beim Uebernehmen ansetzt.
     */
    static int furnace(Element e) {
        int added = 0;
        ItemStack dust = ElementContent.stack(e, ElementForm.DUST, 1);
        ItemStack ingot = ElementContent.stack(e, ElementForm.INGOT, 1);
        if (!dust.isEmpty() && !ingot.isEmpty() && !FurnaceManager.recipeExists(dust, false)) {
            added += count(FurnaceManager.addRecipe(FURNACE_ENERGY * 3 / 4, dust, ingot.copy()));
        }
        if (e.hasOre()) {
            ItemStack ore = ElementContent.stack(e, ElementForm.ORE, 1);
            ItemStack unit = ingot.isEmpty() ? dust : ingot;
            if (!unit.isEmpty() && !FurnaceManager.recipeExists(ore, false)) {
                added += count(FurnaceManager.addRecipe(FURNACE_ENERGY, ore, unit.copy()));
            }
        }
        return added;
    }

    /** Das erste Erz unter oreName - leer, wenn es keins gibt. */
    static ItemStack hostOre(String host) {
        NonNullList<ItemStack> ores = OreDictionary.getOres("ore" + host, false);
        for (ItemStack stack : ores) {
            if (!stack.isEmpty()) {
                ItemStack one = stack.copy();
                one.setCount(1);
                if (one.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                    one.setItemDamage(0);
                }
                return one;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Ist der Platz zu haben? Das Erz muss es geben, ein Rezept dafuer auch - und
     * es darf noch keine Zweitausgabe haben (im Smelter: hoechstens die Reiche
     * Schlacke, die Thermal Expansion dort sonst ausgibt).
     */
    static boolean free(Slot slot, ItemStack cinnabar, ItemStack richSlag) {
        ItemStack ore = hostOre(slot.host);
        if (ore.isEmpty()) {
            return false;
        }
        if (slot.machine == Machine.PULVERIZER) {
            PulverizerManager.PulverizerRecipe recipe = PulverizerManager.getRecipe(ore);
            return recipe != null && recipe.getSecondaryOutput().isEmpty();
        }
        if (cinnabar.isEmpty()) {
            return false;
        }
        SmelterManager.SmelterRecipe recipe = SmelterManager.getRecipe(ore, cinnabar);
        if (recipe == null) {
            return false;
        }
        ItemStack secondary = recipe.getSecondaryOutput();
        return secondary.isEmpty() || (!richSlag.isEmpty() && secondary.isItemEqual(richSlag));
    }

    /** Haengt das Nebenprodukt an: altes Rezept heraus, gleiches mit Zweitausgabe hinein. */
    static boolean apply(Slot slot, Element byproduct, ItemStack cinnabar) {
        ItemStack ore = hostOre(slot.host);
        int chance = ElementByproducts.chance(byproduct, slot.machine);
        if (slot.machine == Machine.PULVERIZER) {
            PulverizerManager.PulverizerRecipe old = PulverizerManager.getRecipe(ore);
            if (old == null) {
                return false;
            }
            PulverizerManager.removeRecipe(ore);
            return PulverizerManager.addRecipe(old.getEnergy(), ore, old.getPrimaryOutput(),
                    ElementContent.stack(byproduct, ElementForm.DUST, 1), chance) != null;
        }
        SmelterManager.SmelterRecipe old = SmelterManager.getRecipe(ore, cinnabar);
        if (old == null) {
            return false;
        }
        SmelterManager.removeRecipe(ore, cinnabar);
        ItemStack output = byproduct.hasIngot() ? ElementContent.stack(byproduct, ElementForm.INGOT, 1)
                : ElementContent.stack(byproduct, ElementForm.DUST, 1);
        return SmelterManager.addRecipe(old.getEnergy(), ore, cinnabar, old.getPrimaryOutput(), output, chance) != null;
    }

    private static ItemStack copy(ItemStack stack, int count) {
        ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    private static int count(Object recipe) {
        return recipe != null ? 1 : 0;
    }
}
