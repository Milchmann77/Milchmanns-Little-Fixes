package net.milchmann77.milifi.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.recipe.IRecipeCategory;
import micdoodle8.mods.galacticraft.core.GCBlocks;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.compat.gc.MineralCompression;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.Minerals;
import net.milchmann77.milifi.element.Minerals.Mineral;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * Was die JEI-Seite der Mineralien aus den Kompressoren braucht: die Maschinen als Symbol und Katalysatoren
 * (Kompressor, Elektrischer und Fortgeschrittener Kompressor) und je Mineral ein Rezept - so, wie die Zentrifuge es
 * zerlegt: feste Elemente als Gegenstaende, Gase (und Quecksilber, wenn es eine Fluessigkeit gibt) in Tanks. Nur
 * Mineralien, deren Formen und Elemente es im Modpack gibt. Nur laden, wenn Galacticraft da ist (MilifiJeiPlugin
 * fragt vorher).
 */
final class CompressorJei {

    private CompressorJei() {
    }

    /** Kompressor (machine:12), Elektrischer (machine2:0), Fortgeschrittener (machine4:0) - wie Galacticrafts JEI. */
    static List<ItemStack> machines() {
        List<ItemStack> list = new ArrayList<>(3);
        add(list, GCBlocks.machineBase, 12);
        add(list, GCBlocks.machineBase2, 0);
        add(list, GCBlocks.machineBase4, 0);
        return list;
    }

    private static void add(List<ItemStack> list, Block block, int meta) {
        if (block != null) {
            list.add(new ItemStack(block, 1, meta));
        }
    }

    static IRecipeCategory<CompressorMineralWrapper> category(IGuiHelper gui) {
        List<ItemStack> machines = machines();
        return new CompressorMineralCategory(gui, machines.isEmpty() ? null : machines.get(0));
    }

    static void register(IModRegistry registry) {
        List<CompressorMineralWrapper> recipes = new ArrayList<>();
        for (Mineral mineral : Minerals.ALL) {
            CompressorMineralWrapper recipe = recipe(mineral);
            if (recipe != null) {
                recipes.add(recipe);
            }
        }
        if (recipes.isEmpty()) {
            return;
        }
        registry.addRecipes(recipes, CompressorMineralCategory.UID);
        for (ItemStack machine : machines()) {
            registry.addRecipeCatalyst(machine, CompressorMineralCategory.UID);
        }
    }

    /** Das Rezept eines Minerals - null, wenn es das Mineral oder eins seiner Elemente nicht gibt. */
    static CompressorMineralWrapper recipe(Mineral mineral) {
        List<ItemStack> forms = MineralCompression.forms(mineral);
        if (forms.isEmpty()) {
            return null;
        }
        List<List<ItemStack>> solids = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (Map.Entry<Element, Integer> atom : mineral.atoms.entrySet()) {
            Fluid fluid = Minerals.fluidFor(atom.getKey());
            if (fluid != null) {
                fluids.add(new FluidStack(fluid, atom.getValue() * Minerals.GAS_UNIT));
                continue;
            }
            List<ItemStack> items = ElementUnits.items(atom.getKey());
            if (items.isEmpty()) {
                return null;
            }
            List<ItemStack> counted = new ArrayList<>(items.size());
            for (ItemStack item : items) {
                ItemStack copy = item.copy();
                copy.setCount(atom.getValue());
                counted.add(copy);
            }
            solids.add(counted);
        }
        if (solids.size() > 6 || fluids.size() > 2) {
            return null;
        }
        return new CompressorMineralWrapper(solids, fluids, forms, mineral.formula);
    }
}
