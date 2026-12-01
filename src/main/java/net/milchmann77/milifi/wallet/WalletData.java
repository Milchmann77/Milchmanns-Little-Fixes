package net.milchmann77.milifi.wallet;

import java.util.UUID;

import javax.annotation.Nullable;

import net.milchmann77.milifi.item.ItemWallet;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Was eine Geldboerse im NBT traegt:
 *
 * - Coins: je Muenze die Anzahl (c1, c2, ... c1000000 - der Wert in Cent),
 *   nur was nicht 0 ist;
 * - Owner, OwnerName: wem sie gehoert - wer sie als Erster geoeffnet hat;
 * - Id: eine eigene Kennung, damit sie sich nach dem Aufheben im Inventar
 *   wiederfinden laesst;
 * - LastFinder: wer sie zuletzt gefunden hat. Hebt derselbe sie noch einmal
 *   auf, bekommt der Besitzer keine neue Nachricht.
 * - Collect: der Schalter im Fenster - aufgehobene Muenzen kommen gleich
 *   hinein statt ins Inventar (WalletEvents).
 */
public final class WalletData {

    static final String COINS = "Coins";
    static final String OWNER = "Owner";
    static final String OWNER_NAME = "OwnerName";
    static final String ID = "Id";
    static final String FINDER = "LastFinder";
    static final String COLLECT = "Collect";

    /** Was beim Aufheben zu tun ist. */
    public enum Pickup {
        /** Nichts - kein Besitzer, oder derselbe Finder noch einmal. */
        NOTHING,
        /** Ein neuer Finder: beide bekommen eine Nachricht. */
        FOUND,
        /** Der Besitzer hat sie wieder. */
        RETURNED
    }

    private WalletData() {
    }

    /** Die Anzahl je Muenze, in der Reihenfolge von WalletCoin. */
    public static long[] coins(@Nullable NBTTagCompound tag) {
        long[] counts = new long[WalletCoin.COUNT];
        if (tag != null && tag.hasKey(COINS, 10)) {
            NBTTagCompound coins = tag.getCompoundTag(COINS);
            for (WalletCoin coin : WalletCoin.values()) {
                counts[coin.ordinal()] = Math.max(0, coins.getLong(coin.key()));
            }
        }
        return counts;
    }

    public static long[] coins(ItemStack wallet) {
        return coins(wallet.getTagCompound());
    }

    public static void setCoins(ItemStack wallet, long[] counts) {
        NBTTagCompound coins = new NBTTagCompound();
        for (WalletCoin coin : WalletCoin.values()) {
            if (counts[coin.ordinal()] > 0) {
                coins.setLong(coin.key(), counts[coin.ordinal()]);
            }
        }
        tag(wallet).setTag(COINS, coins);
    }

    /** Der Gesamtwert in Cent. */
    public static long total(long[] counts) {
        long sum = 0;
        for (WalletCoin coin : WalletCoin.values()) {
            sum = WalletPayout.add(sum, WalletPayout.times(counts[coin.ordinal()], coin.cents()));
        }
        return sum;
    }

    /** Wie viele Muenzen es zusammen sind. */
    public static long pieces(long[] counts) {
        long sum = 0;
        for (long c : counts) {
            sum = WalletPayout.add(sum, c);
        }
        return sum;
    }

    @Nullable
    public static UUID owner(@Nullable NBTTagCompound tag) {
        return tag != null && tag.hasUniqueId(OWNER) ? tag.getUniqueId(OWNER) : null;
    }

    @Nullable
    public static UUID owner(ItemStack wallet) {
        return owner(wallet.getTagCompound());
    }

    /** Der Name des Besitzers, "" ohne Besitzer. */
    public static String ownerName(@Nullable NBTTagCompound tag) {
        return tag == null ? "" : tag.getString(OWNER_NAME);
    }

    public static String ownerName(ItemStack wallet) {
        return ownerName(wallet.getTagCompound());
    }

    @Nullable
    public static UUID id(ItemStack wallet) {
        NBTTagCompound tag = wallet.getTagCompound();
        return tag != null && tag.hasUniqueId(ID) ? tag.getUniqueId(ID) : null;
    }

    public static boolean isOwner(ItemStack wallet, UUID player) {
        return player != null && player.equals(owner(wallet));
    }

    /** Sammelt sie aufgehobene Muenzen gleich ein? Der Schalter im Fenster, anfangs aus. */
    public static boolean collects(ItemStack wallet) {
        NBTTagCompound tag = wallet.getTagCompound();
        return tag != null && tag.getBoolean(COLLECT);
    }

    public static void setCollects(ItemStack wallet, boolean on) {
        if (on) {
            tag(wallet).setBoolean(COLLECT, true);
        } else if (wallet.hasTagCompound()) {
            wallet.getTagCompound().removeTag(COLLECT);
        }
    }

    /**
     * Die erste eigene Geldboerse im Inventar (auch in der Nebenhand), leer,
     * wenn keine da ist. Mit collecting nur eine, deren Schalter an ist.
     */
    public static ItemStack ownWallet(InventoryPlayer inventory, UUID player, boolean collecting) {
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.getItem() instanceof ItemWallet && isOwner(stack, player) && (!collecting || collects(stack))) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Jemand oeffnet die Geldboerse. Hat sie noch keinen Besitzer, ist er es
     * ab jetzt. Ist es der Besitzer, gilt sie als zurueck: findet sie spaeter
     * jemand, bekommt er wieder eine Nachricht. Gibt zurueck, ob er der
     * Besitzer ist.
     */
    public static boolean open(ItemStack wallet, UUID player, String name) {
        NBTTagCompound tag = tag(wallet);
        if (!tag.hasUniqueId(ID)) {
            tag.setUniqueId(ID, UUID.randomUUID());
        }
        UUID owner = owner(tag);
        if (owner == null) {
            tag.setUniqueId(OWNER, player);
            tag.setString(OWNER_NAME, name);
            return true;
        }
        if (!owner.equals(player)) {
            return false;
        }
        tag.setString(OWNER_NAME, name);   // falls er sich umbenannt hat
        removeFinder(tag);
        return true;
    }

    /**
     * Jemand hat die Geldboerse aufgehoben. Merkt sich den Finder, damit der
     * Besitzer je Finder nur einmal hoert, dass sie gefunden wurde.
     */
    public static Pickup pickedUp(@Nullable NBTTagCompound tag, UUID player) {
        UUID owner = owner(tag);
        if (owner == null || player == null) {
            return Pickup.NOTHING;
        }
        if (owner.equals(player)) {
            removeFinder(tag);
            return Pickup.RETURNED;
        }
        if (tag.hasUniqueId(FINDER) && player.equals(tag.getUniqueId(FINDER))) {
            return Pickup.NOTHING;
        }
        tag.setUniqueId(FINDER, player);
        return Pickup.FOUND;
    }

    private static void removeFinder(NBTTagCompound tag) {
        tag.removeTag(FINDER + "Most");
        tag.removeTag(FINDER + "Least");
    }

    private static NBTTagCompound tag(ItemStack wallet) {
        if (!wallet.hasTagCompound()) {
            wallet.setTagCompound(new NBTTagCompound());
        }
        return wallet.getTagCompound();
    }
}
