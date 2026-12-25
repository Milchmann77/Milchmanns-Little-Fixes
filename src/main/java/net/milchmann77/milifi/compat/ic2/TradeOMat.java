package net.milchmann77.milifi.compat.ic2;

import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.mojang.authlib.GameProfile;

import ic2.core.IC2;
import ic2.core.block.personal.TileEntityTradeOMat;
import ic2.core.util.StackUtil;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.init.MilifiGuis;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.wallet.WalletActions;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Der Tausch-O-Mat von IndustrialCraft 2 (englisch Trade-O-Mat) handelt mit Geld statt Ware gegen Ware -
 * "IC2 Trade-O-Mat: trade for money?". core/TradeOMatTransformer ruft aus IC2s Klasse open, ic2Trade und
 * drops auf; ein unendliches Lager schaltet der Transformer immer ab, auch ohne Geldhandel.
 *
 * Wer ihn aufstellt, dem gehoert er (onPlace). Hat er noch keinen Besitzer, wird es wie bei IC2, wer ihn
 * zuerst oeffnet. Anders als bei IC2 sind Operatoren hier nicht Besitzer: Preis und Ware stellt nur er ein.
 *
 * Der Besitzer legt die Ware fest - IC2s Platz "offer": was und wie viel je Handel -, den Preis und die
 * Richtung:
 *   Verkauf: der Kunde zahlt den Preis und bekommt die Ware aus den Kisten neben dem Automaten (wie bei IC2);
 *   Ankauf:  der Kunde gibt die Ware - sie kommt in die Kisten - und bekommt den Preis aus den Kisten.
 * Die Kasse sind die Muenzen in diesen Kisten (TradeOMatCash): Was Kunden zahlen, kommt dort hinein,
 * Wechselgeld und Erloes kommen von dort - der Automat gibt nur Muenzen heraus, die dort liegen. Preis und
 * Richtung stehen in getTileData() des Automaten (ForgeData, "MilifiTradeOMat"), dazu "Till": die alte Kasse
 * (bis zum 22.12.2026), ein Betrag ohne Muenzen. Was dort noch steht, bekommt der Besitzer beim naechsten
 * Oeffnen als Muenzen; wird der Automat vorher abgebaut, faellt es als Muenzen heraus (drops).
 *
 * Das Fenster: ContainerTradeOMat (Server und Client), client/GuiTradeOMat, die Pakete TradeOMatNetwork.
 */
public final class TradeOMat {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Der Automat verkauft: Geld rein, Ware raus. */
    public static final byte SELL = 0;
    /** Der Automat kauft an: Ware rein, Geld raus. */
    public static final byte BUY = 1;

    static final String TAG = "MilifiTradeOMat";
    static final String PRICE = "Price";
    static final String MODE = "Mode";
    static final String TILL = "Till";

    private TradeOMat() {
    }

    /** Handelt der Tausch-O-Mat mit Geld? Nur mit der Geldboerse - also mit den Muenzen von Thermal Foundation. */
    public static boolean active() {
        return Milchmann77ConfigHandler.ic2TradeOMatMoney && MilifiItems.hasWallet();
    }

    // ------------------------------------------------------------------
    // Aufrufe aus TileEntityTradeOMat (core/TradeOMatTransformer)
    // ------------------------------------------------------------------

    /**
     * Rechtsklick, bevor IC2 sein Fenster oeffnet: true, wenn milifis Fenster aufgeht (auf dem Client: wenn
     * es gleich aufgehen wird - das oeffnet der Server). Der Besitzer bekommt das Fenster zum Einstellen,
     * alle anderen das zum Handeln.
     */
    public static boolean open(TileEntity te, EntityPlayer player) {
        if (!(te instanceof TileEntityTradeOMat) || player == null || !active()) {
            return false;
        }
        World world = te.getWorld();
        if (world == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        try {
            boolean owner = claim((TileEntityTradeOMat) te, player);
            BlockPos pos = te.getPos();
            int id = owner ? MilifiGuis.TRADE_OMAT_OWNER : MilifiGuis.TRADE_OMAT_CUSTOMER;
            player.openGui(Milchmann77Constants.MODID, id, world, pos.getX(), pos.getY(), pos.getZ());
            return true;
        } catch (RuntimeException e) {
            LOG.error("Tausch-O-Mat: milifis Fenster liess sich nicht oeffnen - es kommt das von IC2.", e);
            return false;
        }
    }

    /** Am Anfang von trade(): Ware gegen Ware nach IC2 nur, wenn der Automat nicht mit Geld handelt. */
    public static boolean ic2Trade(TileEntity te) {
        return !active();
    }

    /** Was beim Abbauen herausfaellt (getAuxDrops): dazu, was in der alten Kasse noch steht, als Muenzen. */
    public static List<ItemStack> drops(List<ItemStack> list, TileEntity te) {
        try {
            long till = till(te);
            if (list != null && till > 0 && MilifiItems.hasWallet()) {
                long[] plan = TradeOMatMoney.coins(till, TradeOMatMoney.mintable());
                if (plan != null) {
                    list.addAll(WalletActions.stacks(plan));
                }
            }
        } catch (RuntimeException e) {
            LOG.error("Tausch-O-Mat: Die Kasse liess sich nicht als Muenzen auszahlen.", e);
        }
        return list;
    }

    // ------------------------------------------------------------------
    // Besitzer
    // ------------------------------------------------------------------

    /** Wer ihn aufstellt, dem gehoert er - IC2 selbst vergibt ihn erst beim ersten Zugriff. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.PlaceEvent event) {
        if (!active() || event.getWorld().isRemote || event.getPlayer() == null) {
            return;
        }
        TileEntity te = event.getWorld().getTileEntity(event.getPos());
        if (te instanceof TileEntityTradeOMat && ((TileEntityTradeOMat) te).getOwner() == null) {
            setOwner((TileEntityTradeOMat) te, event.getPlayer().getGameProfile());
        }
    }

    /** Ist player der Besitzer? Hat der Automat noch keinen, wird er es (wie bei IC2). Nur auf dem Server. */
    static boolean claim(TileEntityTradeOMat tom, EntityPlayer player) {
        GameProfile owner = tom.getOwner();
        if (owner == null) {
            setOwner(tom, player.getGameProfile());
            return true;
        }
        return same(owner, player.getGameProfile());
    }

    static void setOwner(TileEntityTradeOMat tom, GameProfile profile) {
        tom.setOwner(profile);
        tom.markDirty();
        IC2.network.get(true).updateTileEntityField(tom, "owner");
    }

    /** Derselbe Spieler: nach UUID, ohne UUID nach Namen - wie IC2, nur ohne Sonderrecht fuer Operatoren. */
    static boolean same(GameProfile a, GameProfile b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.getId() != null) {
            return a.getId().equals(b.getId());
        }
        return a.getName() != null && a.getName().equals(b.getName());
    }

    /** Der Name des Besitzers, "" ohne Besitzer. */
    static String ownerName(TileEntityTradeOMat tom) {
        GameProfile owner = tom.getOwner();
        return owner == null || owner.getName() == null ? "" : owner.getName();
    }

    // ------------------------------------------------------------------
    // Preis, Richtung, alte Kasse (ForgeData des Automaten)
    // ------------------------------------------------------------------

    private static NBTTagCompound data(TileEntity te) {
        return te.getTileData().getCompoundTag(TAG);
    }

    private static NBTTagCompound dataForWrite(TileEntity te) {
        NBTTagCompound forge = te.getTileData();
        if (!forge.hasKey(TAG, 10)) {
            forge.setTag(TAG, new NBTTagCompound());
        }
        return forge.getCompoundTag(TAG);
    }

    /** Der Preis in Cent, 0 ohne (oder mit kaputtem) Preis. */
    public static long price(TileEntity te) {
        long price = data(te).getLong(PRICE);
        return price > 0 && price <= TradeOMatMoney.MAX_PRICE ? price : 0;
    }

    static void setPrice(TileEntity te, long cents) {
        dataForWrite(te).setLong(PRICE, cents);
        te.markDirty();
    }

    public static byte mode(TileEntity te) {
        return data(te).getByte(MODE) == BUY ? BUY : SELL;
    }

    static void setMode(TileEntity te, byte mode) {
        dataForWrite(te).setByte(MODE, mode == BUY ? BUY : SELL);
        te.markDirty();
    }

    /** Was in der alten Kasse (ohne Muenzen) noch steht, in Cent - neu kommt dort nichts mehr hinein. */
    public static long till(TileEntity te) {
        return Math.max(0L, data(te).getLong(TILL));
    }

    static void setTill(TileEntity te, long cents) {
        dataForWrite(te).setLong(TILL, Math.max(0L, cents));
        te.markDirty();
    }

    /** Die Ware je Handel - IC2s Platz "offer"; leer, wenn keine eingelegt ist. */
    static ItemStack goods(TileEntityTradeOMat tom) {
        ItemStack stack = tom.offerSlot.get();
        return StackUtil.isEmpty(stack) ? ItemStack.EMPTY : stack;
    }

    // ------------------------------------------------------------------
    // Lager: die Kisten neben dem Automaten, wie bei IC2 (StackUtil)
    // ------------------------------------------------------------------

    /** Wie oft die Kisten daneben die Ware noch hergeben. */
    static int stock(TileEntityTradeOMat tom, ItemStack goods) {
        if (goods.isEmpty()) {
            return 0;
        }
        return StackUtil.fetch(tom, StackUtil.copyWithSize(goods, Integer.MAX_VALUE), true) / goods.getCount();
    }

    /** Wie oft die Kisten daneben die Ware noch aufnehmen. */
    static int room(TileEntityTradeOMat tom, ItemStack goods) {
        if (goods.isEmpty()) {
            return 0;
        }
        return StackUtil.distribute(tom, StackUtil.copyWithSize(goods, Integer.MAX_VALUE), true) / goods.getCount();
    }

    /** Ein Handel ist gelaufen: IC2s Zaehler, Lageranzeige und Geraeusch. */
    static void traded(TileEntityTradeOMat tom) {
        tom.totalTradeCount++;
        tom.updateStock();
        tom.markDirty();
        IC2.network.get(true).initiateTileEntityEvent(tom, 0, true);
    }

    // ------------------------------------------------------------------
    // Fenster (init/MilifiGuis)
    // ------------------------------------------------------------------

    /** Das Fenster auf dem Server - fuer den Besitzer nur, wenn er es wirklich ist. */
    public static Object serverGui(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
        if (!(te instanceof TileEntityTradeOMat)) {
            return null;
        }
        TileEntityTradeOMat tom = (TileEntityTradeOMat) te;
        boolean owner = id == MilifiGuis.TRADE_OMAT_OWNER;
        if (owner && !claim(tom, player)) {
            return null;
        }
        return new ContainerTradeOMat(player.inventory, tom, owner);
    }
}
