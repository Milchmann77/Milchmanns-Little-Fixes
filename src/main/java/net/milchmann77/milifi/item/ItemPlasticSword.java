package net.milchmann77.milifi.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;

public class ItemPlasticSword extends ItemSword {

	public ItemPlasticSword(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.COMBAT);
	}
	
	public EnumRarity getRarity(ItemStack stack)
    {
        return EnumRarity.RARE;
    }
}
