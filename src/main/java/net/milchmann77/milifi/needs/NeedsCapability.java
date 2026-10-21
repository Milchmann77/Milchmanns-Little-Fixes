package net.milchmann77.milifi.needs;

import java.util.concurrent.Callable;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;

/**
 * Haengt die Notdurft als Capability an jeden Spieler.
 *
 * Eine Capability und nicht die schlichten Entity-Daten, weil die Werte den
 * Tod ueberleben sollen - das erledigt PlayerEvent.Clone im NeedsHandler - und
 * weil andere Mods so sauber drankommen.
 */
public final class NeedsCapability {

    public static final ResourceLocation KEY = new ResourceLocation("milifi", "needs");

    @CapabilityInject(INeeds.class)
    public static Capability<INeeds> NEEDS = null;

    private NeedsCapability() {
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(INeeds.class, new Storage(), new Factory());
    }

    /** Die Notdurft des Spielers, oder null wenn die Capability fehlt. */
    @Nullable
    public static INeeds get(EntityPlayer player) {
        if (NEEDS == null || player == null) {
            return null;
        }
        return player.getCapability(NEEDS, null);
    }

    // ------------------------------------------------------------------

    private static final class Factory implements Callable<INeeds> {
        @Override
        public INeeds call() {
            return new Needs();
        }
    }

    public static final class Storage implements Capability.IStorage<INeeds> {
        @Override
        public NBTBase writeNBT(Capability<INeeds> capability, INeeds instance, EnumFacing side) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("urine", instance.getUrine());
            tag.setInteger("feces", instance.getFeces());
            tag.setInteger("pendingUrine", instance.getPendingUrine());
            tag.setInteger("pendingFeces", instance.getPendingFeces());
            return tag;
        }

        @Override
        public void readNBT(Capability<INeeds> capability, INeeds instance, EnumFacing side,
                            NBTBase nbt) {
            if (nbt instanceof NBTTagCompound) {
                NBTTagCompound tag = (NBTTagCompound) nbt;
                // "amount" ist der alte Name aus der Fassung mit nur einer Blase.
                instance.setUrine(tag.hasKey("urine")
                        ? tag.getInteger("urine") : tag.getInteger("amount"));
                instance.setFeces(tag.getInteger("feces"));
                instance.addPendingUrine(tag.getInteger("pendingUrine"));
                instance.addPendingFeces(tag.getInteger("pendingFeces"));
            }
        }
    }

    /** Traeger fuer AttachCapabilitiesEvent. */
    public static final class Provider implements ICapabilitySerializable<NBTBase> {

        private final INeeds instance = new Needs();

        @Override
        public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == NEEDS;
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == NEEDS ? NEEDS.cast(this.instance) : null;
        }

        @Override
        public NBTBase serializeNBT() {
            return NEEDS.getStorage().writeNBT(NEEDS, this.instance, null);
        }

        @Override
        public void deserializeNBT(NBTBase nbt) {
            NEEDS.getStorage().readNBT(NEEDS, this.instance, null, nbt);
        }
    }
}
