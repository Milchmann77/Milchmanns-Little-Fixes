package net.milchmann77.milifi.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;

public class ItemPlasticHoe extends ItemHoe{

	public ItemPlasticHoe(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
    }
	
	public EnumRarity getRarity(ItemStack stack)
    {
        return EnumRarity.RARE;
    }

	/** Hacken fragt Minecraft 1.12 nicht nach dem Werkstoff - siehe MilifiRepair. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.repairs(this.toolMaterial, repair) || super.getIsRepairable(toRepair, repair);
	}
}