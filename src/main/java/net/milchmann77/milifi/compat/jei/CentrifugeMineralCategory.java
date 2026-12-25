package net.milchmann77.milifi.compat.jei;

import java.util.List;

import javax.annotation.Nullable;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IDrawableAnimated;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IRecipeCategory;
import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;

/**
 * Die JEI-Seite fuer Mineralien im Zentrifugalseparator (compat/te/CentrifugeMinerals): der Eingang, ein Pfeil, die
 * Ausgaben wie in der Maschine (zwei Spalten, drei Reihen: 1 bis 4 von Thermal, 5 und 6 von milifi) und rechts die
 * zwei Tanks uebereinander - oben Thermals mit dem Sauerstoff, unten milifis zweiter. Energie unter dem Pfeil, ganz
 * unten die Formel.
 * Rahmen zeichnet der Wrapper, nur fuer das, was das Rezept braucht. Kennt Thermal Expansion nicht - das Symbol kommt
 * von CentrifugeJei.
 */
public class CentrifugeMineralCategory implements IRecipeCategory<CentrifugeMineralWrapper> {

    public static final String UID = Milchmann77Constants.MODID + ".centrifuge_minerals";

    static final int WIDTH = 160;
    static final int HEIGHT = 66;
    /** Die Zeichnung (Eingang bis Tanks, 114 breit) steht in der Mitte. */
    static final int LEFT = (WIDTH - 114) / 2;
    static final int INPUT_X = LEFT;
    static final int INPUT_Y = 18;
    static final int ARROW_X = LEFT + 24;
    static final int ARROW_Y = 19;
    static final int OUTPUT_X = LEFT + 54;
    static final int OUTPUT_Y = 0;
    static final int TANK_X = LEFT + 96;
    static final int TANK_Y = 0;
    /** Rahmen eines Tanks; zwei uebereinander so hoch wie drei Plaetze. */
    static final int TANK_FRAME = 27;
    /** Energie unter Eingang und Pfeil, die Formel unter allem. */
    static final int ENERGY_Y = 40;
    static final int TEXT_Y = 57;

    /** Der Pfeil aus Thermals Fenster: leer bei 0/0, voll bei 24/0. */
    static final ResourceLocation ARROW =
            new ResourceLocation("cofh", "textures/gui/elements/progress_arrow_right.png");

    private final IDrawable background;
    @Nullable
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawableAnimated arrowFull;

    CentrifugeMineralCategory(IGuiHelper gui, @Nullable ItemStack machine) {
        this.background = gui.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = machine == null || machine.isEmpty() ? null : gui.createDrawableIngredient(machine);
        this.arrow = gui.drawableBuilder(ARROW, 0, 0, 24, 16).setTextureSize(64, 16).build();
        this.arrowFull = gui.drawableBuilder(ARROW, 24, 0, 24, 16).setTextureSize(64, 16)
                .buildAnimated(40, IDrawableAnimated.StartDirection.LEFT, false);
    }

    /** Ausgabe i (0 bis 5): zwei Spalten, drei Reihen, wie in der Maschine. */
    static int outputX(int i) {
        return OUTPUT_X + 18 * (i % 2);
    }

    static int outputY(int i) {
        return OUTPUT_Y + 18 * (i / 2);
    }

    /** Tank t: 0 oben (Thermals), 1 darunter (milifis). */
    static int tankY(int t) {
        return TANK_Y + TANK_FRAME * t;
    }

    @Override
    public String getUid() {
        return UID;
    }

    @Override
    public String getTitle() {
        return I18n.format("milifi.jei.centrifuge_minerals");
    }

    @Override
    public String getModName() {
        return "Milchmanns Little Fixes";
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Nullable
    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void drawExtras(Minecraft minecraft) {
        this.arrow.draw(minecraft, ARROW_X, ARROW_Y);
        this.arrowFull.draw(minecraft, ARROW_X, ARROW_Y);
    }

    @Override
    public void setRecipe(IRecipeLayout layout, CentrifugeMineralWrapper recipe, IIngredients ingredients) {
        IGuiItemStackGroup items = layout.getItemStacks();
        items.init(0, true, INPUT_X, INPUT_Y);
        items.set(0, recipe.inputs());
        List<ItemStack> outputs = recipe.outputs();
        for (int i = 0; i < outputs.size(); i++) {
            items.init(1 + i, false, outputX(i), outputY(i));
            items.set(1 + i, outputs.get(i));
        }
        // Jede Fluessigkeit in ihren Tank, auch wenn es nur die zweite gibt (Zinnober: Quecksilber unten).
        IGuiFluidStackGroup fluids = layout.getFluidStacks();
        int capacity = recipe.capacity();
        FluidStack[] tanks = {recipe.first(), recipe.second()};
        for (int t = 0; t < tanks.length; t++) {
            if (tanks[t] != null) {
                fluids.init(t, false, TANK_X + 1, tankY(t) + 1, 16, TANK_FRAME - 2, capacity, false, null);
                fluids.set(t, tanks[t]);
            }
        }
    }
}
