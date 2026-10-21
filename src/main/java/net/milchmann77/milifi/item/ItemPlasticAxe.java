package net.milchmann77.milifi.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;

public class ItemPlasticAxe extends ItemAxe {

	public ItemPlasticAxe(ToolMaterial material) {
		super(material, 8.0F, -3.0F);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
	}
	
	public EnumRarity getRarity(ItemStack stack)
    {
        return EnumRarity.RARE;
    }
}