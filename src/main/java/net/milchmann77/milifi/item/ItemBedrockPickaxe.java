package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milifi;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemBedrockPickaxe extends ItemPickaxe {

	public ItemBedrockPickaxe(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
    }
	
	public EnumRarity getRarity(ItemStack stack)
    {
        return EnumRarity.EPIC;
    }
	
	@Override
	public void addInformation(ItemStack stack, World player, List list, ITooltipFlag b) {
        // TODO Auto-generated method stub
		super.addInformation(stack, player, list, b);
        list.add("\u00a75" + "\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line1") + "\u00a79" + "\u00a7o" + "M0nkeyK1n9" + "\u00a75" + "\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line2"));
        list.add("\u00a75" + "\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line3") + 9000000 / Milifi.BEDROCK_EFFICIENCY + Milifi.localize(getUnlocalizedName() + ".tooltip.line4"));
        list.add("\u00a75" + "\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line5") + 150000 / Milifi.BEDROCK_EFFICIENCY + Milifi.localize(getUnlocalizedName() + ".tooltip.line6"));
    }

}