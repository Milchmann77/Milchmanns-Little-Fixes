package net.milchmann77.milifi.chest;

import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.init.MilifiGuis;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Blei- und Wolframtruhe - der Block. Steht wie Minecrafts Truhe (etwas
 * schmaler als ein Block, dargestellt von client/RenderShieldedChest, mit Deckel),
 * oeffnet sich nicht, wenn ein fester Block darauf steht, und laesst beim Abbau
 * alles fallen, was darin liegt. Abschirmend wie ihr Metall
 * (util/RadiationShielding).
 */
public class BlockShieldedChest extends BlockContainer {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    protected static final AxisAlignedBB CHEST_AABB = new AxisAlignedBB(0.0625D, 0.0D, 0.0625D, 0.9375D, 0.875D, 0.9375D);

    public final ChestType type;

    public BlockShieldedChest(ChestType type) {
        super(Material.IRON);
        this.type = type;
        setHardness(type.hardness);
        setResistance(type.resistance);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", type.harvestLevel);
        setCreativeTab(CreativeTabs.DECORATIONS);
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, type.id));
        setUnlocalizedName(Milchmann77Constants.MODID + "." + type.id);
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
            float hitZ, int meta, EntityLivingBase placer) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (stack.hasDisplayName()) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityShieldedChest) {
                ((TileEntityShieldedChest) te).setCustomName(stack.getDisplayName());
            }
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
            EnumFacing side, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        BlockPos above = pos.up();
        if (world.getBlockState(above).doesSideBlockChestOpening(world, above, EnumFacing.DOWN)) {
            return true;   // wie bei Minecrafts Truhe: ein fester Block darauf haelt den Deckel zu
        }
        if (world.getTileEntity(pos) instanceof TileEntityShieldedChest) {
            player.openGui(Milchmann77Constants.MODID, MilifiGuis.SHIELDED_CHEST, world, pos.getX(), pos.getY(), pos.getZ());
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityShieldedChest) {
            IItemHandler items = ((TileEntityShieldedChest) te).items();
            for (int i = 0; i < items.getSlots(); i++) {
                ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack.copy());
                }
            }
            world.updateComparatorOutputLevel(pos, this);
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityShieldedChest
                ? ItemHandlerHelper.calcRedstoneFromInventory(((TileEntityShieldedChest) te).items()) : 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return TileEntityShieldedChest.create(type);
    }

    // ------------------------------------------------------------------
    // Form und Darstellung wie Minecrafts Truhe
    // ------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return CHEST_AABB;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    @SuppressWarnings("deprecation")
    @SideOnly(Side.CLIENT)
    public boolean hasCustomBreakingProgress(IBlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("milifi.shielded_chest.slots", type.size()));
        tooltip.add(TextFormatting.DARK_GREEN + I18n.format("milifi.shielded_chest.shielded"));
        if (type.resistance >= 1000.0F) {
            tooltip.add(TextFormatting.GRAY + I18n.format("milifi.shielded_chest.blastproof"));
        }
    }
}
