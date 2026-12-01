package net.milchmann77.milifi.atm;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.init.MilifiGuis;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

/**
 * Der Geldautomat als Block: schaut zum Spieler, der ihn aufstellt, und
 * oeffnet mit Rechtsklick das Konto dessen, der davorsteht. Steht schon einer
 * davor, bekommt der naechste nur die Meldung, wer gerade dran ist.
 */
public class BlockAtm extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    public BlockAtm() {
        super(Material.IRON);
        setHardness(5.0F);
        setResistance(30.0F);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(CreativeTabs.DECORATIONS);
        setUnlocalizedName(Milchmann77Constants.MODID + ".atm");
        // Nicht "atm": So heisst schon die Muenze ATM aus coins.txt (milifi:atm), und bei zwei
        // Items mit demselben Namen bricht Forge den Start ab. Mit Unterstrich kann keine Muenze
        // so heissen - ein Kuerzel hat nur A-Z und 0-9 (siehe MilifiCoins.checkFree).
        setRegistryName(Milchmann77Constants.MODID, "cash_machine");
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex();
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rotation) {
        return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) {
        return state.withRotation(mirror.toRotation(state.getValue(FACING)));
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
                                            float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityAtm();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) {
            return false;
        }
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityAtm) {
                TileEntityAtm atm = (TileEntityAtm) te;
                if (atm.busyFor(player)) {
                    player.sendStatusMessage(new TextComponentTranslation("milifi.atm.busy", atm.userName()), true);
                } else {
                    player.openGui(Milchmann77Constants.MODID, MilifiGuis.ATM, world, pos.getX(), pos.getY(), pos.getZ());
                }
            }
        }
        return true;
    }
}
