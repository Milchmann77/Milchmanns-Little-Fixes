package net.milchmann77.milifi.compat.jei;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Die JEI-Seite des Schwerionenbeschleunigers: A + B -> Produkt, gezeichnet aus
 * dem Teil seiner Fenstertextur ab (0, 186). Feste Elemente als Gegenstand,
 * Gase und Fluessigkeiten als Fluessigkeit im selben Feld.
 */
public class IonFusionCategory implements IRecipeCategory<IonFusionWrapper> {

    public static final String UID = Milchmann77Constants.MODID + ".ion_fusion";

    static final ResourceLocation TEXTURE =
            new ResourceLocation(Milchmann77Constants.MODID, "textures/gui/ion_accelerator.png");

    private final IDrawable background;
    private final IDrawable icon;

    IonFusionCategory(IGuiHelper gui) {
        this.background = gui.createDrawable(TEXTURE, 0, 190, 140, 48);
        this.icon = gui.createDrawableIngredient(new ItemStack(MilifiBlocks.ionAccelerator));
    }

    @Override
    public String getUid() {
        return UID;
    }

    @Override
    public String getTitle() {
        return I18n.format("tile.milifi.ion_accelerator.name");
    }

    @Override
    public String getModName() {
        return "Milchmanns Little Fixes";
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayout layout, IonFusionWrapper recipe, IIngredients ingredients) {
        IGuiItemStackGroup items = layout.getItemStacks();
        IGuiFluidStackGroup fluids = layout.getFluidStacks();
        int[][] at = {{8, 2}, {44, 2}, {112, 2}};
        boolean[] fluid = {ElementUnits.asFluid(recipe.fusion.a), ElementUnits.asFluid(recipe.fusion.b),
                ElementUnits.asFluid(recipe.fusion.product)};
        // Je Art eigene Nummern, Eingaenge vor dem Ausgang - wie getIngredients sie liefert.
        int item = 0;
        int liquid = 0;
        for (int i = 0; i < 3; i++) {
            boolean input = i < 2;
            if (fluid[i]) {
                int capacity = (input ? 1 : 2) * ElementUnits.FLUID_UNIT;
                fluids.init(liquid++, input, at[i][0] + 1, at[i][1] + 1, 16, 16, capacity, false, null);
            } else {
                items.init(item++, input, at[i][0], at[i][1]);
            }
        }
        items.set(ingredients);
        fluids.set(ingredients);
    }
}
