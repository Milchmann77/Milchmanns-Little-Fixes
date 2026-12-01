package net.milchmann77.milifi.item;

import net.minecraftforge.oredict.OreDictionary;
import net.minecraft.item.ItemStack;
import java.util.Set;

import com.google.common.collect.Sets;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemTool;

public class ItemSnowShovel extends ItemTool
{
    private static final Set<Block> EFFECTIVE_ON = Sets.newHashSet(Blocks.SNOW, Blocks.SNOW_LAYER);

    public ItemSnowShovel(Item.ToolMaterial material)
    {
        super(1.5F, -3.0F, material, EFFECTIVE_ON);
    }

    public boolean canHarvestBlock(IBlockState blockIn)
    {
        Block block = blockIn.getBlock();

        if (block == Blocks.SNOW_LAYER)
        {
            return true;
        }
        else
        {
            return block == Blocks.SNOW;
        }
    }

    /** Die Schneeschaufel ist aus HDPE: HDPE-Pellets reparieren sie (siehe MilifiRepair). */
    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair)
    {
        ItemStack pellet = MilifiRepair.hdpePellet();
        if (!pellet.isEmpty() && OreDictionary.itemMatches(pellet, repair, false))
        {
            return true;
        }
        return super.getIsRepairable(toRepair, repair);
    }
}