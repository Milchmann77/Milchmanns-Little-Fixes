package net.milchmann77.milifi.compat;

import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

/**
 * /dank/null (1.7.101) meldet Aenderungen in seinem Fenster mit einem eigenen Paket
 * (PacketUpdateSlot: Nummer des Platzes und Stapel). Anders als Minecrafts SPacketSetSlot
 * fehlt darin die Nummer des Fensters, und der Client legt den Stapel ungeprueft in das
 * Fenster, das bei ihm gerade offen ist (player.openContainer). Schliesst der Spieler den
 * /dank/null, waehrend noch solche Pakete unterwegs sind, ist das schon wieder sein Inventar
 * mit 46 Plaetzen: Platz 51 oder 55 wirft eine IndexOutOfBoundsException, und das Spiel
 * stuerzt ab ("Error executing task").
 *
 * core/DankNullTransformer ruft statt Container.putStackInSlot putStackInSlot() hier auf.
 * Der Stapel kommt nur in ein offenes Fenster von /dank/null, das diesen Platz hat. Sonst
 * ist das Paket veraltet - das Fenster, fuer das es gedacht war, ist schon zu - und faellt weg.
 */
public final class DankNullSlots {

    private static final String WINDOW = "p455w0rd.danknull.container.ContainerDankNull";

    /** Ist die Klasse ein Fenster von /dank/null (ContainerDankNull oder davon abgeleitet)? */
    private static final ClassValue<Boolean> DANK_NULL = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (WINDOW.equals(c.getName())) {
                    return Boolean.TRUE;
                }
            }
            return Boolean.FALSE;
        }
    };

    private DankNullSlots() {
    }

    /** Wie window.putStackInSlot(slot, stack), aber nur in ein passendes Fenster von /dank/null. */
    public static void putStackInSlot(Container window, int slot, ItemStack stack) {
        if (window != null && slot >= 0 && slot < window.inventorySlots.size()
                && DANK_NULL.get(window.getClass())) {
            window.putStackInSlot(slot, stack);
        }
    }
}
