package net.milchmann77.milifi.compat.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * Ein Mineral aus dem Kompressor fuer JEI: je festem Element ein Platz (alle Staeube, Barren ... des Elements im
 * Wechsel, mit der Zahl der Atome), je Gas ein Tank, und das Mineral in allen Formen. Zeichnet die Rahmen wie die
 * Zentrifuge (CentrifugeMineralWrapper.frame) und unten die Formel mit tiefgestellten Zahlen.
 */
public class CompressorMineralWrapper implements IRecipeWrapper {

    private final List<List<ItemStack>> solids;
    private final List<FluidStack> fluids;
    private final List<ItemStack> forms;
    private final String formula;

    CompressorMineralWrapper(List<List<ItemStack>> solids, List<FluidStack> fluids, List<ItemStack> forms,
            String formula) {
        List<List<ItemStack>> copy = new ArrayList<>(solids.size());
        for (List<ItemStack> alternatives : solids) {
            copy.add(copy(alternatives));
        }
        this.solids = Collections.unmodifiableList(copy);
        List<FluidStack> gases = new ArrayList<>(fluids.size());
        for (FluidStack fluid : fluids) {
            gases.add(fluid.copy());
        }
        this.fluids = Collections.unmodifiableList(gases);
        this.forms = copy(forms);
        this.formula = CentrifugeMineralWrapper.subscript(formula);
    }

    private static List<ItemStack> copy(List<ItemStack> stacks) {
        List<ItemStack> copy = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            copy.add(stack.copy());
        }
        return Collections.unmodifiableList(copy);
    }

    List<List<ItemStack>> solids() {
        return this.solids;
    }

    List<FluidStack> fluids() {
        return this.fluids;
    }

    List<ItemStack> forms() {
        return this.forms;
    }

    /** Beide Tanks im selben Massstab: der vollere ganz voll, auf 1000 mB aufgerundet. */
    int capacity() {
        int most = 0;
        for (FluidStack fluid : this.fluids) {
            most = Math.max(most, fluid.amount);
        }
        return Math.max(1000, (most + 999) / 1000 * 1000);
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, this.solids);
        if (!this.fluids.isEmpty()) {
            ingredients.setInputs(VanillaTypes.FLUID, this.fluids);
        }
        ingredients.setOutputLists(VanillaTypes.ITEM, Collections.singletonList(this.forms));
    }

    @Override
    public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) {
        int n = this.solids.size();
        for (int i = 0; i < n; i++) {
            CentrifugeMineralWrapper.frame(CompressorMineralCategory.inputX(i, n), CompressorMineralCategory.inputY(i,
                    n), 18, 18);
        }
        for (int t = 0; t < this.fluids.size(); t++) {
            CentrifugeMineralWrapper.frame(CompressorMineralCategory.TANK_X, CompressorMineralCategory.tankY(t,
                    this.fluids.size()), 18, CompressorMineralCategory.TANK_FRAME);
        }
        CentrifugeMineralWrapper.frame(CompressorMineralCategory.OUTPUT_X, CompressorMineralCategory.OUTPUT_Y, 18, 18);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.fontRenderer.drawString(this.formula, (width - mc.fontRenderer.getStringWidth(this.formula)) / 2,
                CompressorMineralCategory.TEXT_Y, CentrifugeMineralWrapper.TEXT);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
