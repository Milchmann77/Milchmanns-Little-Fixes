package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milifi;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemBedrockHoe extends ItemHoe{

	public ItemBedrockHoe(ToolMaterial material) {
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
    }

	/** Hacken fragt Minecraft 1.12 nicht nach dem Werkstoff - siehe MilifiRepair. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.repairs(this.toolMaterial, repair) || super.getIsRepairable(toRepair, repair);
	}
}