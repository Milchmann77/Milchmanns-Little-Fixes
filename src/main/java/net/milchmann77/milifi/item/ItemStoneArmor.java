package net.milchmann77.milifi.item;

import net.minecraft.item.ItemStack;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;

public class ItemStoneArmor extends ItemArmor {

	public ItemStoneArmor(ArmorMaterial materialIn, int renderIndexIn, EntityEquipmentSlot equipmentSlotIn) {
		super(materialIn, renderIndexIn, equipmentSlotIn);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.COMBAT);
	}

	/** Bruchstein jeder Sorte repariert sie - nicht nur der aus Minecraft. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.isOre(repair, "cobblestone") || super.getIsRepairable(toRepair, repair);
	}
}