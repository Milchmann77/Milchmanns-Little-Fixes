package net.milchmann77.milifi.element;

import net.minecraft.item.ItemStack;

/** Ein Gegenstand von milifi, der ein Element in einer Form ist. */
public interface IElementItem {

    /** Das Element, null bei Metadaten, die zu keinem gehoeren. */
    Element element(ItemStack stack);

    ElementForm form(ItemStack stack);
}
