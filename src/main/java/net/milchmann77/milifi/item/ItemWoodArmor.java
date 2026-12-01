package net.milchmann77.milifi.item;

import net.minecraft.item.ItemStack;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;

public class ItemWoodArmor extends ItemArmor {

	public ItemWoodArmor(ArmorMaterial materialIn, int renderIndexIn, EntityEquipmentSlot equipmentSlotIn) {
		super(materialIn, renderIndexIn, equipmentSlotIn);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.COMBAT);
	}

	/** Holzbretter jeder Sorte reparieren sie - nicht nur die aus Minecraft. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.isOre(repair, "plankWood") || super.getIsRepairable(toRepair, repair);
	}
}