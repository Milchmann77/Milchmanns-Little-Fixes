package net.milchmann77.milifi.compat.ic2;

import java.util.Arrays;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ic2.core.block.personal.TileEntityTradeOMat;
import ic2.core.slot.SlotInvSlot;
import ic2.core.util.StackUtil;
import net.milchmann77.milifi.item.ItemWallet;
import net.milchmann77.milifi.wallet.WalletActions;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletData;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Das Fenster des Tausch-O-Maten (compat/ic2/TradeOMat), in zwei Fassungen:
 *
 * Besitzer: die Ware je Handel (IC2s Platz "offer"), Richtung und Preis (die Knoepfe kommen als Pakete,
 * TradeOMatNetwork), das Geld in den Kisten daneben (die Kasse, TradeOMatCash) mit einem Einwurf, der Muenzen
 * dort hineinlegt, und "Kasse leeren", das sie herausholt.
 *
 * Kunde: ein Einwurf fuer Muenzen, ein Platz fuer die Geldboerse und einer fuer die Ware - beim Verkauf kommt
 * sie dort heraus, beim Ankauf legt er sie dort hinein. Eingeworfene Muenzen bleiben als Muenzen liegen
 * (escrow) und sind sein Guthaben; gekauft wird davon, solange es reicht, jedes Mal ein Handel je Tick wie
 * bei IC2. Die Geldboerse zahlt je Einlegen genau einmal - der Preis wird abgezogen, wenn genug drin ist;
 * beim Ankauf kommt der Erloes in sie hinein (sonst ins Guthaben). "Geld zurueck" und das Schliessen geben
 * Guthaben und Geldboerse zurueck, beim Schliessen auch die Ware - ins Inventar, was nicht passt, faellt vor
 * die Fuesse.
 *
 * Geld bewegt sich nur als Muenzen, die es gibt (TradeOMatMoney.exchange): Was der Kunde zahlt, kommt in die
 * Kisten; Wechselgeld und Erloes kommen aus den Muenzen, die dort liegen - fehlen passende, ruht der Handel.
 *
 * Der Kunde handelt zu dem Angebot, das beim Oeffnen galt. Aendert der Besitzer es, waehrend er Geld oder Ware
 * eingelegt hat, ruht der Handel, bis er das Fenster neu oeffnet - so kauft niemand zu einem Preis, den er
 * nicht gesehen hat.
 *
 * Nimmt der Server Muenzen aus einem Platz, ohne dass der Client es vorhersieht (Shift-Klick in den Einwurf,
 * Einwurf im naechsten Tick geleert), bekommt der Client danach das ganze Fenster neu (resync) - sonst blieben
 * dort Muenzen stehen, die es nicht mehr gibt.
 */
public class ContainerTradeOMat extends Container {

    private static final Logger LOG = LogManager.getLogger("milifi");

    // Aufteilung, die das GUI mitbenutzt (Positionen der Gegenstaende; der Rahmen liegt 1 Pixel davor).
    public static final int WIDTH = 200;
    public static final int INV_X = (WIDTH - 9 * 18) / 2;
    /** Kunde: Einwurf, Geldboerse und Ware in einer Reihe. */
    public static final int COIN_X = 8;
    public static final int WALLET_X = 26;
    public static final int MONEY_Y = 65;
    public static final int WARE_X = 176;
    public static final int CUSTOMER_INV_TOP = 132;
    /** Besitzer: die Ware je Handel und der Einwurf fuer die Kasse. */
    public static final int GOODS_X = 8;
    public static final int GOODS_Y = 43;
    public static final int DEPOSIT_X = 8;
    public static final int DEPOSIT_Y = 114;
    public static final int OWNER_INV_TOP = 159;

    // Plaetze im Fenster (vor dem Inventar)
    static final int COIN = 0;
    static final int WALLET = 1;
    static final int WARE = 2;
    static final int OWNER_GOODS = 0;
    static final int OWNER_DEPOSIT = 1;

    // Aktionen vom Client
    public static final byte SET_PRICE = 0;
    public static final byte SET_MODE = 1;
    public static final byte WITHDRAW = 2;
    public static final byte MONEY_BACK = 3;

    // Meldungen an den Client
    public static final byte NONE = 0;
    public static final byte PRICE_SET = 1;
    public static final byte INVALID = 2;
    public static final byte MODE_SELL = 3;
    public static final byte MODE_BUY = 4;
    public static final byte WITHDRAWN = 5;
    public static final byte WITHDRAWN_PART = 6;
    public static final byte TILL_EMPTY = 7;
    public static final byte DEPOSITED = 8;
    public static final byte BOUGHT = 9;
    public static final byte SOLD = 10;
    public static final byte MONEY_BACK_DONE = 11;
    public static final byte NOTHING_BACK = 12;
    public static final byte WALLET_FOREIGN = 13;
    public static final byte WALLET_SHORT = 14;
    public static final byte WALLET_PAID = 15;
    public static final byte SOLD_OUT = 16;
    public static final byte OUTPUT_FULL = 17;
    public static final byte TILL_SHORT = 18;
    public static final byte NO_SPACE = 19;
    public static final byte CHANGED = 20;
    public static final byte LEGACY = 21;
    public static final byte NO_CHANGE = 22;
    public static final byte NO_ROOM_MONEY = 23;
    public static final byte LEGACY_TILL = 24;

    /** So oft (Ticks) zaehlt der Server nach, wie viel Platz und Geld die Kisten fuer den Ankauf haben. */
    static final int ROOM_TICKS = 20;

    public final TileEntityTradeOMat tom;
    public final boolean owner;
    final EntityPlayer player;
    final InventoryBasic local = new InventoryBasic("milifi.tradeomat", false, 3);

    // --- Was das Fenster zeigt: beim Kunden das Angebot beim Oeffnen, beim Besitzer das aktuelle.
    //     Auf dem Server gesetzt, auf dem Client aus dem letzten Paket (applyState).
    public byte mode = TradeOMat.SELL;
    public long price;
    public ItemStack goods = ItemStack.EMPTY;
    /** Wie oft die Kisten die Ware noch hergeben (IC2s "stock"). */
    public int stock;
    /** Wie oft die Kisten angekaufte Ware noch aufnehmen. */
    public int room;
    public int trades;
    /** Besitzer: das Geld in den Kisten daneben (und was von der alten Kasse noch aussteht). */
    public long till;
    /** Kunde: das Guthaben - eingeworfene Muenzen und Erloese. */
    public long credit;
    /** Kunde: was in der eingelegten Geldboerse ist; -1 ohne Geldboerse, -2 fremde Geldboerse. */
    public long walletTotal = -1L;
    public String walletOwner = "";
    public String ownerName = "";
    /** Kunde: Der Besitzer hat das Angebot geaendert - der Handel ruht. */
    public boolean changed;

    // --- Nur Client: die letzte Meldung
    public byte status = NONE;
    public long statusAmount;
    public long statusPieces;
    public String statusText = "";
    public long statusTime;
    /** Zaehlt jeden Stand vom Server mit. */
    public int stateVersion;

    // --- Nur Server
    /** Kunde: die eingeworfenen Muenzen und Erloese, je Sorte - sein Guthaben. */
    final long[] escrow = new long[WalletCoin.COUNT];
    private UUID walletId;
    private boolean walletPaid;
    private byte lastNotice = NONE;
    private long sessionSum;
    private long sessionCount;
    private byte sessionKind = NONE;
    private int roomTicks;
    /** Was die Kisten an Geld haben, alle ROOM_TICKS gezaehlt. */
    private long cash;
    private boolean legacyDone;
    private boolean sent;
    private String lastState = "";
    /** Der Client muss das ganze Fenster neu bekommen. */
    private boolean resync;
    /** Woran der letzte Handel am Geld scheiterte - bleibt alles gleich, wird nicht jeden Tick neu gerechnet. */
    private String failed = "";

    public ContainerTradeOMat(InventoryPlayer inventory, TileEntityTradeOMat tom, boolean owner) {
        this.tom = tom;
        this.owner = owner;
        this.player = inventory.player;
        int invTop;
        if (owner) {
            addSlotToContainer(new SlotInvSlot(tom.offerSlot, 0, GOODS_X, GOODS_Y));
            addSlotToContainer(new CoinSlot(local, 0, DEPOSIT_X, DEPOSIT_Y));
            invTop = OWNER_INV_TOP;
        } else {
            addSlotToContainer(new CoinSlot(local, COIN, COIN_X, MONEY_Y));
            addSlotToContainer(new WalletSlot(local, WALLET, WALLET_X, MONEY_Y));
            addSlotToContainer(new WareSlot(local, WARE, WARE_X, MONEY_Y));
            invTop = CUSTOMER_INV_TOP;
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inventory, 9 + row * 9 + col, INV_X + 1 + col * 18, invTop + 1 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, INV_X + 1 + col * 18, invTop + 59));
        }
        if (!player.world.isRemote) {
            ownerName = TradeOMat.ownerName(tom);
            snapshot();
            tom.updateStock();
        }
    }

    public static int height(boolean owner) {
        return (owner ? OWNER_INV_TOP : CUSTOMER_INV_TOP) + 58 + 18 + 7;
    }

    /** Wie viele Plaetze des Automaten vor dem Inventar liegen. */
    int own() {
        return owner ? 2 : 3;
    }

    // ------------------------------------------------------------------
    // Plaetze
    // ------------------------------------------------------------------

    /** Einwurf: nur Muenzen - der Server nimmt sie gleich ins Guthaben bzw. in die Kasse. */
    static final class CoinSlot extends Slot {
        CoinSlot(InventoryBasic inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return WalletCoin.of(stack) != null;
        }
    }

    /** Die Geldboerse: nur eine. */
    static final class WalletSlot extends Slot {
        WalletSlot(InventoryBasic inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return stack.getItem() instanceof ItemWallet;
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    /** Die Ware: beim Verkauf kommt sie heraus, beim Ankauf nimmt er nur die Ware des Angebots. */
    final class WareSlot extends Slot {
        WareSlot(InventoryBasic inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return mode == TradeOMat.BUY && accepts(stack);
        }
    }

    /** Ist das die Ware des Angebots? Genau dieselbe: Item, Schaden, NBT. */
    boolean accepts(ItemStack stack) {
        return !goods.isEmpty() && !stack.isEmpty() && ItemHandlerHelper.canItemStacksStack(goods, stack);
    }

    // ------------------------------------------------------------------
    // Allgemein
    // ------------------------------------------------------------------

    @Override
    public boolean canInteractWith(EntityPlayer who) {
        World world = tom.getWorld();
        if (tom.isInvalid() || world == null || world.getTileEntity(tom.getPos()) != tom) {
            return false;
        }
        return who.getDistanceSq(tom.getPos().getX() + 0.5D, tom.getPos().getY() + 0.5D,
                tom.getPos().getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void detectAndSendChanges() {
        if (player instanceof EntityPlayerMP && !player.world.isRemote) {
            try {
                if (owner) {
                    ownerTick((EntityPlayerMP) player);
                } else {
                    customerTick((EntityPlayerMP) player);
                }
            } catch (RuntimeException e) {
                LOG.error("Tausch-O-Mat bei {}: Fehler im Handel.", tom.getPos(), e);
            }
        }
        super.detectAndSendChanges();
        if (player instanceof EntityPlayerMP) {
            if (resync) {
                // Beim Klick vertraut der Server sonst der Vorhersage des Clients und schickt die Plaetze nicht.
                resync = false;
                ((EntityPlayerMP) player).sendContainerToPlayer(this);
            }
            sendState((EntityPlayerMP) player);
        }
    }

    /**
     * Shift-Klick: Muenzen gleich ins Guthaben (Kunde) bzw. in die Kisten daneben (Besitzer), sonst auf ihren
     * Platz. Was der Server mit den Muenzen macht, sieht der Client nicht voraus - er bekommt das Fenster neu.
     */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer who, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        int own = own();
        if (index >= own && WalletCoin.of(stack) != null) {
            if (who instanceof EntityPlayerMP) {
                insertCoins((EntityPlayerMP) who, stack);
                slot.putStack(stack.isEmpty() ? ItemStack.EMPTY : stack);
                slot.onSlotChanged();
            }
            return ItemStack.EMPTY;
        }
        ItemStack before = stack.copy();
        boolean moved;
        if (index < own) {
            moved = mergeItemStack(stack, own, inventorySlots.size(), true);
        } else if (owner) {
            moved = !inventorySlots.get(OWNER_GOODS).getHasStack()
                    && mergeItemStack(stack, OWNER_GOODS, OWNER_GOODS + 1, false);
        } else if (stack.getItem() instanceof ItemWallet) {
            moved = mergeItemStack(stack, WALLET, WALLET + 1, false);
        } else {
            moved = mode == TradeOMat.BUY && accepts(stack) && mergeItemStack(stack, WARE, WARE + 1, false);
        }
        if (!moved && index >= own) {
            int hotbar = own + 27;   // wie ueberall: zwischen Inventar und Schnellleiste
            moved = index < hotbar ? mergeItemStack(stack, hotbar, hotbar + 9, false)
                    : mergeItemStack(stack, own, hotbar, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return before;
    }

    /**
     * Muenzen hinein: beim Kunden alle ins Guthaben, beim Besitzer in die Kisten daneben, so viele dort Platz
     * haben. Was hineinkam, fehlt danach im Stapel.
     */
    private void insertCoins(EntityPlayerMP who, ItemStack stack) {
        WalletCoin coin = WalletCoin.of(stack);
        if (coin == null || stack.isEmpty()) {
            return;
        }
        int n = stack.getCount();
        if (owner) {
            if (!TradeOMat.claim(tom, who)) {
                return;
            }
            long stored = TradeOMatCash.of(tom).distribute(coin, n, false);
            if (stored > 0) {
                stack.shrink((int) stored);
                resync = true;
                roomTicks = 0;
                lastNotice = NONE;
                notify(who, DEPOSITED, coin.cents() * stored, stored, "");
            }
            if (stored < n) {
                notice(who, NO_ROOM_MONEY, 0L, "");
            }
        } else {
            escrow[coin.ordinal()] = TradeOMatMoney.add(escrow[coin.ordinal()], n);
            stack.setCount(0);
            resync = true;
            failed = "";
            lastNotice = NONE;   // neues Geld - alte Hinweise gelten nicht mehr
        }
    }

    // ------------------------------------------------------------------
    // Besitzer
    // ------------------------------------------------------------------

    private void ownerTick(EntityPlayerMP who) {
        if (!legacyDone) {
            legacyDone = true;
            giveBackLegacy(who);
            payOutOldTill(who);
        }
        ItemStack in = local.getStackInSlot(0);
        if (!in.isEmpty() && WalletCoin.of(in) != null) {
            int before = in.getCount();
            insertCoins(who, in);
            if (in.isEmpty()) {
                local.setInventorySlotContents(0, ItemStack.EMPTY);
            } else if (in.getCount() != before) {
                local.markDirty();
            }
        }
    }

    /**
     * Die Kasse bis zum 22.12.2026 war ein Betrag ohne Muenzen. Was dort noch steht, haben Kunden bezahlt: Es
     * kommt einmal als Muenzen zum Besitzer - danach gibt der Automat nur noch Muenzen aus den Kisten.
     */
    private void payOutOldTill(EntityPlayerMP who) {
        long old = TradeOMat.till(tom);
        if (old <= 0) {
            return;
        }
        long[] plan = TradeOMatMoney.coins(old, TradeOMatMoney.mintable());
        if (plan == null) {
            return;
        }
        long[] part = TradeOMatMoney.limit(plan, WalletActions.MAX_PAYOUT_PIECES);
        long paid = TradeOMatMoney.total(part);
        TradeOMat.setTill(tom, old - paid);
        for (ItemStack stack : WalletActions.stacks(part)) {
            give(who, stack);
        }
        notify(who, LEGACY_TILL, paid, TradeOMatMoney.pieces(part), "");
    }

    /**
     * Was aus IC2s Tausch Ware gegen Ware noch im Automaten liegt - die gesuchte Ware, Eingelegtes und nicht
     * Abgeholtes -, braucht der Handel mit Geld nicht mehr: es geht an den Besitzer.
     */
    private void giveBackLegacy(EntityPlayerMP who) {
        int stacks = 0;
        for (ic2.core.block.invslot.InvSlot slot : new ic2.core.block.invslot.InvSlot[] {tom.demandSlot, tom.inputSlot,
                tom.outputSlot}) {
            for (int i = 0; i < slot.size(); i++) {
                ItemStack stack = slot.get(i);
                if (!StackUtil.isEmpty(stack)) {
                    slot.clear(i);
                    give(who, stack.copy());
                    stacks++;
                }
            }
        }
        if (stacks > 0) {
            tom.markDirty();
            notify(who, LEGACY, 0L, stacks, "");
        }
    }

    // ------------------------------------------------------------------
    // Kunde
    // ------------------------------------------------------------------

    /** Das Angebot, zu dem der Kunde handelt - beim Oeffnen und wenn er nichts eingelegt hat. */
    private void snapshot() {
        mode = TradeOMat.mode(tom);
        price = TradeOMat.price(tom);
        goods = TradeOMat.goods(tom).copy();
    }

    private boolean sameOffer() {
        return mode == TradeOMat.mode(tom) && price == TradeOMat.price(tom)
                && ItemStack.areItemStacksEqual(goods, TradeOMat.goods(tom));
    }

    /** Hat der Kunde etwas im Automaten - Guthaben, Geldboerse oder Ware? */
    private boolean holdsSomething() {
        return TradeOMatMoney.pieces(escrow) > 0 || !local.getStackInSlot(COIN).isEmpty()
                || !local.getStackInSlot(WALLET).isEmpty() || !local.getStackInSlot(WARE).isEmpty();
    }

    private void customerTick(EntityPlayerMP who) {
        ItemStack in = local.getStackInSlot(COIN);
        if (!in.isEmpty() && WalletCoin.of(in) != null) {
            insertCoins(who, in);
            if (in.isEmpty()) {
                local.setInventorySlotContents(COIN, ItemStack.EMPTY);
            }
        }
        ItemStack wallet = local.getStackInSlot(WALLET);
        if (wallet.getItem() instanceof ItemWallet) {
            UUID id = WalletData.id(wallet);
            if (id == null || !id.equals(walletId)) {
                WalletData.open(wallet, who.getUniqueID(), who.getName());   // ohne Besitzer: ab jetzt seine
                walletId = WalletData.id(wallet);
                walletPaid = false;
                lastNotice = NONE;
            }
        } else if (walletId != null) {
            walletId = null;
            walletPaid = false;
            lastNotice = NONE;
        }
        if (!sameOffer()) {
            if (!holdsSomething()) {
                snapshot();   // nichts eingelegt: einfach das neue Angebot zeigen
            } else {
                changed = true;
                notice(who, CHANGED, 0L, "");
                return;
            }
        }
        changed = false;
        if (price <= 0 || goods.isEmpty()) {
            return;
        }
        if (mode == TradeOMat.SELL) {
            sell(who);
        } else {
            buy(who);
        }
    }

    /**
     * Verkauf: ein Handel, wenn Guthaben oder Geldboerse reicht, die Kisten die Ware haben, sie Platz hat und es
     * mit den Muenzen aufgeht - Zahlung in die Kisten, Wechselgeld aus ihnen.
     */
    private void sell(EntityPlayerMP who) {
        ItemStack wallet = local.getStackInSlot(WALLET);
        boolean fromWallet = false;
        if (TradeOMatMoney.total(escrow) < price) {
            if (!(wallet.getItem() instanceof ItemWallet) || walletPaid) {
                return;   // noch nicht genug eingeworfen
            }
            if (!WalletData.isOwner(wallet, who.getUniqueID())) {
                notice(who, WALLET_FOREIGN, 0L, WalletData.ownerName(wallet));
                return;
            }
            long inWallet = WalletData.total(WalletData.coins(wallet));
            if (inWallet < price) {
                notice(who, WALLET_SHORT, inWallet, "");
                return;
            }
            fromWallet = true;
        }
        ItemStack out = local.getStackInSlot(WARE);
        if (!fits(out, goods)) {
            notice(who, OUTPUT_FULL, 0L, "");
            return;
        }
        if (StackUtil.fetch(tom, goods, true) < goods.getCount()) {
            notice(who, SOLD_OUT, 0L, "");
            return;
        }
        long[] source = fromWallet ? WalletData.coins(wallet) : escrow.clone();
        TradeOMatCash.Store store = TradeOMatCash.of(tom);
        long[] inChests = TradeOMatCash.counts(store);
        String attempt = attempt(source, inChests);
        if (attempt.equals(failed)) {
            return;   // seit dem letzten Versuch hat sich am Geld nichts geaendert
        }
        long[] net = TradeOMatMoney.exchange(source, inChests, price);
        if (net == null) {
            failed = attempt;
            notice(who, NO_CHANGE, 0L, "");
            return;
        }
        int got = StackUtil.fetch(tom, goods, false);
        if (got < goods.getCount()) {
            if (got > 0) {
                StackUtil.distribute(tom, StackUtil.copyWithSize(goods, got), false);   // zurueck, was kam
            }
            LOG.warn("Tausch-O-Mat bei {}: Die Kisten daneben gaben {} statt {} her.", tom.getPos(), got,
                    goods.getCount());
            notice(who, SOLD_OUT, 0L, "");
            return;
        }
        long[] change = TradeOMatMoney.returned(net);
        if (!TradeOMatCash.take(store, change)) {
            putBack(goods);
            failed = attempt;
            notice(who, NO_CHANGE, 0L, "");
            return;
        }
        if (!TradeOMatCash.put(store, TradeOMatMoney.given(net))) {
            putBackCoins(store, change);   // das Wechselgeld zurueck, dafuer ist eben Platz geworden
            putBack(goods);
            failed = attempt;
            notice(who, NO_ROOM_MONEY, 0L, "");
            return;
        }
        long[] after = TradeOMatMoney.afterPaying(source, net);
        if (fromWallet) {
            WalletData.setCoins(wallet, after);
            walletPaid = true;
        } else {
            System.arraycopy(after, 0, escrow, 0, WalletCoin.COUNT);
        }
        if (out.isEmpty()) {
            local.setInventorySlotContents(WARE, goods.copy());
        } else {
            out.grow(goods.getCount());
        }
        TradeOMat.traded(tom);
        roomTicks = 0;
        lastNotice = NONE;
        done(who, fromWallet ? WALLET_PAID : BOUGHT);
    }

    /**
     * Ankauf: ein Handel, wenn genug Ware eingelegt ist, die Kisten Platz fuer sie haben und der Preis mit den
     * Muenzen in den Kisten aufgeht - notfalls mit Wechselgeld aus Guthaben bzw. Geldboerse des Kunden.
     */
    private void buy(EntityPlayerMP who) {
        ItemStack in = local.getStackInSlot(WARE);
        int n = goods.getCount();
        if (in.isEmpty() || in.getCount() < n || !accepts(in)) {
            return;
        }
        ItemStack part = in.copy();
        part.setCount(n);
        if (StackUtil.distribute(tom, part, true) < n) {
            notice(who, NO_SPACE, 0L, "");
            return;
        }
        ItemStack wallet = local.getStackInSlot(WALLET);
        boolean toWallet = wallet.getItem() instanceof ItemWallet && WalletData.isOwner(wallet, who.getUniqueID());
        long[] receiver = toWallet ? WalletData.coins(wallet) : escrow.clone();
        TradeOMatCash.Store store = TradeOMatCash.of(tom);
        long[] inChests = TradeOMatCash.counts(store);
        if (TradeOMatMoney.total(inChests) < price) {
            notice(who, TILL_SHORT, 0L, "");
            return;
        }
        String attempt = attempt(receiver, inChests);
        if (attempt.equals(failed)) {
            return;
        }
        long[] net = TradeOMatMoney.exchange(inChests, receiver, price);
        if (net == null) {
            failed = attempt;
            notice(who, TILL_SHORT, 0L, "");
            return;
        }
        long[] payout = TradeOMatMoney.given(net);
        if (!TradeOMatCash.take(store, payout)) {
            failed = attempt;
            notice(who, TILL_SHORT, 0L, "");
            return;
        }
        int stored = StackUtil.distribute(tom, part, false);
        if (stored < n) {
            int back = stored > 0 ? StackUtil.fetch(tom, StackUtil.copyWithSize(part, stored), false) : 0;
            keptByChests(in, stored - back);
            putBackCoins(store, payout);
            LOG.warn("Tausch-O-Mat bei {}: Die Kisten daneben nahmen {} statt {} auf.", tom.getPos(), stored, n);
            notice(who, NO_SPACE, 0L, "");
            return;
        }
        if (!TradeOMatCash.put(store, TradeOMatMoney.returned(net))) {
            int back = StackUtil.fetch(tom, part, false);   // die Ware wieder heraus - sie liegt ja eben erst drin
            keptByChests(in, n - back);
            putBackCoins(store, payout);
            failed = attempt;
            notice(who, NO_ROOM_MONEY, 0L, "");
            return;
        }
        in.shrink(n);
        if (in.isEmpty()) {
            local.setInventorySlotContents(WARE, ItemStack.EMPTY);
        }
        long[] after = TradeOMatMoney.afterReceiving(receiver, net);
        if (toWallet) {
            WalletData.setCoins(wallet, after);
        } else {
            System.arraycopy(after, 0, escrow, 0, WalletCoin.COUNT);
        }
        TradeOMat.traded(tom);
        roomTicks = 0;
        lastNotice = NONE;
        done(who, SOLD);
    }

    /** Wofuer zuletzt gerechnet wurde: Muenzen des Kunden, Muenzen in den Kisten, Angebot. */
    private String attempt(long[] customer, long[] inChests) {
        return mode + "|" + price + "|" + Arrays.toString(customer) + "|" + Arrays.toString(inChests);
    }

    /** Ware, die schon aus den Kisten kam, wieder hinein - was nicht mehr passt, faellt am Automaten heraus. */
    private void putBack(ItemStack goods) {
        int back = StackUtil.distribute(tom, goods.copy(), false);
        if (back < goods.getCount()) {
            ItemStack rest = goods.copy();
            rest.setCount(goods.getCount() - back);
            LOG.warn("Tausch-O-Mat bei {}: {} Ware passte nicht zurueck in die Kisten und faellt heraus.", tom.getPos(),
                    rest.getCount());
            drop(rest);
        }
    }

    /** Muenzen, die schon aus den Kisten kamen, wieder hinein - was nicht mehr passt, faellt am Automaten heraus. */
    private void putBackCoins(TradeOMatCash.Store store, long[] coins) {
        long[] rest = TradeOMatCash.putWhatFits(store, coins);
        if (TradeOMatMoney.pieces(rest) > 0) {
            LOG.warn("Tausch-O-Mat bei {}: {} Muenzen passten nicht zurueck in die Kisten und fallen heraus.",
                    tom.getPos(), TradeOMatMoney.pieces(rest));
            for (ItemStack stack : WalletActions.stacks(rest)) {
                drop(stack);
            }
        }
    }

    /**
     * Ankauf misslungen, aber ein Teil der eingelegten Ware blieb in den Kisten (sie nahmen ihn und gaben ihn
     * nicht wieder her): Der fehlt dann auch im Platz des Kunden - doppelt gibt es ihn nicht.
     */
    private void keptByChests(ItemStack in, int kept) {
        if (kept > 0) {
            in.shrink(kept);
            if (in.isEmpty()) {
                local.setInventorySlotContents(WARE, ItemStack.EMPTY);
            }
        }
    }

    private void drop(ItemStack stack) {
        net.minecraft.inventory.InventoryHelper.spawnItemStack(tom.getWorld(), tom.getPos().getX() + 0.5D,
                tom.getPos().getY() + 1.0D, tom.getPos().getZ() + 0.5D, stack);
    }

    /** Passt die Ware noch in den Ausgabeplatz? */
    static boolean fits(ItemStack out, ItemStack goods) {
        if (out.isEmpty()) {
            return true;
        }
        return ItemHandlerHelper.canItemStacksStack(out, goods)
                && out.getCount() + goods.getCount() <= Math.min(out.getMaxStackSize(), 64);
    }

    /** "Geld zurueck": Guthaben als Muenzen und die Geldboerse ins Inventar. */
    private void moneyBack(EntityPlayerMP who) {
        long value = TradeOMatMoney.total(escrow);
        long pieces = TradeOMatMoney.pieces(escrow);
        ItemStack loose = local.removeStackFromSlot(COIN);
        ItemStack wallet = local.removeStackFromSlot(WALLET);
        returnEscrow(who);
        if (!loose.isEmpty()) {
            value = TradeOMatMoney.add(value, coinValue(loose));
            pieces += loose.getCount();
            give(who, loose);
        }
        if (!wallet.isEmpty()) {
            give(who, wallet);
        }
        walletId = null;
        walletPaid = false;
        lastNotice = NONE;
        if (pieces == 0 && wallet.isEmpty()) {
            notify(who, NOTHING_BACK, 0L, 0L, "");
        } else {
            notify(who, MONEY_BACK_DONE, value, pieces, wallet.isEmpty() ? "" : "wallet");
        }
    }

    private void returnEscrow(EntityPlayer who) {
        long[] coins = escrow.clone();
        Arrays.fill(escrow, 0L);
        for (ItemStack stack : WalletActions.stacks(coins)) {
            give(who, stack);
        }
    }

    private static long coinValue(ItemStack stack) {
        WalletCoin coin = WalletCoin.of(stack);
        return coin == null ? 0L : coin.cents() * stack.getCount();
    }

    @Override
    public void onContainerClosed(EntityPlayer who) {
        super.onContainerClosed(who);
        if (who.world.isRemote) {
            return;
        }
        try {
            if (owner) {
                ItemStack in = local.removeStackFromSlot(0);
                WalletCoin coin = WalletCoin.of(in);
                if (coin != null && !tom.isInvalid() && TradeOMat.claim(tom, who)) {
                    in.shrink((int) TradeOMatCash.of(tom).distribute(coin, in.getCount(), false));
                }
                if (!in.isEmpty()) {
                    give(who, in);   // kein Platz in den Kisten
                }
                return;
            }
            returnEscrow(who);
            for (int i = 0; i < local.getSizeInventory(); i++) {
                ItemStack stack = local.removeStackFromSlot(i);
                if (!stack.isEmpty()) {
                    give(who, stack);
                }
            }
        } catch (RuntimeException e) {
            LOG.error("Tausch-O-Mat bei {}: Rueckgabe beim Schliessen fehlgeschlagen.", tom.getPos(), e);
        }
    }

    /** Zum Spieler: ins Inventar, Rest vor die Fuesse; ist er weg oder tot, fallen die Sachen dort, wo er war. */
    static void give(EntityPlayer who, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!who.isEntityAlive() || who instanceof EntityPlayerMP && ((EntityPlayerMP) who).hasDisconnected()) {
            who.dropItem(stack, false);
        } else {
            ItemHandlerHelper.giveItemToPlayer(who, stack);
        }
    }

    // ------------------------------------------------------------------
    // Pakete vom Client
    // ------------------------------------------------------------------

    /** Ein Knopf im Fenster - laeuft im Server-Thread, nur fuer den Spieler, dem das Fenster gehoert. */
    public void handle(EntityPlayerMP who, byte action, long amount) {
        if (who != player || !canInteractWith(who)) {
            return;
        }
        if (owner) {
            if (!TradeOMat.claim(tom, who)) {
                return;
            }
            switch (action) {
                case SET_PRICE:
                    if (amount <= 0 || amount > TradeOMatMoney.MAX_PRICE) {
                        notify(who, INVALID, 0L, 0L, "");
                    } else {
                        TradeOMat.setPrice(tom, amount);
                        notify(who, PRICE_SET, amount, 0L, "");
                    }
                    break;
                case SET_MODE:
                    byte next = amount == TradeOMat.BUY ? TradeOMat.BUY : TradeOMat.SELL;
                    TradeOMat.setMode(tom, next);
                    notify(who, next == TradeOMat.BUY ? MODE_BUY : MODE_SELL, 0L, 0L, "");
                    break;
                case WITHDRAW:
                    withdraw(who);
                    break;
                default:
                    break;
            }
        } else if (action == MONEY_BACK) {
            moneyBack(who);
        }
        detectAndSendChanges();
    }

    /**
     * "Kasse leeren": die Muenzen aus den Kisten daneben ins Inventar - die groessten zuerst, hoechstens so viele,
     * wie ein volles Inventar fasst. Dazu, was von der alten Kasse noch aussteht.
     */
    private void withdraw(EntityPlayerMP who) {
        payOutOldTill(who);
        TradeOMatCash.Store store = TradeOMatCash.of(tom);
        long[] inChests = TradeOMatCash.counts(store);
        long all = TradeOMatMoney.pieces(inChests);
        if (all <= 0) {
            notify(who, TILL_EMPTY, 0L, 0L, "");
            return;
        }
        long[] part = TradeOMatMoney.limit(inChests, WalletActions.MAX_PAYOUT_PIECES);
        if (!TradeOMatCash.take(store, part)) {
            return;
        }
        for (ItemStack stack : WalletActions.stacks(part)) {
            give(who, stack);
        }
        roomTicks = 0;
        long pieces = TradeOMatMoney.pieces(part);
        notify(who, pieces < all ? WITHDRAWN_PART : WITHDRAWN, TradeOMatMoney.total(part), pieces, "");
    }

    // ------------------------------------------------------------------
    // Pakete zum Client
    // ------------------------------------------------------------------

    /** Ein Hinweis, der sich nicht jede Sekunde wiederholen soll - nur, wenn er neu ist. */
    private void notice(EntityPlayerMP who, byte code, long amount, String text) {
        if (code != lastNotice) {
            lastNotice = code;
            sessionKind = NONE;
            notify(who, code, amount, 0L, text);
        }
    }

    /** Ein Handel ist gelaufen: die Meldung zaehlt die Handel seit dem letzten anderen Hinweis zusammen. */
    private void done(EntityPlayerMP who, byte kind) {
        if (sessionKind != kind) {
            sessionKind = kind;
            sessionSum = 0L;
            sessionCount = 0L;
        }
        sessionSum = TradeOMatMoney.add(sessionSum, price);
        sessionCount++;
        TradeOMatNetwork.sendStatus(who, windowId, kind, sessionSum, sessionCount, "");
    }

    private void notify(EntityPlayerMP who, byte code, long amount, long pieces, String text) {
        TradeOMatNetwork.sendStatus(who, windowId, code, amount, pieces, text);
    }

    private void sendState(EntityPlayerMP who) {
        if (owner) {
            mode = TradeOMat.mode(tom);
            price = TradeOMat.price(tom);
            goods = TradeOMat.goods(tom).copy();
        }
        ownerName = TradeOMat.ownerName(tom);
        boolean buying = mode == TradeOMat.BUY;
        if ((owner || buying) && --roomTicks <= 0) {
            roomTicks = ROOM_TICKS;
            room = TradeOMat.room(tom, TradeOMat.goods(tom));
            cash = TradeOMatMoney.total(TradeOMatCash.counts(TradeOMatCash.of(tom)));
        }
        trades = tom.totalTradeCount;
        if (owner) {
            stock = tom.stock;
            till = TradeOMatMoney.add(cash, TradeOMat.till(tom));
        } else {
            // Der Kunde sieht nur, wie oft noch gehandelt werden kann - nicht, wie viel Geld in den Kisten liegt.
            stock = !buying ? tom.stock : price <= 0 ? 0 : (int) Math.min(room, cash / price);
            till = 0L;
        }
        credit = TradeOMatMoney.total(escrow);
        ItemStack wallet = owner ? ItemStack.EMPTY : local.getStackInSlot(WALLET);
        if (!(wallet.getItem() instanceof ItemWallet)) {
            walletTotal = -1L;
            walletOwner = "";
        } else if (!WalletData.isOwner(wallet, who.getUniqueID())) {
            walletTotal = -2L;
            walletOwner = WalletData.ownerName(wallet);
        } else {
            walletTotal = WalletData.total(WalletData.coins(wallet));
            walletOwner = who.getName();
        }
        String item = goods.isEmpty() ? ""
                : goods.getItem().getRegistryName() + ":" + goods.getMetadata() + ":" + goods.getTagCompound();
        String now = mode + "|" + price + "|" + goods.getCount() + "|" + item + "|" + stock + "|" + room + "|" + trades
                + "|" + till + "|" + credit + "|" + walletTotal + "|" + walletOwner + "|" + ownerName + "|" + changed;
        if (sent && now.equals(lastState)) {
            return;
        }
        sent = true;
        lastState = now;
        TradeOMatNetwork.sendState(who, windowId, this);
    }

    // ------------------------------------------------------------------
    // Client
    // ------------------------------------------------------------------

    public void applyState(byte mode, long price, ItemStack goods, int stock, int room, int trades, long till,
                           long credit, long walletTotal, String walletOwner, String ownerName, boolean changed) {
        this.mode = mode;
        this.price = price;
        this.goods = goods == null ? ItemStack.EMPTY : goods;
        this.stock = stock;
        this.room = room;
        this.trades = trades;
        this.till = till;
        this.credit = credit;
        this.walletTotal = walletTotal;
        this.walletOwner = walletOwner;
        this.ownerName = ownerName;
        this.changed = changed;
        stateVersion++;
    }

    public void applyStatus(byte code, long amount, long pieces, String text) {
        status = code;
        statusAmount = amount;
        statusPieces = pieces;
        statusText = text;
        statusTime = System.currentTimeMillis();
    }
}
