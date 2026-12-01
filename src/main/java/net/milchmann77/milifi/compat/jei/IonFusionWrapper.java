package net.milchmann77.milifi.compat.jei;

import java.util.ArrayList;
import java.util.List;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.accelerator.IonFusion;
import net.milchmann77.milifi.client.MachineGuiDraw;
import net.milchmann77.milifi.element.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** Eine Kombination fuer JEI: A + B -> 2 Produkt, darunter Energie und Dauer. */
public class IonFusionWrapper implements IRecipeWrapper {

    final IonFusion.Fusion fusion;

    IonFusionWrapper(IonFusion.Fusion fusion) {
        this.fusion = fusion;
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        // Je Art nur, was es gibt - in der Reihenfolge A, B; so ordnet JEI sie den Feldern zu.
        List<List<ItemStack>> items = new ArrayList<List<ItemStack>>();
        List<FluidStack> fluids = new ArrayList<FluidStack>();
        for (Element e : new Element[] {fusion.a, fusion.b}) {
            if (ElementUnits.asFluid(e)) {
                Fluid fluid = ElementUnits.fluidOf(e);
                if (fluid != null) {
                    fluids.add(new FluidStack(fluid, ElementUnits.FLUID_UNIT));
                }
            } else {
                items.add(ElementUnits.items(e));
            }
        }
        if (!items.isEmpty()) {
            ingredients.setInputLists(VanillaTypes.ITEM, items);
        }
        if (!fluids.isEmpty()) {
            ingredients.setInputs(VanillaTypes.FLUID, fluids);
        }
        if (ElementUnits.asFluid(fusion.product)) {
            Fluid fluid = ElementUnits.fluidOf(fusion.product);
            if (fluid != null) {
                ingredients.setOutput(VanillaTypes.FLUID, new FluidStack(fluid, 2 * ElementUnits.FLUID_UNIT));
            }
        } else {
            ingredients.setOutput(VanillaTypes.ITEM, ElementUnits.item(fusion.product, 2));
        }
    }

    @Override
    public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) {
        String line = fusion.a.z + " + " + fusion.b.z + " = " + fusion.product.z;
        mc.fontRenderer.drawString(line, (width - mc.fontRenderer.getStringWidth(line)) / 2, 24, 0x606060);
        String cost = I18n.format("milifi.ion_accelerator.cost", MachineGuiDraw.number(fusion.energy),
                MachineGuiDraw.duration(fusion.ticks), MachineGuiDraw.number(fusion.perTick()));
        mc.fontRenderer.drawString(cost, (width - mc.fontRenderer.getStringWidth(cost)) / 2, 36, 0x404040);
    }
}
