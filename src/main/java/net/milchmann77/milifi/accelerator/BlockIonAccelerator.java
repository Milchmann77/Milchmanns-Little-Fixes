package net.milchmann77.milifi.accelerator;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import cofh.api.block.IDismantleable;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.client.GuiIonAccelerator;
import net.milchmann77.milifi.init.MilifiGuis;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;

/**
 * Der Schwerionenbeschleuniger als Block: schaut zum Spieler, der ihn
 * aufstellt, und oeffnet mit Rechtsklick sein Fenster. Abgebaut faellt heraus,
 * was in seinen Plaetzen liegt; was in den Tanks ist, geht verloren.
 *
 * Mit dem Rollgabelschluessel (Crescent Hammer) aus Thermal Foundation -
 * Schleichen + Rechtsklick, CoFHs IDismantleable wie beim Schneeschmelzer -
 * nimmt er dagegen Energie, Fluessigkeiten und Gase mit (NBT "Stored",
 * TileEntityIonAccelerator.storedContents) und bringt sie beim Aufstellen
 * wieder mit; die Gegenstaende aus den Plaetzen fallen heraus. Ohne CoFH Core
 * nimmt FML die Schnittstelle heraus (@Optional.Interface).
 */
@Optional.Interface(iface = "cofh.api.block.IDismantleable", modid = "cofhcore")
public class BlockIonAccelerator extends Block implements IDismantleable {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    /** Unter diesem Namen traegt der Gegenstand mit, was der Beschleuniger gespeichert hatte. */
    public static final String STORED_TAG = "Stored";

    public BlockIonAccelerator() {
        super(Material.IRON);
        setHardness(5.0F);
        setResistance(20.0F);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(CreativeTabs.REDSTONE);
        setUnlocalizedName(Milchmann77Constants.MODID + ".ion_accelerator");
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
        return new TileEntityIonAccelerator();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) {
            return false;
        }
        if (!world.isRemote && world.getTileEntity(pos) instanceof TileEntityIonAccelerator) {
            player.openGui(Milchmann77Constants.MODID, MilifiGuis.ION_ACCELERATOR, world, pos.getX(), pos.getY(),
                    pos.getZ());
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityIonAccelerator) {
            dropItems(world, pos, (TileEntityIonAccelerator) te);
        }
        super.breakBlock(world, pos, state);
    }

    /** Was in den Plaetzen liegt, faellt heraus - und ist dann nicht mehr drin. */
    static void dropItems(World world, BlockPos pos, TileEntityIonAccelerator te) {
        IItemHandler items = te.items();
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) {
                world.spawnEntity(new EntityItem(world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        stack.copy()));
                te.items().setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    // ------------------------------------------------------------------
    // Mitgenommenes beim Aufstellen
    // ------------------------------------------------------------------

    /** Was ein Beschleuniger als Gegenstand mitbringt - null, wenn nichts. */
    @Nullable
    public static NBTTagCompound stored(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(STORED_TAG, Constants.NBT.TAG_COMPOUND) ? tag.getCompoundTag(STORED_TAG) : null;
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (world.isRemote) {
            return;
        }
        TileEntity te = world.getTileEntity(pos);
        NBTTagCompound stored = stored(stack);
        if (te instanceof TileEntityIonAccelerator && stored != null) {
            ((TileEntityIonAccelerator) te).restoreContents(stored);
        }
    }

    // ------------------------------------------------------------------
    // Rollgabelschluessel (CoFH: IDismantleable)
    // ------------------------------------------------------------------

    /** Kann der Rollgabelschluessel ihn abbauen? Nur, wenn FML die Schnittstelle dringelassen hat. */
    public static boolean wrenchable() {
        for (Class<?> type : BlockIonAccelerator.class.getInterfaces()) {
            if ("cofh.api.block.IDismantleable".equals(type.getName())) {
                return true;
            }
        }
        return false;
    }

    /** Der Rollgabelschluessel fragt nur beim Schleichen - so bleibt es. */
    @Override
    public boolean canDismantle(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        return player != null && player.isSneaking();
    }

    /**
     * Baut ihn samt Energie, Fluessigkeiten und Gasen ab; die Gegenstaende
     * fallen heraus. Wie bei den Maschinen aus Thermal Expansion faellt der
     * Beschleuniger an Ort und Stelle heraus.
     */
    @Override
    public ArrayList<ItemStack> dismantleBlock(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                               boolean returnDrops) {
        ItemStack drop = new ItemStack(this);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityIonAccelerator) {
            TileEntityIonAccelerator accelerator = (TileEntityIonAccelerator) te;
            NBTTagCompound stored = accelerator.storedContents();
            if (stored != null) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setTag(STORED_TAG, stored);
                drop.setTagCompound(tag);
            }
            dropItems(world, pos, accelerator);
        }
        // setBlockToAir wirft nichts ab (breakBlock findet die Plaetze leer) - der Beschleuniger kommt nur von hier.
        world.setBlockToAir(pos);
        if (!returnDrops) {
            float spread = 0.3F;
            double x = pos.getX() + world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
            double y = pos.getY() + world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
            double z = pos.getZ() + world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
            EntityItem item = new EntityItem(world, x, y, z, drop.copy());
            item.setPickupDelay(10);
            world.spawnEntity(item);
        }
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(drop);
        return drops;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("tile.milifi.ion_accelerator.tooltip.line1"));
        tooltip.add(TextFormatting.GRAY + I18n.format("tile.milifi.ion_accelerator.tooltip.line2"));
        tooltip.add(TextFormatting.DARK_GRAY + I18n.format("tile.milifi.ion_accelerator.tooltip.line3"));
        tooltip.add(TextFormatting.DARK_GRAY + I18n.format(TileEntityIonAccelerator.IC2
                ? "tile.milifi.ion_accelerator.tooltip.energy_eu" : "tile.milifi.ion_accelerator.tooltip.energy"));
        NBTTagCompound stored = stored(stack);
        if (stored != null) {
            long energy = stored.getLong("Energy");
            if (energy > 0) {
                tooltip.add(TextFormatting.GOLD + I18n.format("tile.milifi.ion_accelerator.stored_energy",
                        String.format("%,d", energy)));
            }
            content(tooltip, "stored_a", stored, "TankA", "GasA");
            content(tooltip, "stored_b", stored, "TankB", "GasB");
            content(tooltip, "stored_out", stored, "TankOut", null);
        }
        if (wrenchable()) {
            tooltip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC
                    + I18n.format("tile.milifi.ion_accelerator.wrench"));
        }
    }

    /** "A: 4.000 mB Wasserstoff (Gas)" - eine Zeile je Tank, der etwas hat. */
    @SideOnly(Side.CLIENT)
    private static void content(List<String> tooltip, String key, NBTTagCompound stored, String tank,
                                @Nullable String gas) {
        String what = null;
        int amount = 0;
        if (stored.hasKey(tank, Constants.NBT.TAG_COMPOUND)) {
            FluidStack fluid = FluidStack.loadFluidStackFromNBT(stored.getCompoundTag(tank));
            if (fluid != null && fluid.amount > 0) {
                what = fluid.getLocalizedName();
                amount = fluid.amount;
            }
        }
        if (what == null && gas != null && stored.hasKey(gas, Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound g = stored.getCompoundTag(gas);
            if (g.getInteger("Amount") > 0) {
                what = I18n.format("milifi.machine.gas", GuiIonAccelerator.gasName(g.getString("Gas")));
                amount = g.getInteger("Amount");
            }
        }
        if (what != null) {
            tooltip.add(TextFormatting.GOLD + I18n.format("tile.milifi.ion_accelerator." + key,
                    String.format("%,d", amount), what));
        }
    }
}
