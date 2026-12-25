package net.milchmann77.milifi.block;

import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.compat.ir.CatenaryGrid;
import net.milchmann77.milifi.tileentity.TileEntitySubstation;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Unterwerk (milifi:substation): unter einen Oberleitungsmast (oder ein Gleis mit Fahrdraht)
 * von Immersive Railroading gesetzt, speist es die ganze damit verbundene Oberleitung, siehe
 * tileentity/TileEntitySubstation und compat/ir/CatenaryGrid. Rechtsklick zeigt Fuellstand, das
 * gespeiste Netz und was es gerade abgibt; ein Komparator liest den Fuellstand.
 */
public class BlockSubstation extends Block {

    public BlockSubstation() {
        super(Material.IRON);
        setHardness(5.0F);
        setResistance(30.0F);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(CreativeTabs.TRANSPORTATION);
        setUnlocalizedName(Milchmann77Constants.MODID + ".substation");
        setRegistryName(Milchmann77Constants.MODID, "substation");
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntitySubstation();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        if (hand != EnumHand.MAIN_HAND) {
            return true;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntitySubstation) {
            TileEntitySubstation s = (TileEntitySubstation) tile;
            CatenaryGrid.Status grid = CatenaryGrid.status(world, pos);
            if (grid.attached) {
                player.sendStatusMessage(new TextComponentTranslation("milifi.substation.status",
                        format(s.getEnergy()), format(TileEntitySubstation.capacity()),
                        format(grid.pieces), Integer.valueOf(grid.feeders),
                        Integer.valueOf(s.getTrainsLastTick()), format(s.getDrawnLastTick())), false);
            } else {
                player.sendStatusMessage(new TextComponentTranslation("milifi.substation.status.none",
                        format(s.getEnergy()), format(TileEntitySubstation.capacity())), false);
            }
            if (TileEntitySubstation.chargeLimit() < TileEntitySubstation.capacity()) {
                player.sendStatusMessage(new TextComponentTranslation("milifi.substation.limit",
                        format(TileEntitySubstation.chargeLimit())), false);
            }
            if (s.getRecovered() > 0) {
                player.sendStatusMessage(new TextComponentTranslation("milifi.substation.recovered",
                        format(s.getRecovered())), false);
            }
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            CatenaryGrid.feederRemoved(world, pos);
        }
        super.breakBlock(world, pos, state);
    }

    /** 12345678 -> "12.345.678" (Tausenderpunkte, unabhaengig von der Sprache des Servers). */
    static String format(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                sb.append('.');
            }
            sb.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + sb;
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        return tile instanceof TileEntitySubstation ? ((TileEntitySubstation) tile).comparator() : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("tile.milifi.substation.tooltip.1"));
        tooltip.add(TextFormatting.GRAY + I18n.format("tile.milifi.substation.tooltip.2"));
        if (TileEntitySubstation.chargeLimit() < TileEntitySubstation.capacity()) {
            tooltip.add(TextFormatting.GRAY + I18n.format("tile.milifi.substation.tooltip.3",
                    format(TileEntitySubstation.capacity()), format(TileEntitySubstation.chargeLimit())));
        }
    }
}
