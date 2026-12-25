package net.milchmann77.milifi.compat.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.milchmann77.milifi.client.MachineGuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * Ein Mineral fuer JEI: Eingaenge, bis zu sechs Ausgaben, eine Fluessigkeit je Tank. Zeichnet die Rahmen der Plaetze
 * und Tanks, die das Rezept braucht (wie in Thermals Fenster: dunkel oben links, hell unten rechts), die Energie unter
 * dem Pfeil und ganz unten die Formel mit tiefgestellten Zahlen.
 */
public class CentrifugeMineralWrapper implements IRecipeWrapper {

    static final int DARK = 0xFF373737;
    static final int LIGHT = 0xFFFFFFFF;
    static final int GREY = 0xFF8B8B8B;
    static final int TEXT = 0x404040;

    private final List<ItemStack> inputs;
    private final List<ItemStack> outputs;
    @Nullable
    private final FluidStack first;
    @Nullable
    private final FluidStack second;
    private final String formula;
    private final int energy;

    CentrifugeMineralWrapper(List<ItemStack> inputs, List<ItemStack> outputs, @Nullable FluidStack first,
            @Nullable FluidStack second, String formula, int energy) {
        this.inputs = copy(inputs);
        this.outputs = copy(outputs);
        this.first = first == null ? null : first.copy();
        this.second = second == null ? null : second.copy();
        this.formula = subscript(formula);
        this.energy = energy;
    }

    private static List<ItemStack> copy(List<ItemStack> stacks) {
        List<ItemStack> copy = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            copy.add(stack.copy());
        }
        return Collections.unmodifiableList(copy);
    }

    /** "PbSO4" -> "PbSO&#8324;": in diesen Formeln ist jede Ziffer eine Anzahl. */
    static String subscript(String formula) {
        StringBuilder s = new StringBuilder(formula.length());
        for (char c : formula.toCharArray()) {
            s.append(c >= '0' && c <= '9' ? (char) ('\u2080' + (c - '0')) : c);
        }
        return s.toString();
    }

    List<ItemStack> inputs() {
        return this.inputs;
    }

    List<ItemStack> outputs() {
        return this.outputs;
    }

    @Nullable
    FluidStack first() {
        return this.first;
    }

    @Nullable
    FluidStack second() {
        return this.second;
    }

    /** Beide Tanks im selben Massstab: der vollere ganz voll, auf 1000 mB aufgerundet. */
    int capacity() {
        int most = Math.max(this.first == null ? 0 : this.first.amount, this.second == null ? 0 : this.second.amount);
        return Math.max(1000, (most + 999) / 1000 * 1000);
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, Collections.singletonList(this.inputs));
        ingredients.setOutputs(VanillaTypes.ITEM, this.outputs);
        List<FluidStack> fluids = new ArrayList<>(2);
        for (FluidStack fluid : new FluidStack[] {this.first, this.second}) {
            if (fluid != null) {
                fluids.add(fluid);
            }
        }
        if (!fluids.isEmpty()) {
            ingredients.setOutputs(VanillaTypes.FLUID, fluids);
        }
    }

    @Override
    public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) {
        frame(CentrifugeMineralCategory.INPUT_X, CentrifugeMineralCategory.INPUT_Y, 18, 18);
        for (int i = 0; i < this.outputs.size(); i++) {
            frame(CentrifugeMineralCategory.outputX(i), CentrifugeMineralCategory.outputY(i), 18, 18);
        }
        if (this.first != null) {
            frame(CentrifugeMineralCategory.TANK_X, CentrifugeMineralCategory.tankY(0), 18,
                    CentrifugeMineralCategory.TANK_FRAME);
        }
        if (this.second != null) {
            frame(CentrifugeMineralCategory.TANK_X, CentrifugeMineralCategory.tankY(1), 18,
                    CentrifugeMineralCategory.TANK_FRAME);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        // Energie unter Eingang und Pfeil, die Formel darunter in der Mitte - so stoesst auch Lapis an nichts.
        String rf = MachineGuiDraw.number(this.energy) + " RF";
        int left = CentrifugeMineralCategory.INPUT_X;
        int span = CentrifugeMineralCategory.OUTPUT_X - 6 - left;
        mc.fontRenderer.drawString(rf, left + (span - mc.fontRenderer.getStringWidth(rf)) / 2,
                CentrifugeMineralCategory.ENERGY_Y, TEXT);
        mc.fontRenderer.drawString(this.formula, (width - mc.fontRenderer.getStringWidth(this.formula)) / 2,
                CentrifugeMineralCategory.TEXT_Y, TEXT);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Ein Rahmen wie in Thermals Fenster, innen grau. */
    static void frame(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w - 1, y + 1, DARK);
        Gui.drawRect(x + w - 1, y, x + w, y + 1, GREY);
        Gui.drawRect(x, y + 1, x + 1, y + h - 1, DARK);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, GREY);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h - 1, LIGHT);
        Gui.drawRect(x, y + h - 1, x + 1, y + h, GREY);
        Gui.drawRect(x + 1, y + h - 1, x + w, y + h, LIGHT);
    }
}
