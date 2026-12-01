package net.milchmann77.milifi.compat.ic2;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import ic2.api.item.IC2Items;
import ic2.api.recipe.IRecipeInput;
import ic2.api.recipe.Recipes;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.element.ElementFluids;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.Elements;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import org.apache.logging.log4j.Logger;

/**
 * Wie man die Brennstaebe herstellt und wiederaufbereitet - genau wie MOX bei
 * IC2:
 *
 *   Werkbank         UUU / XXX / UUU  (U: Uran-238 oder Uranbarren, X: Barren
 *                    oder Staub des Elements, bei Gasen und Fluessigkeiten eine
 *                    volle Zelle, ein Eimer oder ein Tank mit mindestens
 *                    1000 mB)  ->  Kernbrennstoff
 *                    Plutonium umgekehrt, XXX / UUU / XXX - UUU / PPP / UUU ist
 *                    bei IC2 schon MOX. Aus jedem Behaelter kommen genau
 *                    1000 mB, der Rest bleibt darin (FluidFuelRecipe).
 *   Canning Machine  leerer Brennstab + Kernbrennstoff  ->  Brennstab
 *   Werkbank         Doppel- und Vierfachstab wie bei IC2: UIU (U: unbenutzter
 *                    Brennstab, I: Eisenplatte) -> Doppelstab; UIU / CIC / UIU
 *                    (C: Kupferplatte) oder _D_ / CIC / _D_ (D: Doppelstab)
 *                    -> Vierfachstab
 *   Reaktor          ...  ->  aufgebrauchter Brennstab
 *   Thermal          aufgebrauchter Brennstab  ->  1 Kleines Haeufchen des
 *   Centrifuge       Folgeelements (FuelRods.Rod.product), 3 des Elements,
 *                    1 Eisenstaub; ab 5000 Hitze wie aufgebrauchtes MOX.
 *                    Gase und Fluessigkeiten (Radon, Copernicium, Oganesson)
 *                    kommen als volle Zelle. Oganesson gibt so Element 119
 *                    (ein Kleines Haeufchen) und 3 Zellen Oganesson.
 *                    Doppelstaebe geben das Doppelte und 3 Eisenstaub,
 *                    Vierfachstaebe das Vierfache und 7 - wie bei IC2.
 *   Werkbank oder    neun Kleine Haeufchen  ->  ein Staub - wie die Kleinen
 *   Compressor       Haeufchen Plutonium bei IC2
 *
 * Erst in postInit: Dann stehen alle Barren und Staeube im OreDict (milifi
 * traegt seine Elemente in ElementSetup.postInit ein) und IC2 hat seine
 * Rezeptlisten angelegt. Fehlt fuer ein Element jede Zutat, bleibt sein Stab
 * ohne Rezept.
 */
public final class NuclearRecipes {

    static final ResourceLocation GROUP = new ResourceLocation(Milchmann77Constants.MODID, "fuel_rods");

    /** Hitze der Thermal Centrifuge - wie bei aufgebrauchtem MOX. */
    static final int CENTRIFUGE_HEAT = 5000;

    /** Inhalt einer vollen Zelle fuer Gase und Fluessigkeiten. */
    static final int CELL = 1000;

    private NuclearRecipes() {
    }

    public static void register(Logger log) {
        if (!NuclearItems.present()) {
            return;
        }
        if (Recipes.inputFactory == null || Recipes.cannerBottle == null || Recipes.centrifuge == null) {
            log.warn("Brennstaebe: Rezeptlisten von IC2 fehlen (Canning Machine, Thermal Centrifuge) - keine Rezepte.");
            return;
        }
        ItemStack u238 = IC2Items.getItem("nuclear", "uranium_238");
        ItemStack emptyRod = IC2Items.getItem("crafting", "fuel_rod");
        ItemStack ironDust = IC2Items.getItem("dust", "iron");
        if (isEmpty(u238) || isEmpty(emptyRod) || isEmpty(ironDust)) {
            log.warn("Brennstaebe: Uran-238, leerer Brennstab oder Eisenstaub von IC2 nicht gefunden - keine Rezepte.");
            return;
        }
        Ingredient uranium = Recipes.inputFactory.forAny(Recipes.inputFactory.forStack(u238),
                Recipes.inputFactory.forOreDict("ingotUranium")).getIngredient();
        boolean plates = !OreDictionary.getOres("plateIron", false).isEmpty()
                && !OreDictionary.getOres("plateCopper", false).isEmpty();
        List<String> missing = new ArrayList<String>();
        int done = 0;
        for (FuelRods.Rod rod : FuelRods.all()) {
            Element e = rod.element;
            Material m = material(e);
            if (m == null) {
                missing.add(e.symbol);
                continue;
            }
            ItemStack fuel = new ItemStack(NuclearItems.fuel, 1, e.z);
            Object[] shape = rod.inverted()
                    ? new Object[] {"XXX", "UUU", "XXX", 'X', m.ingredient, 'U', uranium}
                    : new Object[] {"UUU", "XXX", "UUU", 'U', uranium, 'X', m.ingredient};
            IRecipe recipe = m.fluid != null
                    ? new FluidFuelRecipe(GROUP, fuel, m.fluid, shape)
                    : new ShapedOreRecipe(GROUP, fuel, shape);
            add(recipe, "nuclear_fuel/" + e.key());
            Recipes.cannerBottle.addRecipe(Recipes.inputFactory.forStack(emptyRod),
                    Recipes.inputFactory.forStack(fuel), new ItemStack(NuclearItems.fuelRod, 1, e.z), false);

            if (plates) {
                Ingredient single = new UnusedRod(new ItemStack(NuclearItems.fuelRod, 1, e.z));
                Ingredient dual = new UnusedRod(new ItemStack(NuclearItems.dualFuelRod, 1, e.z));
                ItemStack dualRod = new ItemStack(NuclearItems.dualFuelRod, 1, e.z);
                ItemStack quadRod = new ItemStack(NuclearItems.quadFuelRod, 1, e.z);
                add(new ShapedOreRecipe(GROUP, dualRod, "UIU", 'U', single, 'I', "plateIron"),
                        "dual_fuel_rod/" + e.key());
                add(new ShapedOreRecipe(GROUP, quadRod, "UIU", "CIC", "UIU", 'U', single, 'I', "plateIron",
                        'C', "plateCopper"), "quad_fuel_rod/" + e.key());
                add(new ShapedOreRecipe(GROUP, quadRod.copy(), " D ", "CIC", " D ", 'D', dual, 'I', "plateIron",
                        'C', "plateCopper"), "quad_fuel_rod_from_dual/" + e.key());
            }
            centrifuge(NuclearItems.depleted, rod, m, ironDust, 1, 1);
            centrifuge(NuclearItems.depletedDual, rod, m, ironDust, 2, 3);
            centrifuge(NuclearItems.depletedQuad, rod, m, ironDust, 4, 7);
            done++;
        }
        for (Element e : FuelRods.smallPiles()) {
            ItemStack whole = whole(e);
            if (whole != null) {
                ItemStack pile = new ItemStack(NuclearItems.smallPile, 1, e.z);
                add(new ShapedOreRecipe(GROUP, whole, "PPP", "PPP", "PPP", 'P', pile), "small_pile/" + e.key());
                if (Recipes.compressor != null) {
                    Recipes.compressor.addRecipe(Recipes.inputFactory.forStack(pile, 9), null, false, whole.copy());
                }
            }
        }
        log.info("Brennstaebe: {} Elemente mit Kernbrennstoff, Canning Machine und Thermal Centrifuge{}.", done,
                missing.isEmpty() ? "" : " - ohne Zutat und darum ohne Rezept: " + String.join(", ", missing));
    }

    /**
     * Die Wiederaufbereitung eines aufgebrauchten Stabs mit so vielen Zellen:
     * je Zelle 1 Folgeelement und 3 des Elements,
     * dazu so viel Eisenstaub, wie die Huelle hergibt (1, 3, 7 wie bei IC2).
     */
    static void centrifuge(net.minecraft.item.Item depleted, FuelRods.Rod rod, Material m, ItemStack ironDust,
                           int cells, int iron) {
        List<ItemStack> outputs = new ArrayList<ItemStack>();
        if (rod.product != null) {
            ItemStack product = product(rod.product);
            if (product != null) {
                product.setCount(cells);
                outputs.add(product);
            }
        }
        if (rod.returnsElement()) {
            ItemStack back = m.unit.copy();
            back.setCount(3 * cells);
            outputs.add(back);
        }
        ItemStack casing = ironDust.copy();
        casing.setCount(iron);
        outputs.add(casing);
        NBTTagCompound heat = new NBTTagCompound();
        heat.setInteger("minHeat", CENTRIFUGE_HEAT);
        Recipes.centrifuge.addRecipe(Recipes.inputFactory.forStack(new ItemStack(depleted, 1, rod.element.z)),
                heat, false, outputs.toArray(new ItemStack[0]));
    }

    /**
     * Nur ein unbenutzter Brennstab - wie IC2s "@0" bei den Doppel- und
     * Vierfachstaeben. Sonst liesse sich aus fast aufgebrauchten Staeben ein
     * frischer Doppelstab bauen.
     */
    static final class UnusedRod extends Ingredient {
        UnusedRod(ItemStack stack) {
            super(stack);
        }

        @Override
        public boolean apply(ItemStack stack) {
            return super.apply(stack) && ItemFuelRod.used(stack) == 0;
        }

        @Override
        public boolean isSimple() {
            return false;
        }
    }

    /**
     * Der Kernbrennstoff aus einem Gas oder einer Fluessigkeit: Aus jedem
     * Behaelter kommt genau eine Zelle (1000 mB), der Rest bleibt darin - drei
     * Tanks mit je 1 000 000 mB Oganesson haben danach je 999 000 mB. Sonst
     * behielte die Werkbank nur, was der Behaelter selbst als Rest angibt
     * (getContainerItem: der leere Eimer, die leere Zelle), und ein Tank ginge
     * samt Inhalt verloren.
     */
    static final class FluidFuelRecipe extends ShapedOreRecipe {
        private final Fluid fluid;

        FluidFuelRecipe(ResourceLocation group, ItemStack result, Fluid fluid, Object... recipe) {
            super(group, result, recipe);
            this.fluid = fluid;
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(InventoryCrafting inv) {
            NonNullList<ItemStack> remaining = ForgeHooks.defaultRecipeGetRemainingItems(inv);
            for (int i = 0; i < remaining.size(); i++) {
                ItemStack rest = drained(inv.getStackInSlot(i), fluid);
                if (rest != null) {
                    remaining.set(i, rest);
                }
            }
            return remaining;
        }
    }

    /**
     * Was von einem Behaelter mit dieser Fluessigkeit bleibt, wenn eine Zelle
     * (1000 mB) herauskommt - null, wenn er keine ganze Zelle davon hergibt
     * (dann zaehlt, was der Gegenstand selbst als Rest angibt). Abgefuellt wird
     * aus einer Kopie: Der Stapel in der Werkbank bleibt, wie er ist.
     */
    @Nullable
    static ItemStack drained(ItemStack stack, Fluid fluid) {
        if (stack.isEmpty() || !stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return null;
        }
        ItemStack one = stack.copy();
        one.setCount(1);
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(one);
        if (handler == null) {
            return null;
        }
        FluidStack test = handler.drain(CELL, false);
        if (test == null || test.amount < CELL || !same(test.getFluid(), fluid)) {
            return null;
        }
        FluidStack done = handler.drain(CELL, true);
        if (done == null || done.amount < CELL) {
            return null;
        }
        return handler.getContainer();
    }

    /** Dieselbe Fluessigkeit - zur Not am Namen erkannt. */
    static boolean same(@Nullable Fluid a, @Nullable Fluid b) {
        return a == b || (a != null && b != null && a.getName().equals(b.getName()));
    }

    /** Was man fuer den Kernbrennstoff braucht und was die Centrifuge zurueckgibt. */
    static final class Material {
        final Ingredient ingredient;
        /** Eine Einheit des Elements - davon gibt die Centrifuge drei zurueck. */
        final ItemStack unit;
        /** Bei Gasen und Fluessigkeiten die Fluessigkeit, sonst null. */
        @Nullable
        final Fluid fluid;

        Material(Ingredient ingredient, ItemStack unit, @Nullable Fluid fluid) {
            this.ingredient = ingredient;
            this.unit = unit;
            this.fluid = fluid;
        }
    }

    static Material material(Element e) {
        if (e.phase != Element.Phase.SOLID) {
            Fluid fluid = fluid(e);
            ItemStack cell = fluid == null ? null : cell(fluid);
            if (cell == null) {
                return null;
            }
            return new Material(Recipes.inputFactory.forFluidContainer(fluid, CELL).getIngredient(), cell, fluid);
        }
        List<IRecipeInput> inputs = new ArrayList<IRecipeInput>();
        ItemStack unit = null;
        if (e == Element.PLUTONIUM) {
            // Wie bei MOX: das Plutonium von IC2 - und zurueck kommt es auch.
            ItemStack plutonium = IC2Items.getItem("nuclear", "plutonium");
            if (!isEmpty(plutonium)) {
                inputs.add(Recipes.inputFactory.forStack(plutonium));
                unit = plutonium;
            }
        }
        for (String name : new String[] {"ingot" + e.oreName, "dust" + e.oreName}) {
            if (!OreDictionary.getOres(name, false).isEmpty()) {
                inputs.add(Recipes.inputFactory.forOreDict(name));
            }
        }
        if (unit == null) {
            unit = unit(e);
        }
        if (inputs.isEmpty() || unit == null) {
            return null;
        }
        return new Material(Recipes.inputFactory.forAny(inputs).getIngredient(), unit, null);
    }

    /** Ein Barren des Elements - von milifi oder aus dem OreDict -, sonst ein Staub. */
    static ItemStack unit(Element e) {
        if (Elements.isActive(e) && e.hasIngot()) {
            return ElementContent.stack(e, ElementForm.INGOT, 1);
        }
        ItemStack ingot = first("ingot" + e.oreName);
        if (ingot != null) {
            return ingot;
        }
        return whole(e);
    }

    /** Ein Staub des Elements - von milifi oder aus dem OreDict -, sonst ein Barren. */
    static ItemStack whole(Element e) {
        if (Elements.isActive(e) && e.hasDust()) {
            return ElementContent.stack(e, ElementForm.DUST, 1);
        }
        ItemStack dust = first("dust" + e.oreName);
        return dust != null ? dust : first("ingot" + e.oreName);
    }

    /** Was beim Wiederaufbereiten neu entsteht: ein Kleines Haeufchen, bei Gasen eine volle Zelle. */
    static ItemStack product(Element e) {
        if (e.phase == Element.Phase.SOLID) {
            return new ItemStack(NuclearItems.smallPile, 1, e.z);
        }
        Fluid fluid = fluid(e);
        return fluid == null ? null : cell(fluid);
    }

    static Fluid fluid(Element e) {
        Fluid fluid = ElementFluids.fluid(e);
        return fluid != null ? fluid : FluidRegistry.getFluid(e.key());
    }

    /** Eine Zelle von IC2 mit 1000 mB. */
    static ItemStack cell(Fluid fluid) {
        ItemStack empty = IC2Items.getItem("fluid_cell");
        if (isEmpty(empty)) {
            return null;
        }
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(empty);
        if (handler == null || handler.fill(new FluidStack(fluid, CELL), true) != CELL) {
            return null;
        }
        return handler.getContainer();
    }

    private static ItemStack first(String oreName) {
        for (ItemStack stack : OreDictionary.getOres(oreName, false)) {
            if (!stack.isEmpty()) {
                ItemStack copy = stack.copy();
                if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                    copy.setItemDamage(0);
                }
                copy.setCount(1);
                return copy;
            }
        }
        return null;
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.isEmpty();
    }

    private static void add(IRecipe recipe, String name) {
        recipe.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, name));
        ForgeRegistries.RECIPES.register(recipe);
    }
}
