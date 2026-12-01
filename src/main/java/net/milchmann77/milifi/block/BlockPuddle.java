package net.milchmann77.milifi.block;

import java.util.Random;

import javax.annotation.Nullable;

import net.milchmann77.milifi.needs.PuddleGravity;
import net.milchmann77.milifi.tileentity.TileEntityPuddle;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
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
 * Auf die Pfuetze kommt nichts: kein Block an ihre Stelle und keiner auf sie
 * drauf (siehe PuddleGravity.onPlace), und kein Kolben schiebt etwas hinein.
 * Verliert sie den Halt, faellt sie wie Sand - siehe PuddleGravity.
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

    /**
     * Nicht ersetzbar: wer einen Block auf sie setzen will, soll sie nicht
     * einfach verschwinden lassen. Wasser spuelt sie trotzdem fort - fliessendes
     * Wasser fragt nur, ob das Material den Weg versperrt, und das tut eine
     * Pfuetze nicht.
     */
    @Override
    public boolean isReplaceable(IBlockAccess world, BlockPos pos) {
        return false;
    }

    /** Kolben schieben nichts in die Pfuetze und zerstoeren sie auch nicht. */
    @Override
    public EnumPushReaction getMobilityFlag(IBlockState state) {
        return EnumPushReaction.BLOCK;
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

    /** Liegt sie auf festem Boden? */
    public static boolean hasSupport(World world, BlockPos pos) {
        // Die dreistellige Form steht seit jeher in Forges IBlockAccess -
        // der letzte Parameter ist die Antwort fuer ungeladene Chunks.
        return world.isSideSolid(pos.down(), EnumFacing.UP, false);
    }

    // ------------------------------------------------------------------
    // Schwerkraft - wie Sand, siehe PuddleGravity
    // ------------------------------------------------------------------

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        world.scheduleUpdate(pos, this, tickRate(world));
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block,
                                BlockPos from) {
        world.scheduleUpdate(pos, this, tickRate(world));
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        if (!world.isRemote) {
            PuddleGravity.check(world, pos);
        }
    }

    /** Wie bei Sand: zwei Ticks bis zum Fallen. */
    @Override
    public int tickRate(World world) {
        return 2;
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
