package net.milchmann77.milifi.util;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

/**
 * Verzauberte Buecher im Amboss auf jedem Item, das sich nicht stapelt - wie im
 * Kreativmodus. Minecraft laesst eine Verzauberung nur auf die Art Item, fuer die
 * sie gedacht ist (Effizienz nur auf echte Werkzeuge, Haltbarkeit nur auf Items, die
 * Schaden nehmen ...). Die Materie-Werkzeuge erben von ProjectE und sind nichts
 * davon - deshalb nahm etwa die Axt aus Verblassender Materie kein Buch an.
 *
 * Nur die Art des Items zaehlt nicht mehr: Verzauberungen, die sich ausschliessen
 * (Behutsamkeit und Glueck, Schaerfe und Bann ...), gehen weiter nicht zusammen, die
 * hoechste Stufe und die Kosten bleiben, wie Minecraft, Apotheosis oder Anvil Patch sie
 * rechnen. Stapelbare Items (Holz, Erde ...) bleiben, wie sie sind. Ein Item, das
 * Buecher ausdruecklich ablehnt (Item.isBookEnchantable, etwa Tinkers' Werkzeuge),
 * nimmt sie dann trotzdem.
 *
 * core/AnvilBooksTransformer haengt die Methoden hinter Enchantment.canApply und
 * Item.isBookEnchantable - in ContainerRepair.updateRepairOutput (Minecrafts Amboss,
 * auch der von Apotheosis und Mekanisms Robit) und in Anvil Patch, das den Amboss in
 * AnvilUpdateEvent selbst nachrechnet. Config: "Anvil: enchanted books on every single
 * item?".
 */
public final class AnvilBooks {

    private AnvilBooks() {
    }

    /** ContainerRepair.updateRepairOutput, hinter Enchantment.canApply(links): darf es doch? */
    public static boolean canApply(boolean allowed, Container anvil) {
        return allowed || any(slot(anvil, 0), slot(anvil, 1));
    }

    /** Anvil Patch, AnvilEventHandler.onAnvilUpdate, hinter Enchantment.canApply(links). */
    public static boolean canApply(boolean allowed, ItemStack left, ItemStack right) {
        return allowed || any(left, right);
    }

    /** ContainerRepair.updateRepairOutput, hinter Item.isBookEnchantable(Ergebnis, Buch). */
    public static boolean bookEnchantable(boolean allowed, Container anvil) {
        return allowed || any(slot(anvil, 0), slot(anvil, 1));
    }

    /** Anvil Patch, hinter Item.isBookEnchantable(Ergebnis, Buch). */
    public static boolean bookEnchantable(boolean allowed, ItemStack left, ItemStack right) {
        return allowed || any(left, right);
    }

    /** Liegt rechts ein verzaubertes Buch und links ein Item, das sich nicht stapelt? */
    static boolean any(@Nullable ItemStack left, @Nullable ItemStack right) {
        return Milchmann77ConfigHandler.anvilBooksAnyItem && left != null && !left.isEmpty() && right != null
                && !right.isEmpty() && right.getItem() == Items.ENCHANTED_BOOK && left.getMaxStackSize() == 1;
    }

    @Nullable
    private static ItemStack slot(@Nullable Container anvil, int index) {
        try {
            return anvil == null ? null : anvil.getSlot(index).getStack();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
