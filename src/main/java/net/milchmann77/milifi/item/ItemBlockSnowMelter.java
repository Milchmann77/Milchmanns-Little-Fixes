package net.milchmann77.milifi.item;

import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.block.BlockSnowMelter;
import net.minecraft.block.Block;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Schneeschmelzer als Gegenstand. Zeigt, wie viel Energie er mitbringt -
 * die hat er nur, wenn er mit dem Rollgabelschluessel abgebaut wurde (siehe
 * BlockSnowMelter).
 */
public class ItemBlockSnowMelter extends ItemBlock {

    public ItemBlockSnowMelter(Block block) {
        super(block);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        long energy = BlockSnowMelter.storedEnergy(stack);
        if (energy > 0) {
            tooltip.add(TextFormatting.GOLD + I18n.format(getUnlocalizedName() + ".energy", String.format("%,d", energy)));
        }
        tooltip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format(getUnlocalizedName() + ".redstone"));
        if (BlockSnowMelter.wrenchable()) {
            tooltip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + I18n.format(getUnlocalizedName() + ".wrench"));
        }
    }
}
