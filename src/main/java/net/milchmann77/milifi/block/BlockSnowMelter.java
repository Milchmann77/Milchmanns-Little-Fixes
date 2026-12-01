package net.milchmann77.milifi.block;

import com.mojang.authlib.GameProfile;

import java.util.ArrayList;

import cofh.api.block.IDismantleable;
import net.milchmann77.milifi.tileentity.TileEntitySnowMelter;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.Optional;

import javax.annotation.Nullable;

/**
 * Der Schneeschmelzer als Block.
 *
 * Abbauen kostet die gespeicherte Energie - mit einer Ausnahme: Schleichen +
 * Rechtsklick mit dem Rollgabelschluessel (Crescent Hammer) aus Thermal
 * Foundation. Der fragt bei CoFH-Bloecken ueber IDismantleable an; dann
 * kommt der Schmelzer als Gegenstand mit seiner Energie heraus (NBT
 * "Energy") und bringt sie beim Aufstellen wieder mit. Mit Spitzhacke,
 * Explosion und allem anderen faellt er leer heraus wie bisher.
 *
 * Ohne CoFH Core nimmt FML die Schnittstelle wieder heraus
 * (@Optional.Interface) - die beiden Methoden bleiben dann ungenutzt.
 */
@Optional.Interface(iface = "cofh.api.block.IDismantleable", modid = "cofhcore")
public class BlockSnowMelter extends Block implements IDismantleable {

    /** Unter diesem Namen traegt der Gegenstand die mitgenommene Energie. */
    public static final String ENERGY_TAG = "Energy";

    /**
     * true, solange der Schmelzer heizt. Steuert die Textur ueber die
     * blockstates-Datei und den Lichtwert.
     */
    public static final PropertyBool LIT = PropertyBool.create("lit");

    /** Lichtstaerke im Heizbetrieb. Auf 0 setzen, wenn er kein Licht abgeben soll. */
    private static final int LIT_LIGHT_LEVEL = 13;

    public BlockSnowMelter() {
        super(Material.IRON);
        setHardness(3.5f);
        setResistance(10.0f);
        setUnlocalizedName("snow_melter");
        setDefaultState(blockState.getBaseState().withProperty(LIT, Boolean.FALSE));
    }

    // -------------------------
    // Blockzustand
    // -------------------------

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, LIT);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(LIT, Boolean.valueOf((meta & 1) != 0));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(LIT).booleanValue() ? 1 : 0;
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.getValue(LIT).booleanValue() ? LIT_LIGHT_LEVEL : 0;
    }

    // -------------------------
    // TileEntity
    // -------------------------

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntitySnowMelter();
    }

    // -------------------------
    // Energie mitnehmen
    // -------------------------

    /** Die Energie, die ein Schmelzer als Gegenstand mitbringt - 0, wenn keine. */
    public static long storedEnergy(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(ENERGY_TAG, Constants.NBT.TAG_ANY_NUMERIC)) {
            return 0L;
        }
        return Math.max(0L, tag.getLong(ENERGY_TAG));
    }

    /** Ein Schmelzer als Gegenstand, mit so viel Energie - ohne NBT, wenn sie 0 ist. */
    public ItemStack withEnergy(long energy) {
        ItemStack stack = new ItemStack(this);
        if (energy > 0) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong(ENERGY_TAG, energy);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /**
     * Aufgestellt: die mitgebrachte Energie kommt in den neuen Schmelzer, und
     * wer ihn aufgestellt hat, dessen Rechte gelten fuer ihn.
     */
    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntitySnowMelter)) {
            return;
        }
        TileEntitySnowMelter melter = (TileEntitySnowMelter) tile;
        long energy = storedEnergy(stack);
        if (energy > 0) {
            melter.setEnergyStored(energy);
        }
        if (placer instanceof EntityPlayer) {
            GameProfile profile = ((EntityPlayer) placer).getGameProfile();
            if (profile != null && profile.getId() != null) {
                melter.setOwner(profile.getId(), profile.getName());
            }
        }
    }

    // -------------------------
    // Rollgabelschluessel (CoFH: IDismantleable)
    // -------------------------

    /**
     * Kann der Rollgabelschluessel ihn abbauen? Nur, wenn FML die Schnittstelle
     * dringelassen hat - also CoFH Core geladen ist.
     */
    public static boolean wrenchable() {
        for (Class<?> type : BlockSnowMelter.class.getInterfaces()) {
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
     * Baut den Schmelzer samt Energie ab. Wie bei den Maschinen aus Thermal
     * Expansion faellt der Gegenstand an Ort und Stelle heraus.
     */
    @Override
    public ArrayList<ItemStack> dismantleBlock(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                               boolean returnDrops) {
        long energy = 0L;
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntitySnowMelter) {
            energy = ((TileEntitySnowMelter) tile).getEnergyStored();
        }
        ItemStack drop = withEnergy(energy);
        // setBlockToAir wirft nichts ab - der Gegenstand kommt nur von hier.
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
}
