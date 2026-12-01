package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Das Fenster des Geldautomaten: ein Einwurf fuer Muenzen und
 * Kryptowaehrungen und das Inventar. Alles andere - Konten, Kontoauszug,
 * Meldungen - kommt per AtmNetwork, die Knoepfe gehen als Aktionen zurueck.
 *
 * Was in den Einwurf gelegt oder mit Shift-Klick aus dem Inventar geschickt
 * wird, ist sofort eingezahlt. Auf dem Server gehoert das Fenster genau dem
 * Spieler, der es geoeffnet hat - jede Aktion gilt seinem Konto.
 */
public class ContainerAtm extends Container {

    public static final int WIDTH = 300;
    public static final int HEIGHT = 254;
    public static final int DEPOSIT_X = 9;
    public static final int DEPOSIT_Y = 141;
    public static final int INV_X = 70;
    public static final int INV_Y = 174;

    // Aktionen vom Client
    public static final byte REFRESH = 0;
    public static final byte WITHDRAW = 1;
    public static final byte EXCHANGE = 2;
    public static final byte SEND = 3;
    public static final byte DEPOSIT_ALL = 4;
    public static final byte COIN_TARGET = 5;
    /** Auszahlen gleich in die eigene Geldboerse im Inventar. */
    public static final byte TO_WALLET = 6;

    /** Alle so viele Ticks schaut der Server, ob sich ein Stand geaendert hat. */
    static final int REFRESH_TICKS = 40;

    public final TileEntityAtm atm;
    final EntityPlayer player;
    final InventoryBasic slot = new InventoryBasic("milifi.atm", false, 1);

    // --- Server ---
    private String coinTarget;
    private String lastState = "";
    private int ticks;

    // --- Client: was der Server zuletzt geschickt hat ---
    public String ownerName = "";
    public String clientCoinTarget = AtmAccount.EMC;
    public List<String> euroAccounts = Collections.singletonList(AtmAccount.EMC);
    public String feCurrency = "";
    public BigDecimal feRate = BigDecimal.ONE;
    public Map<String, BigDecimal> balances = new LinkedHashMap<String, BigDecimal>();
    public List<AtmData.Entry> history = new ArrayList<AtmData.Entry>();
    public boolean statusOk;
    public String statusKey = "";
    public String[] statusArgs = new String[0];
    public long statusTime;
    /** Zaehlt jeden Stand vom Server - das Fenster merkt daran, dass sich etwas getan hat. */
    public int stateVersion;

    public ContainerAtm(InventoryPlayer inventory, TileEntityAtm atm) {
        this.atm = atm;
        this.player = inventory.player;
        addSlotToContainer(new Slot(slot, 0, DEPOSIT_X, DEPOSIT_Y) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return AtmBank.depositable(stack);
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, INV_X + col * 18, INV_Y + 58));
        }
        if (!player.world.isRemote) {
            atm.occupy(player);
            coinTarget = AtmBank.euroAccounts().get(0);
            AtmBank.wakePrices();
            if (player instanceof EntityPlayerMP) {
                AtmBank.settle(player.world, (EntityPlayerMP) player);
            }
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer who) {
        if (atm.isInvalid() || atm.getWorld() == null || atm.getWorld().getTileEntity(atm.getPos()) != atm) {
            return false;
        }
        if (!who.world.isRemote && !atm.isUser(who)) {
            return false;
        }
        return who.getDistanceSq(atm.getPos().getX() + 0.5D, atm.getPos().getY() + 0.5D, atm.getPos().getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void onContainerClosed(EntityPlayer who) {
        super.onContainerClosed(who);
        if (!who.world.isRemote) {
            atm.release(who);
            ItemStack left = slot.removeStackFromSlot(0);
            if (!left.isEmpty()) {
                ItemHandlerHelper.giveItemToPlayer(who, left);
            }
        }
    }

    @Override
    public void detectAndSendChanges() {
        if (player instanceof EntityPlayerMP) {
            ItemStack in = slot.getStackInSlot(0);
            if (!in.isEmpty()) {
                List<ItemStack> list = new ArrayList<ItemStack>();
                list.add(in);
                report((EntityPlayerMP) player, AtmBank.deposit(player.world, (EntityPlayerMP) player, list, coinTarget));
                if (in.isEmpty()) {
                    slot.setInventorySlotContents(0, ItemStack.EMPTY);
                }
            }
        }
        super.detectAndSendChanges();
        if (player instanceof EntityPlayerMP && (lastState.isEmpty() || ++ticks >= REFRESH_TICKS)) {
            ticks = 0;
            sendState((EntityPlayerMP) player, false);
        }
    }

    /** Shift-Klick: Muenzen und Kryptowaehrungen aus dem Inventar gleich einzahlen. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer who, int index) {
        Slot from = index >= 0 && index < inventorySlots.size() ? inventorySlots.get(index) : null;
        if (from == null || !from.getHasStack()) {
            return ItemStack.EMPTY;
        }
        if (index == 0) {
            ItemStack stack = from.getStack();
            if (mergeItemStack(stack, 1, inventorySlots.size(), true)) {
                from.onSlotChanged();
            }
            return ItemStack.EMPTY;
        }
        ItemStack stack = from.getStack();
        if (!AtmBank.depositable(stack) || !(who instanceof EntityPlayerMP)) {
            return ItemStack.EMPTY;
        }
        List<ItemStack> list = new ArrayList<ItemStack>();
        list.add(stack);
        report((EntityPlayerMP) who, AtmBank.deposit(who.world, (EntityPlayerMP) who, list, coinTarget));
        if (stack.isEmpty()) {
            from.putStack(ItemStack.EMPTY);
        }
        from.onSlotChanged();
        return ItemStack.EMPTY;
    }

    /** Eine Aktion vom Fenster - nur auf dem Server, nur fuer den Spieler, dem das Fenster gehoert. */
    public void handle(EntityPlayerMP who, byte action, String keyA, String keyB, String amountText, String text) {
        if (who != player || !canInteractWith(who)) {
            return;
        }
        BigDecimal amount = AtmMoney.strict(amountText);
        AtmBank.Result result = null;
        switch (action) {
            case REFRESH:
                break;
            case WITHDRAW:
                result = AtmBank.withdraw(who.world, who, keyA, amount);
                break;
            case TO_WALLET:
                result = AtmBank.toWallet(who.world, who, keyA, amount);
                break;
            case EXCHANGE:
                result = AtmBank.exchange(who.world, who, keyA, keyB, amount);
                break;
            case SEND:
                result = AtmBank.send(who.world, who, keyA, amount, text);
                break;
            case DEPOSIT_ALL:
                result = AtmBank.deposit(who.world, who, who.inventory.mainInventory, coinTarget);
                for (int i = 0; i < who.inventory.mainInventory.size(); i++) {
                    if (who.inventory.mainInventory.get(i).isEmpty()) {
                        who.inventory.mainInventory.set(i, ItemStack.EMPTY);
                    }
                }
                break;
            case COIN_TARGET:
                if (AtmBank.euroAccounts().contains(keyA)) {
                    coinTarget = keyA;
                }
                break;
            default:
                return;
        }
        if (result != null) {
            report(who, result);
        } else {
            sendState(who, true);
        }
        detectAndSendChanges();
    }

    void report(EntityPlayerMP who, AtmBank.Result result) {
        AtmNetwork.sendStatus(who, windowId, result);
        sendState(who, true);
    }

    /** Schickt die Konten, wenn sich etwas geaendert hat (oder force). */
    void sendState(EntityPlayerMP who, boolean force) {
        Map<String, BigDecimal> balances = AtmBank.balances(who.world, who);
        List<AtmData.Entry> history = AtmData.get(who.world).history(who.getUniqueID());
        StringBuilder sig = new StringBuilder(coinTarget).append('|');
        for (Map.Entry<String, BigDecimal> e : balances.entrySet()) {
            sig.append(e.getKey()).append('=').append(AtmMoney.plain(e.getValue())).append(';');
        }
        sig.append('|').append(history.size()).append(history.isEmpty() ? 0L : history.get(history.size() - 1).time);
        String now = sig.toString();
        if (!force && now.equals(lastState)) {
            return;
        }
        lastState = now;
        AtmNetwork.sendState(who, windowId, who.getName(), coinTarget, AtmBank.euroAccounts(), AtmBank.feCurrency(),
                AtmBank.feRate(), balances, history);
    }

    // --- Client ---

    public void applyState(String owner, String coinTarget, List<String> euros, String feCurrency, BigDecimal feRate,
                           Map<String, BigDecimal> balances, List<AtmData.Entry> history) {
        this.ownerName = owner;
        this.clientCoinTarget = coinTarget;
        this.euroAccounts = euros;
        this.feCurrency = feCurrency;
        this.feRate = feRate;
        this.balances = balances;
        this.history = history;
        stateVersion++;
    }

    public void applyStatus(boolean ok, String key, String[] args) {
        this.statusOk = ok;
        this.statusKey = key;
        this.statusArgs = args;
        this.statusTime = System.currentTimeMillis();
        stateVersion++;
    }

    /** Was der Server ueber dieses Konto weiss - 0, wenn nichts darauf liegt. */
    public BigDecimal balance(String key) {
        BigDecimal value = balances.get(key);
        return value == null ? BigDecimal.ZERO : value;
    }
}
