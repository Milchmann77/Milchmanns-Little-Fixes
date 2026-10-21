package net.milchmann77.milifi.element;

import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Block oder Erz eines Elements als Gegenstand - Metadaten wie beim Block. */
public class ItemBlockElement extends ItemBlock implements IElementItem {

    private final BlockElement element;

    public ItemBlockElement(BlockElement block) {
        super(block);
        this.element = block;
        setHasSubtypes(true);
        setMaxDamage(0);
        setRegistryName(block.getRegistryName());
    }

    @Override
    public int getMetadata(int damage) {
        return damage & 15;
    }

    @Override
    public Element element(ItemStack stack) {
        return element.element(stack.getMetadata());
    }

    @Override
    public ElementForm form(ItemStack stack) {
        return element.form();
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getUnlocalizedName(stack) : block.getUnlocalizedName() + "." + e.key();
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getItemStackDisplayName(stack) : ElementNames.display(e, element.form());
    }
}
