package net.milchmann77.milifi.client;

import ic2.core.block.personal.TileEntityTradeOMat;
import net.milchmann77.milifi.compat.ic2.ContainerTradeOMat;
import net.milchmann77.milifi.init.MilifiGuis;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Tausch-O-Mat auf dem Client: das Fenster (aus init/MilifiGuis) und wohin seine Pakete gehen - ins
 * offene Fenster, wenn es das richtige ist (compat/ic2/TradeOMatNetwork).
 */
@SideOnly(Side.CLIENT)
public final class TradeOMatClient {

    private TradeOMatClient() {
    }

    public static Object gui(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
        if (!(te instanceof TileEntityTradeOMat)) {
            return null;
        }
        return new GuiTradeOMat(new ContainerTradeOMat(player.inventory, (TileEntityTradeOMat) te,
                id == MilifiGuis.TRADE_OMAT_OWNER));
    }

    public static void state(int windowId, byte mode, long price, ItemStack goods, int stock, int room, int trades,
                             long till, long credit, long walletTotal, String walletOwner, String ownerName,
                             boolean changed) {
        ContainerTradeOMat c = open(windowId);
        if (c != null) {
            c.applyState(mode, price, goods, stock, room, trades, till, credit, walletTotal, walletOwner, ownerName,
                    changed);
        }
    }

    public static void status(int windowId, byte code, long amount, long pieces, String text) {
        ContainerTradeOMat c = open(windowId);
        if (c != null) {
            c.applyStatus(code, amount, pieces, text);
        }
    }

    private static ContainerTradeOMat open(int windowId) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player != null && player.openContainer instanceof ContainerTradeOMat
                && player.openContainer.windowId == windowId) {
            return (ContainerTradeOMat) player.openContainer;
        }
        return null;
    }
}
