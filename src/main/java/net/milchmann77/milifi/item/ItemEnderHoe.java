package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milifi;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

public class ItemEnderHoe extends ItemHoe{

	public ItemEnderHoe(ToolMaterial material) {
		super(material);
		// TODO Auto-generated constructor stub
		setCreativeTab(CreativeTabs.TOOLS);
}
	
	@Override
	public void addInformation(ItemStack stack, World player, List list, ITooltipFlag b)
	{
		super.addInformation(stack, player, list, b);
		list.add("\u00a7b" + "\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line1") + Milchmann77ConfigHandler.cooldown + Milifi.localize(getUnlocalizedName() + ".tooltip.line2"));
		list.add("\u00a73" + "\u00a7o" + "Pitch Offset: " + Milchmann77ConfigHandler.pitchOffset);
		list.add("\u00a73" + "\u00a7o" + "Velocity: " + Milchmann77ConfigHandler.velocity);
		list.add("\u00a73" + "\u00a7o" + "Inaccuracy: " + Milchmann77ConfigHandler.inaccuracy);
		list.add("\u00a73" + "\u00a7o" + "Damage per use: " + Milchmann77ConfigHandler.enderDamage);
	}
	
	public EnumRarity func_77613_e(ItemStack stack)
    {
        return EnumRarity.RARE;
    }

	/**
     * Called when the equipped item is right clicked.
     */
    public ActionResult<ItemStack> func_77659_a(World worldIn, EntityPlayer playerIn, EnumHand handIn)
    {
        ItemStack itemstack = playerIn.getHeldItem(handIn);

        if (!playerIn.capabilities.isCreativeMode)
        {
            itemstack.damageItem(Milchmann77ConfigHandler.enderDamage, playerIn);
        }

        worldIn.playSound((EntityPlayer)null, playerIn.posX, playerIn.posY, playerIn.posZ, SoundEvents.ENTITY_ENDERPEARL_THROW, SoundCategory.NEUTRAL, 0.5F, 0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
        playerIn.getCooldownTracker().setCooldown(this, Milchmann77ConfigHandler.cooldown * 20);

        if (!worldIn.isRemote)
        {
            EntityEnderPearl entityenderpearl = new EntityEnderPearl(worldIn, playerIn);
            entityenderpearl.shoot(playerIn, playerIn.rotationPitch, playerIn.rotationYaw, Milchmann77ConfigHandler.pitchOffset, Milchmann77ConfigHandler.velocity, Milchmann77ConfigHandler.inaccuracy);
            worldIn.spawnEntity(entityenderpearl);
        }

        playerIn.addStat(StatList.getObjectUseStats(this));
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemstack);
    }

	/** Hacken fragt Minecraft 1.12 nicht nach dem Werkstoff - siehe MilifiRepair. */
	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		return MilifiRepair.repairs(this.toolMaterial, repair) || super.getIsRepairable(toRepair, repair);
	}
}
