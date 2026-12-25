package net.milchmann77.milifi.init;

import net.milchmann77.milifi.accelerator.ContainerIonAccelerator;
import net.milchmann77.milifi.accelerator.TileEntityIonAccelerator;
import net.milchmann77.milifi.chest.ContainerShieldedChest;
import net.milchmann77.milifi.chest.TileEntityShieldedChest;
import net.milchmann77.milifi.client.GuiIonAccelerator;
import net.milchmann77.milifi.client.GuiShieldedChest;
import net.milchmann77.milifi.client.GuiWallet;
import net.milchmann77.milifi.item.ItemWallet;
import net.milchmann77.milifi.wallet.ContainerWallet;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.network.IGuiHandler;

/**
 * Die Fenster von milifi: die Geldboerse - x sagt, in welcher Hand sie liegt
 * (0 rechts, 1 links) - und an (x, y, z) der Schwerionenbeschleuniger, eine
 * Blei- oder Wolframtruhe, der Geldautomat oder der Tausch-O-Mat von IC2.
 *
 * Der Tausch-O-Mat laeuft ueber compat/ic2/TradeOMat und client/TradeOMatClient:
 * deren Klassen kennen IC2 und werden nur mit IC2 geladen.
 *
 * GuiWallet ist eine Client-Klasse. Sie steht nur in getClientGuiElement, und
 * das ruft FML ausschliesslich auf dem Client auf.
 */
public class MilifiGuis implements IGuiHandler {

    public static final int WALLET = 0;
    public static final int ION_ACCELERATOR = 1;
    public static final int SHIELDED_CHEST = 2;
    /** Der Geldautomat an (x, y, z) - siehe atm/ContainerAtm. */
    public static final int ATM = 3;
    /** Der Tausch-O-Mat von IC2 an (x, y, z), fuer seinen Besitzer - siehe compat/ic2/TradeOMat. */
    public static final int TRADE_OMAT_OWNER = 4;
    /** Der Tausch-O-Mat von IC2 an (x, y, z), fuer alle anderen. */
    public static final int TRADE_OMAT_CUSTOMER = 5;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        EnumHand hand = hand(x);
        if (id == WALLET && player.getHeldItem(hand).getItem() instanceof ItemWallet) {
            return new ContainerWallet(player.inventory, hand);
        }
        if (id == ION_ACCELERATOR) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof TileEntityIonAccelerator) {
                return new ContainerIonAccelerator(player.inventory, (TileEntityIonAccelerator) te);
            }
        }
        if (id == SHIELDED_CHEST) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof TileEntityShieldedChest) {
                return new ContainerShieldedChest(player.inventory, (TileEntityShieldedChest) te);
            }
        }
        if (id == ATM) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof net.milchmann77.milifi.atm.TileEntityAtm
                    && !((net.milchmann77.milifi.atm.TileEntityAtm) te).busyFor(player)) {
                return new net.milchmann77.milifi.atm.ContainerAtm(player.inventory,
                        (net.milchmann77.milifi.atm.TileEntityAtm) te);
            }
        }
        if ((id == TRADE_OMAT_OWNER || id == TRADE_OMAT_CUSTOMER) && Loader.isModLoaded("ic2")) {
            return net.milchmann77.milifi.compat.ic2.TradeOMat.serverGui(id, player, world, x, y, z);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        EnumHand hand = hand(x);
        if (id == WALLET && player.getHeldItem(hand).getItem() instanceof ItemWallet) {
            return new GuiWallet(new ContainerWallet(player.inventory, hand));
        }
        if (id == ION_ACCELERATOR) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof TileEntityIonAccelerator) {
                return new GuiIonAccelerator(player.inventory, (TileEntityIonAccelerator) te);
            }
        }
        if (id == SHIELDED_CHEST) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof TileEntityShieldedChest) {
                return new GuiShieldedChest(player.inventory, (TileEntityShieldedChest) te);
            }
        }
        if (id == ATM) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            if (te instanceof net.milchmann77.milifi.atm.TileEntityAtm) {
                return new net.milchmann77.milifi.client.GuiAtm(new net.milchmann77.milifi.atm.ContainerAtm(
                        player.inventory, (net.milchmann77.milifi.atm.TileEntityAtm) te));
            }
        }
        if ((id == TRADE_OMAT_OWNER || id == TRADE_OMAT_CUSTOMER) && Loader.isModLoaded("ic2")) {
            return net.milchmann77.milifi.client.TradeOMatClient.gui(id, player, world, x, y, z);
        }
        return null;
    }

    private static EnumHand hand(int x) {
        return x == 1 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
    }
}
