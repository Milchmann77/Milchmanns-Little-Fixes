package net.milchmann77.milifi.compat.ic2;

import java.lang.reflect.Method;

/**
 * Der Faktor "nuclear" aus der ic2.ini ([balance / energy / generator]) - mit
 * ihm rechnet IC2 die Pulse in EU/t um (Puls * 5 * nuclear). Im Modpack 102,4.
 * Nur fuer die Anzeige im Tooltip; rechnen tut der Reaktor selbst.
 *
 * IC2 hat dafuer keine Schnittstelle, darum ueber seine Konfiguration
 * (MainConfig, ConfigUtil). Geht das nicht, gilt 1 wie ohne Aenderung.
 */
public final class NuclearConfig {

    private static float nuclear = Float.NaN;

    private NuclearConfig() {
    }

    public static float nuclear() {
        if (Float.isNaN(nuclear)) {
            nuclear = read();
        }
        return nuclear;
    }

    private static float read() {
        try {
            Object config = Class.forName("ic2.core.init.MainConfig").getMethod("get").invoke(null);
            Class<?> util = Class.forName("ic2.core.util.ConfigUtil");
            for (Method m : util.getMethods()) {
                if (m.getName().equals("getFloat") && m.getParameterCount() == 2
                        && m.getParameterTypes()[1] == String.class) {
                    Object value = m.invoke(null, config, "balance/energy/generator/nuclear");
                    if (value instanceof Float && (Float) value >= 0.0F) {
                        return (Float) value;
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // ohne Wert aus der Datei: wie ohne Aenderung
        }
        return 1.0F;
    }
}
