package net.milchmann77.milifi.element;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;

/**
 * Barren oder Staub eines Elements. Ein Item fuer alle, die Metadaten sind die
 * Ordnungszahl: milifi:element_ingot mit 21 ist Scandium.
 */
public class ItemElement extends Item implements IElementItem {

    private final ElementForm form;

    public ItemElement(ElementForm form) {
        this.form = form;
        setHasSubtypes(true);
        setMaxDamage(0);
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, "element_" + form.prefix));
        setUnlocalizedName(Milchmann77Constants.MODID + ".element_" + form.prefix);
        setCreativeTab(ElementTab.TAB);
    }

    @Override
    public Element element(ItemStack stack) {
        Element e = Element.byZ(stack.getMetadata());
        return e != null && form.has(e) ? e : null;
    }

    @Override
    public ElementForm form(ItemStack stack) {
        return form;
    }

    public ElementForm form() {
        return form;
    }

    /** Im Reiter und in JEI nur die Elemente, die milifi hinzufuegt - und Staeube, die es sonst nicht gibt. */
    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab)) {
            return;
        }
        for (Element e : Element.values()) {
            if (form.has(e) && (Elements.isActive(e) || form == ElementForm.DUST && Elements.hasExtraDust(e))) {
                items.add(new ItemStack(this, 1, e.z));
            }
        }
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getUnlocalizedName(stack) : getUnlocalizedName() + "." + e.key();
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getItemStackDisplayName(stack) : ElementNames.display(e, form);
    }
}
