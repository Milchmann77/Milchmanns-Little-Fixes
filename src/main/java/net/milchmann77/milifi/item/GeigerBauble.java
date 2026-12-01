package net.milchmann77.milifi.item;

import baubles.api.BaublesApi;
import baubles.api.cap.IBaublesItemHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * Traegt er einen Geigerzaehler als Bauble? Eigene Klasse, damit nur sie die
 * Klassen von Baubles braucht - nur aufrufen, wenn Baubles geladen ist
 * (ItemGeigerCounter.isActive).
 */
final class GeigerBauble {

    private GeigerBauble() {
    }

    static boolean worn(EntityPlayer player) {
        IBaublesItemHandler baubles;
        try {
            baubles = BaublesApi.getBaublesHandler(player);
        } catch (RuntimeException e) {
            return false;
        }
        if (baubles == null) {
            return false;
        }
        for (int i = 0; i < baubles.getSlots(); i++) {
            ItemStack stack = baubles.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() instanceof ItemGeigerCounter) {
                return true;
            }
        }
        return false;
    }
}
