package net.milchmann77.milifi.chest;

import javax.annotation.Nullable;

import net.milchmann77.milifi.util.IRadiationShielded;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Das Innere der Blei- oder Wolframtruhe: so viele Plaetze, wie ChestType
 * sagt, fuer Trichter und Rohre von jeder Seite erreichbar. Der Deckel geht auf
 * und zu wie bei Minecrafts Truhe (wie viele hineinschauen, meldet ein
 * Block-Ereignis an die Clients).
 *
 * Strahlendes darin zaehlt nirgends als Quelle (IRadiationShielded).
 *
 * Eine Unterklasse je Art, damit Forge sie beim Laden ohne Weiteres anlegen kann.
 */
public abstract class TileEntityShieldedChest extends TileEntity implements ITickable, IRadiationShielded {

    private static final String ITEMS = "Items";
    private static final String NAME = "CustomName";

    private final ChestType type;
    private final ItemStackHandler items;
    @Nullable
    private String customName;

    /** Wie weit der Deckel offen ist, 0 bis 1 - fuer die Darstellung. */
    public float lidAngle;
    public float prevLidAngle;
    /** Wie viele gerade hineinschauen. */
    public int numPlayersUsing;
    private int ticksSinceSync;

    protected TileEntityShieldedChest(ChestType type) {
        this.type = type;
        this.items = new ItemStackHandler(type.size()) {
            @Override
            protected void onContentsChanged(int slot) {
                markDirty();
            }
        };
    }

    public ChestType type() {
        return type;
    }

    public IItemHandlerModifiable items() {
        return items;
    }

    public void setCustomName(@Nullable String name) {
        customName = name == null || name.isEmpty() ? null : name;
    }

    @Override
    public ITextComponent getDisplayName() {
        return customName != null ? new TextComponentString(customName)
                : new TextComponentTranslation("tile.milifi." + type.id + ".name");
    }

    // ------------------------------------------------------------------
    // Deckel
    // ------------------------------------------------------------------

    @Override
    public void update() {
        ticksSinceSync++;
        if (!world.isRemote && numPlayersUsing != 0 && (ticksSinceSync + pos.getX() + pos.getY() + pos.getZ()) % 200 == 0) {
            numPlayersUsing = countViewers();
        }
        prevLidAngle = lidAngle;
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        if (numPlayersUsing > 0 && lidAngle == 0.0F) {
            world.playSound(null, x, y, z, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.5F,
                    world.rand.nextFloat() * 0.1F + 0.8F);
        }
        if (numPlayersUsing == 0 && lidAngle > 0.0F || numPlayersUsing > 0 && lidAngle < 1.0F) {
            float before = lidAngle;
            lidAngle = numPlayersUsing > 0 ? lidAngle + 0.1F : lidAngle - 0.1F;
            if (lidAngle > 1.0F) {
                lidAngle = 1.0F;
            }
            if (lidAngle < 0.5F && before >= 0.5F) {
                world.playSound(null, x, y, z, SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.5F,
                        world.rand.nextFloat() * 0.1F + 0.8F);
            }
            if (lidAngle < 0.0F) {
                lidAngle = 0.0F;
            }
        }
    }

    /** Alle, die gerade das Fenster dieser Truhe offen haben. */
    private int countViewers() {
        int viewers = 0;
        AxisAlignedBB around = new AxisAlignedBB(pos).grow(5.0D);
        for (EntityPlayer player : world.getEntitiesWithinAABB(EntityPlayer.class, around)) {
            Container open = player.openContainer;
            if (open instanceof ContainerShieldedChest && ((ContainerShieldedChest) open).chest() == this) {
                viewers++;
            }
        }
        return viewers;
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        if (id == 1) {
            numPlayersUsing = type;
            return true;
        }
        return super.receiveClientEvent(id, type);
    }

    void open(EntityPlayer player) {
        if (player.isSpectator() || world == null) {
            return;
        }
        numPlayersUsing = Math.max(0, numPlayersUsing) + 1;
        changedViewers();
    }

    void close(EntityPlayer player) {
        if (player.isSpectator() || world == null) {
            return;
        }
        numPlayersUsing = Math.max(0, numPlayersUsing - 1);
        changedViewers();
    }

    private void changedViewers() {
        Block block = getBlockType();
        if (block instanceof BlockShieldedChest) {
            world.addBlockEvent(pos, block, 1, numPlayersUsing);
            world.notifyNeighborsOfStateChange(pos, block, false);
        }
    }

    // ------------------------------------------------------------------
    // Speichern, Zugriff von aussen
    // ------------------------------------------------------------------

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        NBTTagCompound stored = nbt.getCompoundTag(ITEMS);
        stored.setInteger("Size", type.size());
        items.deserializeNBT(stored);
        customName = nbt.hasKey(NAME, 8) ? nbt.getString(NAME) : null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setTag(ITEMS, items.serializeNBT());
        if (customName != null) {
            nbt.setString(NAME, customName);
        }
        return nbt;
    }

    @Override
    public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
    }

    @Override
    @Nullable
    public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(items);
        }
        return super.getCapability(capability, facing);
    }

    /** Drehen tauscht nur die Blickrichtung - die TileEntity bleibt dieselbe. */
    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    public boolean isUsableByPlayer(EntityPlayer player) {
        return world.getTileEntity(pos) == this
                && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    /** Die Bleitruhe. */
    public static class Lead extends TileEntityShieldedChest {
        public Lead() {
            super(ChestType.LEAD);
        }
    }

    /** Die Wolframtruhe. */
    public static class Tungsten extends TileEntityShieldedChest {
        public Tungsten() {
            super(ChestType.TUNGSTEN);
        }
    }

    public static TileEntityShieldedChest create(ChestType type) {
        return type == ChestType.TUNGSTEN ? new Tungsten() : new Lead();
    }
}
