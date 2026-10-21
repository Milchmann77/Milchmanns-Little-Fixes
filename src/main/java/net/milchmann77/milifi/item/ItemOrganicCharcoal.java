package net.milchmann77.milifi.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class ItemOrganicCharcoal extends Item {

	@Override
	public int getItemBurnTime(ItemStack itemStack)
	{
		return 400;
	}
}
