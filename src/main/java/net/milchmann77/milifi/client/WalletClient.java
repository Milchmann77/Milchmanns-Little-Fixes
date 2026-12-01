package net.milchmann77.milifi.client;

import net.milchmann77.milifi.wallet.ContainerWallet;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Wohin die Pakete der Geldboerse auf dem Client gehen: ins offene Fenster, wenn es das richtige ist. */
@SideOnly(Side.CLIENT)
public final class WalletClient {

    private WalletClient() {
    }

    public static void state(int windowId, long[] counts, String owner, boolean owns, boolean collects) {
        ContainerWallet wallet = open(windowId);
        if (wallet != null) {
            wallet.applyState(counts, owner, owns, collects);
        }
    }

    /** Geld ausgeworfen oder aufgesammelt - fuer die Anzeige ueber der XP-Leiste. */
    public static void money(long cents, boolean gained) {
        WalletHud.add(cents, gained);
    }

    public static void status(int windowId, byte status, long amount, long pieces) {
        ContainerWallet wallet = open(windowId);
        if (wallet != null) {
            wallet.applyStatus(status, amount, pieces);
        }
    }

    private static ContainerWallet open(int windowId) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player != null && player.openContainer instanceof ContainerWallet && player.openContainer.windowId == windowId) {
            return (ContainerWallet) player.openContainer;
        }
        return null;
    }
}
