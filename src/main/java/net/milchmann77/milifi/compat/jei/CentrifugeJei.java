package net.milchmann77.milifi.compat.jei;

import java.util.ArrayList;
import java.util.List;

import cofh.thermalexpansion.gui.client.machine.GuiCentrifuge;
import cofh.thermalexpansion.plugins.jei.RecipeUidsTE;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.recipe.IRecipeCategory;
import net.milchmann77.milifi.compat.te.CentrifugeExtras;
import net.milchmann77.milifi.compat.te.CentrifugeMinerals;
import net.minecraft.item.ItemStack;

/**
 * Was die JEI-Seite der Mineralien von Thermal Expansion braucht: die Maschine als Symbol und Katalysator, ihre Rezepte
 * und den Pfeil im Fenster. Nur laden, wenn Thermal da ist (MilifiJeiPlugin fragt vorher).
 */
final class CentrifugeJei {

    private CentrifugeJei() {
    }

    static IRecipeCategory<CentrifugeMineralWrapper> category(IGuiHelper gui) {
        return new CentrifugeMineralCategory(gui, CentrifugeExtras.machine());
    }

    static void register(IModRegistry registry) {
        List<CentrifugeMineralWrapper> recipes = new ArrayList<>();
        for (CentrifugeMinerals.Split split : CentrifugeMinerals.registered()) {
            recipes.add(new CentrifugeMineralWrapper(split.inputs, split.outputs, split.first, split.second,
                    split.mineral.formula, CentrifugeMinerals.energy(split.mineral)));
        }
        if (recipes.isEmpty()) {
            return;
        }
        registry.addRecipes(recipes, CentrifugeMineralCategory.UID);
        ItemStack machine = CentrifugeExtras.machine();
        if (!machine.isEmpty()) {
            registry.addRecipeCatalyst(machine, CentrifugeMineralCategory.UID);
        }
        // Derselbe Pfeil wie bei Thermal. JEI nimmt den zuerst angemeldeten: dieser zeigt Thermals zwei Seiten und
        // dahinter milifis, Thermals nur seine zwei - milifis Seite gibt es dann ueber die Maschine (U).
        registry.addRecipeClickArea(GuiCentrifuge.class, 72, 34, 24, 16, RecipeUidsTE.CENTRIFUGE,
                RecipeUidsTE.CENTRIFUGE_MOBS, CentrifugeMineralCategory.UID);
    }
}
