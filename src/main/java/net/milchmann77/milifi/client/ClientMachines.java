package net.milchmann77.milifi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Auf dem Client: der Stand vom Server ans offene Maschinenfenster (MachineNetwork.State). */
@SideOnly(Side.CLIENT)
public final class ClientMachines {

    /** Ein Fenster, das den Stand einer Maschine anzeigt. */
    public interface Screen {
        BlockPos machine();

        void receive(NBTTagCompound data);
    }

    private ClientMachines() {
    }

    public static void receive(BlockPos pos, NBTTagCompound data) {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen instanceof Screen && ((Screen) screen).machine().equals(pos)) {
            ((Screen) screen).receive(data);
        }
    }
}
