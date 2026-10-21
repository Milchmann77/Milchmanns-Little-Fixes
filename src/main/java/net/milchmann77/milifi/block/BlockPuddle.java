package net.milchmann77.milifi.block;

import java.util.Random;

import javax.annotation.Nullable;

import net.milchmann77.milifi.tileentity.TileEntityPuddle;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Pfuetze, die nach einem Missgeschick liegen bleibt.
 *
 * Bewusst ein flacher Deko-Block und keine Fluessigkeit: eine echte
 * Fluessigkeit wuerde sich ausbreiten und waere auf einem gemeinsamen Server
 * ein prima Werkzeug zum Aergern.
 *
 * Von Hand ist ihr nicht beizukommen - der Block ist unzerstoerbar gesetzt.
 * Weg geht sie mit Papier (siehe NeedsHandler), durch fliessendes Wasser, oder
 * im Kreativmodus, wo auch Grundgestein bricht.
 *
 * Die TileEntity haelt fest, wer sie hinterlassen hat.
 */
public class BlockPuddle extends Block {

    private static final AxisAlignedBB SHAPE =
            new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.03125D, 1.0D);

    public BlockPuddle() {
        super(Material.CIRCUITS);
        setBlockUnbreakable();
        setSoundType(SoundType.SLIME);
        setLightOpacity(0);
        setTickRandomly(false);
    }

    // ------------------------------------------------------------------
    // TileEntity
    // ------------------------------------------------------------------

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityPuddle();
    }

    // ------------------------------------------------------------------
    // Form
    // ------------------------------------------------------------------

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SHAPE;
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world,
                                                 BlockPos pos) {
        return NULL_AABB;   // man laeuft hindurch, nicht darueber
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    /** Wasser darf darueberlaufen und sie damit fortspuelen. */
    @Override
    public boolean isReplaceable(IBlockAccess world, BlockPos pos) {
        return true;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getBlockLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    // ------------------------------------------------------------------
    // Halt
    // ------------------------------------------------------------------

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        return super.canPlaceBlockAt(world, pos) && hasSupport(world, pos);
    }

    private static boolean hasSupport(World world, BlockPos pos) {
        // Die dreistellige Form steht seit jeher in Forges IBlockAccess -
        // der letzte Parameter ist die Antwort fuer ungeladene Chunks.
        return world.isSideSolid(pos.down(), EnumFacing.UP, false);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block,
                                BlockPos from) {
        if (!hasSupport(world, pos)) {
            world.setBlockToAir(pos);
        }
    }

    // ------------------------------------------------------------------
    // Nichts zum Mitnehmen
    // ------------------------------------------------------------------

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Nullable
    @Override
    public Item getItemDropped(IBlockState state, Random random, int fortune) {
        return null;
    }
}
