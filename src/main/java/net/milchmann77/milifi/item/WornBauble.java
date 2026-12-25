package net.milchmann77.milifi.item;

import baubles.api.BaublesApi;
import baubles.api.cap.IBaublesItemHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Traegt er ein Item dieser Art als Bauble? Eigene Klasse, damit nur sie die Klassen von Baubles
 * braucht - nur aufrufen, wenn Baubles geladen ist (etwa ItemTrackGauge.isActive).
 */
final class WornBauble {

    private WornBauble() {
    }

    static boolean worn(EntityPlayer player, Class<? extends Item> type) {
        return !find(player, type).isEmpty();
    }

    /** Das erste getragene Item dieser Art, sonst ItemStack.EMPTY. */
    static ItemStack find(EntityPlayer player, Class<? extends Item> type) {
        IBaublesItemHandler baubles;
        try {
            baubles = BaublesApi.getBaublesHandler(player);
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
        if (baubles == null) {
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < baubles.getSlots(); i++) {
            ItemStack stack = baubles.getStackInSlot(i);
            if (!stack.isEmpty() && type.isInstance(stack.getItem())) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
