package net.milchmann77.milifi.wallet;

import javax.annotation.Nullable;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Die 20 Muenzen, die in die Geldboerse passen - nach Wert sortiert, so wie sie
 * im GUI nebeneinander liegen. Werte in Cent.
 *
 * 19 davon sind Muenzen von Thermal Foundation, die 128 Euro sind die Muenze von
 * IndustrialCraft 2. Fehlt eine der Mods, bleibt ihr Platz leer.
 */
public enum WalletCoin {
    CENT_1(1L, "thermalfoundation:coin", 64),
    CENT_2(2L, "thermalfoundation:coin", 68),
    CENT_5(5L, "thermalfoundation:coin", 99),
    CENT_10(10L, "thermalfoundation:coin", 65),
    CENT_20(20L, "thermalfoundation:coin", 0),
    CENT_50(50L, "thermalfoundation:coin", 96),
    EURO_1(100L, "thermalfoundation:coin", 101),
    EURO_2(200L, "thermalfoundation:coin", 67),
    EURO_5(500L, "thermalfoundation:coin", 98),
    EURO_10(1000L, "thermalfoundation:coin", 66),
    EURO_20(2000L, "thermalfoundation:coin", 100),
    EURO_50(5000L, "thermalfoundation:coin", 102),
    EURO_100(10000L, "thermalfoundation:coin", 69),
    EURO_128(12800L, "ic2:crafting", 38),
    EURO_200(20000L, "thermalfoundation:coin", 97),
    EURO_500(50000L, "thermalfoundation:coin", 1),
    EURO_1000(100000L, "thermalfoundation:coin", 103),
    EURO_2000(200000L, "thermalfoundation:coin", 70),
    EURO_5000(500000L, "thermalfoundation:coin", 72),
    EURO_10000(1000000L, "thermalfoundation:coin", 71);

    /** So viele Plaetze hat die Geldboerse. */
    public static final int COUNT = values().length;

    private final long cents;
    private final ResourceLocation itemName;
    private final int meta;

    WalletCoin(long cents, String itemName, int meta) {
        this.cents = cents;
        this.itemName = new ResourceLocation(itemName);
        this.meta = meta;
    }

    /** Der Wert in Cent. */
    public long cents() {
        return cents;
    }

    /** Unter diesem Namen steht die Anzahl im NBT der Geldboerse. */
    public String key() {
        return "c" + cents;
    }

    /** Das Item der Muenze, null, wenn die Mod fehlt. */
    @Nullable
    public Item item() {
        if (!ForgeRegistries.ITEMS.containsKey(itemName)) {
            return null;
        }
        return ForgeRegistries.ITEMS.getValue(itemName);
    }

    /** Ein Stapel dieser Muenze, leer, wenn die Mod fehlt. */
    public ItemStack stack(int count) {
        Item item = item();
        return item == null || count <= 0 ? ItemStack.EMPTY : new ItemStack(item, count, meta);
    }

    /**
     * Ist das diese Muenze? Nur ohne NBT: eine umbenannte oder sonstwie
     * besondere Muenze verloere in der Geldboerse ihre Daten.
     */
    public boolean matches(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getMetadata() != meta) {
            return false;
        }
        Item item = item();
        return item != null && stack.getItem() == item
                && (!stack.hasTagCompound() || stack.getTagCompound().hasNoTags());
    }

    /** Die Muenze zu einem Stapel, sonst null. */
    @Nullable
    public static WalletCoin of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        for (WalletCoin coin : values()) {
            if (coin.matches(stack)) {
                return coin;
            }
        }
        return null;
    }
}
