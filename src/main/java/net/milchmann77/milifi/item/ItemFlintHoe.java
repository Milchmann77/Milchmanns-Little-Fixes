package net.milchmann77.milifi.item;

import net.minecraft.item.ItemStack;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemHoe;

public class ItemFlintHoe extends ItemHoe{

	public ItemFlintHoe(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
	}

	/** Hacken fragt Minecraft 1.12 nicht nach dem Werkstoff - siehe MilifiRepair. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.repairs(this.toolMaterial, repair) || super.getIsRepairable(toRepair, repair);
	}
}
