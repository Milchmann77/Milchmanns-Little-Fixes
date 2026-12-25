package net.milchmann77.milifi.element;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Der Reiter mit den Elementen, die milifi hinzufuegt - nach Ordnungszahl. */
public final class ElementTab extends CreativeTabs {

    public static final ElementTab TAB = new ElementTab();

    private ElementTab() {
        super("milifi_elements");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ItemStack getTabIconItem() {
        for (Element e : Elements.active()) {
            if (e.hasIngot()) {
                return ElementContent.stack(e, ElementForm.INGOT, 1);
            }
        }
        return new ItemStack(Items.IRON_INGOT);
    }

    /** Je Element Erz, Barren, Staub, Block - Gase und Fluessigkeiten als Eimer. Von vorhandenen nur der Staub. */
    @Override
    @SideOnly(Side.CLIENT)
    public void displayAllRelevantItems(NonNullList<ItemStack> items) {
        for (Element e : Element.values()) {
            if (Elements.hasExtraDust(e)) {
                items.add(ElementContent.stack(e, ElementForm.DUST, 1));
            }
            if (!Elements.isActive(e)) {
                continue;
            }
            for (ElementForm form : ElementForm.values()) {
                if (form.has(e)) {
                    items.add(ElementContent.stack(e, form, 1));
                }
            }
            Fluid fluid = ElementFluids.fluid(e);
            if (fluid != null) {
                ItemStack bucket = FluidUtil.getFilledBucket(new FluidStack(fluid, 1000));
                if (!bucket.isEmpty()) {
                    items.add(bucket);
                }
            }
        }
    }
}
