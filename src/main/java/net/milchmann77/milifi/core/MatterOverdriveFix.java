package net.milchmann77.milifi.core;

import java.util.ConcurrentModificationException;
import java.util.function.Consumer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Wird von {@code matteroverdrive.handler.MatterRegistry.unload()} aufgerufen, siehe {@link MatterOverdriveTransformer}.
 */
public final class MatterOverdriveFix {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private MatterOverdriveFix() {
    }

    /**
     * Wie {@code values.forEach(action)}. Fügt die Materie-Berechnung gleichzeitig Einträge hinzu, wird die
     * {@code ConcurrentModificationException} nur gemeldet. {@code HashMap} wirft sie erst am Ende von
     * {@code forEach}; was bis dahin durchlaufen wurde, ist geleert.
     */
    public static <T> void forEach(Iterable<T> values, Consumer<? super T> action) {
        try {
            values.forEach(action);
        } catch (ConcurrentModificationException e) {
            LOG.warn("Matter Overdrive: Die Materie-Berechnung lief beim Verlassen der Welt noch - der Server faehrt trotzdem ordentlich herunter.");
        }
    }
}
