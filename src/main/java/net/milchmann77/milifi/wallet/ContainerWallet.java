package net.milchmann77.milifi.wallet;

import java.util.Arrays;
import java.util.UUID;

import net.milchmann77.milifi.item.ItemWallet;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Das Fenster der Geldboerse: oben die 20 Muenzplaetze, unten das Inventar.
 *
 * Die Muenzplaetze sind keine gewoehnlichen Slots. Ein Slot schickt seinen
 * Stapel mit einem Byte als Anzahl zum Client - mehr als 127 Muenzen kaemen
 * dort falsch an. Die Anzahlen gehen deshalb als eigenes Paket hinueber
 * (WalletNetwork), und die Klicks auf die Muenzplaetze kommen als eigenes Paket
 * zurueck. Was der Server dann tut, steht hier; das Inventar darunter sind
 * gewoehnliche Slots.
 *
 * Die Geldboerse selbst liegt in der Hand, und dort bleibt sie, solange das
 * Fenster offen ist: ihr Slot laesst sich weder anklicken noch per Zahlentaste
 * tauschen.
 *
 * Neben dem Auszahlen ins Inventar gibt es das Auswerfen: dieselben Muenzen
 * fliegen als Stapel vor den Spieler, wie mit Q - zum Handeln. Der Schalter
 * "Muenzen direkt einsammeln" steht im NBT der Geldboerse (WalletData.COLLECT),
 * das Einsammeln selbst macht WalletEvents.
 */
public class ContainerWallet extends Container {

    // Aufteilung, die das GUI mitbenutzt.
    public static final int WIDTH = 7 + WalletCoin.COUNT * 18 + 7;
    public static final int COIN_X = 7;
    public static final int COIN_Y = 17;
    public static final int INV_X = (WIDTH - 9 * 18) / 2;
    public static final int INV_TOP = 101;
    public static final int HOTBAR_TOP = INV_TOP + 58;
    public static final int HEIGHT = HOTBAR_TOP + 18 + 7;

    // Was ein Paket vom Client will.
    public static final int CLICK = 0;
    public static final int DEPOSIT_ALL = 1;
    public static final int PAY_OUT = 2;
    public static final int DROP = 3;
    /** amount 1: Schalter an, 0: aus. */
    public static final int COLLECT = 4;

    private final EntityPlayer player;
    private final EnumHand hand;
    private final int lockedSlot;
    private final UUID walletId;

    // Was der Client zeigt - auf dem Server: was er zuletzt geschickt bekam.
    public final long[] counts = new long[WalletCoin.COUNT];
    public String ownerName = "";
    public boolean viewerOwns;
    /** Der Schalter "Muenzen direkt einsammeln". */
    public boolean collects;
    private boolean sent;

    // Die letzte Meldung, nur auf dem Client.
    public byte status = WalletActions.NONE;
    public long statusAmount;
    public long statusPieces;
    public long statusTime;

    public ContainerWallet(InventoryPlayer inventory, EnumHand hand) {
        this.player = inventory.player;
        this.hand = hand;
        this.lockedSlot = hand == EnumHand.MAIN_HAND ? inventory.currentItem : -1;
        ItemStack held = player.getHeldItem(hand);
        this.walletId = player.world.isRemote ? null : WalletData.id(held);
        if (player.world.isRemote && held.getItem() instanceof ItemWallet) {
            // bis das erste Paket da ist: was der Gegenstand selbst weiss
            System.arraycopy(WalletData.coins(held), 0, counts, 0, WalletCoin.COUNT);
            ownerName = WalletData.ownerName(held);
            viewerOwns = WalletData.isOwner(held, player.getUniqueID());
            collects = WalletData.collects(held);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inventory, 9 + row * 9 + col, INV_X + 1 + col * 18, INV_TOP + 1 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            int x = INV_X + 1 + col * 18;
            int y = HOTBAR_TOP + 1;
            addSlotToContainer(col == lockedSlot ? new LockedSlot(inventory, col, x, y) : new Slot(inventory, col, x, y));
        }
    }

    /** Der Platz, auf dem die offene Geldboerse liegt - nicht anfassen. */
    static class LockedSlot extends Slot {
        LockedSlot(InventoryPlayer inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return false;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }
    }

    /** Die Geldboerse in der Hand - leer, wenn es nicht mehr die ist, mit der das Fenster aufging. */
    ItemStack wallet() {
        ItemStack held = player.getHeldItem(hand);
        if (!(held.getItem() instanceof ItemWallet)) {
            return ItemStack.EMPTY;
        }
        if (walletId != null && !walletId.equals(WalletData.id(held))) {
            return ItemStack.EMPTY;
        }
        return held;
    }

    private boolean owns() {
        if (player.world.isRemote) {
            return viewerOwns;
        }
        ItemStack wallet = wallet();
        return !wallet.isEmpty() && WalletData.isOwner(wallet, player.getUniqueID());
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !wallet().isEmpty();
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickType, EntityPlayer player) {
        if (slotId >= 0 && slotId < inventorySlots.size() && inventorySlots.get(slotId) instanceof LockedSlot) {
            return ItemStack.EMPTY;
        }
        if (clickType == ClickType.SWAP && dragType == lockedSlot) {
            return ItemStack.EMPTY;
        }
        return super.slotClick(slotId, dragType, clickType, player);
    }

    /** Shift-Klick im Inventar: Muenzen in die Geldboerse, alles andere wie gewohnt hin und her. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        WalletCoin coin = WalletCoin.of(stack);
        if (coin != null && owns()) {
            if (player.world.isRemote) {
                WalletActions.add(counts, coin, stack.getCount());   // gleich sehen, der Server bestaetigt es
                slot.putStack(ItemStack.EMPTY);
                return ItemStack.EMPTY;
            }
            ItemStack wallet = wallet();
            long[] now = WalletData.coins(wallet);
            if (WalletActions.add(now, coin, stack.getCount())) {
                WalletData.setCoins(wallet, now);
                slot.putStack(ItemStack.EMPTY);
            }
            return ItemStack.EMPTY;
        }
        ItemStack before = stack.copy();
        boolean moved = index < 27 ? mergeItemStack(stack, 27, 36, false) : mergeItemStack(stack, 0, 27, false);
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

    /** Neue Anzahlen oder ein neuer Besitzer gehen an den Client - nur, wenn sich etwas geaendert hat. */
    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        ItemStack wallet = wallet();
        if (wallet.isEmpty()) {
            return;
        }
        long[] now = WalletData.coins(wallet);
        String name = WalletData.ownerName(wallet);
        boolean owner = WalletData.isOwner(wallet, player.getUniqueID());
        boolean collect = WalletData.collects(wallet);
        if (!sent || !Arrays.equals(now, counts) || !name.equals(ownerName) || owner != viewerOwns
                || collect != collects) {
            System.arraycopy(now, 0, counts, 0, WalletCoin.COUNT);
            ownerName = name;
            viewerOwns = owner;
            collects = collect;
            sent = true;
            WalletNetwork.sendState((EntityPlayerMP) player, windowId, counts, ownerName, viewerOwns, collects);
        }
    }

    /** Ein Paket vom Client - laeuft im Server-Thread. */
    public void handle(EntityPlayerMP player, int action, int index, int button, boolean shift, long amount) {
        ItemStack wallet = wallet();
        if (wallet.isEmpty()) {
            return;
        }
        if (!WalletData.isOwner(wallet, player.getUniqueID())) {
            WalletNetwork.sendStatus(player, windowId, WalletActions.VIEW_ONLY, 0, 0);
            return;
        }
        switch (action) {
            case CLICK:
                if (index >= 0 && index < WalletCoin.COUNT) {
                    click(player, wallet, WalletCoin.values()[index], button, shift);
                }
                break;
            case DEPOSIT_ALL:
                depositAll(player, wallet);
                break;
            case PAY_OUT:
                payOut(player, wallet, amount);
                break;
            case DROP:
                drop(player, wallet, amount);
                break;
            case COLLECT:
                WalletData.setCollects(wallet, amount != 0L);
                WalletNetwork.sendStatus(player, windowId,
                        amount != 0L ? WalletActions.COLLECT_ON : WalletActions.COLLECT_OFF, 0L, 0L);
                break;
            default:
                break;
        }
        detectAndSendChanges();
    }

    /**
     * Klick auf einen Muenzplatz. Mit Muenzen an der Maus: hinein, jede auf
     * ihren eigenen Platz (links alle, rechts eine). Mit leerer Maus: links
     * ein Stapel an die Maus, rechts eine Muenze, mit Shift ein Stapel ins
     * Inventar.
     */
    private void click(EntityPlayerMP player, ItemStack wallet, WalletCoin coin, int button, boolean shift) {
        long[] now = WalletData.coins(wallet);
        ItemStack cursor = player.inventory.getItemStack();
        if (!cursor.isEmpty()) {
            WalletCoin held = WalletCoin.of(cursor);
            if (held == null) {
                return;
            }
            int n = button == 1 ? 1 : cursor.getCount();
            if (WalletActions.add(now, held, n)) {
                WalletData.setCoins(wallet, now);
                cursor.shrink(n);
                player.inventory.setItemStack(cursor.isEmpty() ? ItemStack.EMPTY : cursor);
                player.updateHeldItem();
            }
            return;
        }
        long have = now[coin.ordinal()];
        ItemStack one = coin.stack(1);
        if (have <= 0 || one.isEmpty()) {
            return;
        }
        int n = (int) Math.min(have, button == 1 && !shift ? 1 : one.getMaxStackSize());
        now[coin.ordinal()] = have - n;
        WalletData.setCoins(wallet, now);
        if (shift) {
            ItemHandlerHelper.giveItemToPlayer(player, coin.stack(n));
        } else {
            player.inventory.setItemStack(coin.stack(n));
            player.updateHeldItem();
        }
    }

    /** Alle Muenzen aus dem Inventar hinein. */
    private void depositAll(EntityPlayerMP player, ItemStack wallet) {
        long[] now = WalletData.coins(wallet);
        long pieces = 0;
        long value = 0;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            WalletCoin coin = WalletCoin.of(stack);
            if (coin == null || !WalletActions.add(now, coin, stack.getCount())) {
                continue;
            }
            pieces += stack.getCount();
            value = WalletPayout.add(value, WalletPayout.times(stack.getCount(), coin.cents()));
            player.inventory.setInventorySlotContents(i, ItemStack.EMPTY);
        }
        if (pieces == 0) {
            WalletNetwork.sendStatus(player, windowId, WalletActions.NO_COINS, 0, 0);
            return;
        }
        WalletData.setCoins(wallet, now);
        WalletNetwork.sendStatus(player, windowId, WalletActions.DEPOSITED, value, pieces);
    }

    /** Den Betrag in Muenzen heraus - ins Inventar, was nicht mehr passt, faellt vor die Fuesse. */
    private void payOut(EntityPlayerMP player, ItemStack wallet, long amount) {
        long[] now = WalletData.coins(wallet);
        WalletActions.Payout payout = WalletActions.plan(now, amount);
        if (payout.plan == null) {
            long shown = payout.status == WalletActions.NOT_ENOUGH ? WalletData.total(now) : amount;
            WalletNetwork.sendStatus(player, windowId, payout.status, shown, payout.pieces);
            return;
        }
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            now[i] -= payout.plan[i];
        }
        WalletData.setCoins(wallet, now);
        for (ItemStack stack : WalletActions.stacks(payout.plan)) {
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
        WalletNetwork.sendStatus(player, windowId, WalletActions.PAID, amount, payout.pieces);
    }

    /**
     * Den Betrag in Muenzen vor sich werfen - jede Sorte als Stapel, wie mit Q
     * (ForgeHooks.onPlayerTossEvent, also mit ItemTossEvent). Verbietet eine
     * andere Mod das Werfen, kommen diese Muenzen zurueck in die Geldboerse.
     */
    private void drop(EntityPlayerMP player, ItemStack wallet, long amount) {
        long[] now = WalletData.coins(wallet);
        WalletActions.Payout payout = WalletActions.plan(now, amount);
        if (payout.plan == null) {
            long shown = payout.status == WalletActions.NOT_ENOUGH ? WalletData.total(now) : amount;
            WalletNetwork.sendStatus(player, windowId, payout.status, shown, payout.pieces);
            return;
        }
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            now[i] -= payout.plan[i];
        }
        WalletData.setCoins(wallet, now);
        long[] back = new long[WalletCoin.COUNT];
        long thrownValue = 0L;
        long thrownPieces = 0L;
        for (ItemStack stack : WalletActions.stacks(payout.plan)) {
            WalletCoin coin = WalletCoin.of(stack);
            int n = stack.getCount();
            EntityItem thrown = ForgeHooks.onPlayerTossEvent(player, stack, true);
            if (thrown == null) {
                if (coin != null) {
                    back[coin.ordinal()] += n;
                }
            } else if (coin != null) {
                thrownValue = WalletPayout.add(thrownValue, WalletPayout.times(n, coin.cents()));
                thrownPieces += n;
            }
        }
        if (WalletData.pieces(back) > 0L) {
            long[] after = WalletData.coins(wallet);
            for (WalletCoin coin : WalletCoin.values()) {
                WalletActions.add(after, coin, back[coin.ordinal()]);
            }
            WalletData.setCoins(wallet, after);
        }
        WalletNetwork.sendStatus(player, windowId, WalletActions.DROPPED, thrownValue, thrownPieces);
    }

    // --- Client ---

    public void applyState(long[] newCounts, String owner, boolean owns, boolean collect) {
        System.arraycopy(newCounts, 0, counts, 0, WalletCoin.COUNT);
        ownerName = owner;
        viewerOwns = owns;
        collects = collect;
    }

    public void applyStatus(byte code, long amount, long pieces) {
        status = code;
        statusAmount = amount;
        statusPieces = pieces;
        statusTime = System.currentTimeMillis();
    }
}
