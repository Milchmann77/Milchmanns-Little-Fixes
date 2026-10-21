package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milifi;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemIridiumPickaxe extends ItemPickaxe {

	public ItemIridiumPickaxe(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
    }
	
	public EnumRarity getRarity(ItemStack stack)
    {
        return EnumRarity.RARE;
    }
	
	@Override
    public void addInformation(ItemStack stack, World player, List list, ITooltipFlag b) {
        // TODO Auto-generated method stub
		super.addInformation(stack, player, list, b);
        list.add("\u00a73" + "\u00a7o" + Milifi.localize("iridium.tool.line1"));        
    }

}