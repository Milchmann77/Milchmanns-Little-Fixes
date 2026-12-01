package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.block.BlockMatter;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.color.IBlockColor;
import net.minecraft.client.renderer.color.IItemColor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Faerbt die graue Vorlage der Materiebloecke in der Farbe ihrer Materie -
 * derselben wie bei Werkzeugen und Ruestungen (MatterTier).
 */
@SideOnly(Side.CLIENT)
public class MatterBlockColors implements IBlockColor, IItemColor {

    @Override
    public int colorMultiplier(IBlockState state, @Nullable IBlockAccess world, @Nullable BlockPos pos, int tintIndex) {
        return color(state.getBlock(), tintIndex);
    }

    @Override
    public int colorMultiplier(ItemStack stack, int tintIndex) {
        if (stack.getItem() instanceof ItemBlock) {
            return color(((ItemBlock) stack.getItem()).getBlock(), tintIndex);
        }
        return 0xFFFFFF;
    }

    private static int color(Block block, int tintIndex) {
        if (tintIndex == 0 && block instanceof BlockMatter) {
            return ((BlockMatter) block).getTier().color();
        }
        return 0xFFFFFF;
    }
}
