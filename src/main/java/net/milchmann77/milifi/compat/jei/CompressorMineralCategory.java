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
 * Die JEI-Seite fuer Mineralien aus den Kompressoren von Galacticraft (compat/gc/MineralCompression) - wie die Seite
 * der Zentrifuge, nur andersherum: links die festen Elemente (zwei Spalten, bis drei Reihen), daneben die Gase in bis
 * zu zwei Tanks uebereinander, beides senkrecht in der Mitte, ein Pfeil, rechts das Mineral (alle Formen im Wechsel,
 * die erste ist die ohne Vorlage). Ganz unten die Formel. Rahmen zeichnet der Wrapper, nur fuer das, was das Rezept
 * braucht. Kennt Galacticraft nicht - das Symbol kommt von CompressorJei.
 */
public class CompressorMineralCategory implements IRecipeCategory<CompressorMineralWrapper> {

    public static final String UID = Milchmann77Constants.MODID + ".compressor_minerals";

    static final int WIDTH = 160;
    static final int HEIGHT = 66;
    /** Die Zeichnung (Elemente bis Mineral, 110 breit) steht in der Mitte. */
    static final int LEFT = (WIDTH - 110) / 2;
    static final int INPUT_X = LEFT;
    static final int INPUT_Y = 0;
    static final int TANK_X = LEFT + 40;
    static final int TANK_Y = 0;
    /** Rahmen eines Tanks; zwei uebereinander so hoch wie drei Plaetze. */
    static final int TANK_FRAME = 27;
    static final int ARROW_X = LEFT + 63;
    static final int ARROW_Y = 19;
    static final int OUTPUT_X = LEFT + 92;
    static final int OUTPUT_Y = 18;
    static final int TEXT_Y = 57;

    /** Der Pfeil des Ofens (24 x 17): leer im Hintergrund bei 79/34, voll bei 176/14. */
    static final ResourceLocation FURNACE = new ResourceLocation("minecraft", "textures/gui/container/furnace.png");

    private final IDrawable background;
    @Nullable
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawableAnimated arrowFull;

    CompressorMineralCategory(IGuiHelper gui, @Nullable ItemStack machine) {
        this.background = gui.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = machine == null || machine.isEmpty() ? null : gui.createDrawableIngredient(machine);
        this.arrow = gui.createDrawable(FURNACE, 79, 34, 24, 17);
        this.arrowFull = gui.drawableBuilder(FURNACE, 176, 14, 24, 17)
                .buildAnimated(200, IDrawableAnimated.StartDirection.LEFT, false);
    }

    /** Feste Zutat i von n (bis 6): zwei Spalten, eine einzelne in der Mitte. */
    static int inputX(int i, int n) {
        return n == 1 ? INPUT_X + 9 : INPUT_X + 18 * (i % 2);
    }

    /** So viele Reihen wie noetig, senkrecht in der Mitte der drei Reihen - eine Reihe auf Hoehe des Pfeils. */
    static int inputY(int i, int n) {
        int rows = (n + 1) / 2;
        return INPUT_Y + (54 - 18 * rows) / 2 + 18 * (i / 2);
    }

    /** Tank t von n: uebereinander, senkrecht in der Mitte. */
    static int tankY(int t, int n) {
        return TANK_Y + (54 - TANK_FRAME * n) / 2 + TANK_FRAME * t;
    }

    @Override
    public String getUid() {
        return UID;
    }

    @Override
    public String getTitle() {
        return I18n.format("milifi.jei.compressor_minerals");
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
    public void setRecipe(IRecipeLayout layout, CompressorMineralWrapper recipe, IIngredients ingredients) {
        IGuiItemStackGroup items = layout.getItemStacks();
        List<List<ItemStack>> solids = recipe.solids();
        for (int i = 0; i < solids.size(); i++) {
            items.init(i, true, inputX(i, solids.size()), inputY(i, solids.size()));
            items.set(i, solids.get(i));
        }
        int output = solids.size();
        items.init(output, false, OUTPUT_X, OUTPUT_Y);
        items.set(output, recipe.forms());
        if (recipe.forms().size() > 1) {
            items.addTooltipCallback((slot, input, stack, tooltip) -> {
                if (slot == output) {
                    tooltip.add(I18n.format("milifi.jei.compressor_minerals.template"));
                }
            });
        }
        IGuiFluidStackGroup fluids = layout.getFluidStacks();
        List<FluidStack> gases = recipe.fluids();
        int capacity = recipe.capacity();
        for (int t = 0; t < gases.size(); t++) {
            fluids.init(t, true, TANK_X + 1, tankY(t, gases.size()) + 1, 16, TANK_FRAME - 2, capacity, false, null);
            fluids.set(t, gases.get(t));
        }
        if (!gases.isEmpty()) {
            fluids.addTooltipCallback((slot, input, fluid, tooltip) ->
                    tooltip.add(I18n.format("milifi.jei.compressor_minerals.containers")));
        }
    }
}
