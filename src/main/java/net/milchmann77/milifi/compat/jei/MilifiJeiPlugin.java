package net.milchmann77.milifi.compat.jei;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IAdvancedGuiHandler;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.accelerator.IonFusion;
import net.milchmann77.milifi.client.GuiIonAccelerator;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.minecraft.item.ItemStack;

/**
 * JEI zeigt alle Kombinationen des Schwerionenbeschleunigers - mit Energie und
 * Dauer. Nur die, deren Elemente es im Modpack gibt (als Barren, Staub,
 * Stueck, Kristall oder Fluessigkeit). Klick auf den Pfeil im Fenster oeffnet
 * die Liste.
 *
 * JEI findet das Plugin selbst (@JEIPlugin); ohne JEI wird die Klasse nie geladen.
 */
@JEIPlugin
public class MilifiJeiPlugin implements IModPlugin {

    @Override
    public void registerCategories(IRecipeCategoryRegistration registry) {
        IGuiHelper gui = registry.getJeiHelpers().getGuiHelper();
        registry.addRecipeCategories(new IonFusionCategory(gui));
    }

    @Override
    public void register(IModRegistry registry) {
        List<IonFusionWrapper> recipes = new ArrayList<IonFusionWrapper>();
        for (IonFusion.Fusion fusion : IonFusion.all()) {
            if (ElementUnits.available(fusion.a) && ElementUnits.available(fusion.b)
                    && ElementUnits.available(fusion.product)) {
                recipes.add(new IonFusionWrapper(fusion));
            }
        }
        registry.addRecipes(recipes, IonFusionCategory.UID);
        registry.addRecipeCatalyst(new ItemStack(MilifiBlocks.ionAccelerator), IonFusionCategory.UID);
        registry.addRecipeClickArea(GuiIonAccelerator.class, 74, 21, 32, 14, IonFusionCategory.UID);
        // Die Seitenleiste rechts neben dem Fenster - dort legt JEI seine Liste nicht hin.
        registry.addAdvancedGuiHandlers(new IAdvancedGuiHandler<GuiIonAccelerator>() {
            @Override
            public Class<GuiIonAccelerator> getGuiContainerClass() {
                return GuiIonAccelerator.class;
            }

            @Override
            public List<Rectangle> getGuiExtraAreas(GuiIonAccelerator gui) {
                return Collections.singletonList(gui.sidePanel());
            }
        });
    }
}
