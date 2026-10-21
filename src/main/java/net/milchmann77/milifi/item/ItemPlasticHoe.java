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
}