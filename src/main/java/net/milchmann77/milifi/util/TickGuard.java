package net.milchmann77.milifi.util;

import java.util.HashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Das Netz unter milifis Tick-Handlern: Geht in einem Tick etwas schief - etwa
 * weil eine andere Mod Unerwartetes ins OreDict oder in ihre Bloecke legt -,
 * soll das Spiel nicht abstuerzen. Der Fehler kommt ins Log, die ersten drei
 * Male mit allem, danach hoechstens einmal je Minute eine Zeile; der Handler
 * macht im naechsten Tick einfach weiter.
 */
public final class TickGuard {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Ab hier nur noch eine Zeile je Minute. */
    static final int FULL_REPORTS = 3;
    static final long QUIET_MILLIS = 60000L;

    private static final Map<String, int[]> COUNTS = new HashMap<String, int[]>();
    private static final Map<String, Long> LAST = new HashMap<String, Long>();

    private TickGuard() {
    }

    /** Ein Fehler in "what" (etwa "Geigerzaehler"). Gibt zurueck, ob er ins Log kam. */
    public static synchronized boolean fail(String what, Throwable error) {
        int[] count = COUNTS.get(what);
        if (count == null) {
            count = new int[1];
            COUNTS.put(what, count);
        }
        count[0]++;
        if (count[0] <= FULL_REPORTS) {
            LOG.error("{}: Fehler im Tick - milifi macht ohne Absturz weiter. Bitte melden:", what, error);
            return true;
        }
        long now = System.currentTimeMillis();
        Long last = LAST.get(what);
        if (last == null || now - last >= QUIET_MILLIS) {
            LAST.put(what, now);
            LOG.error("{}: weiter Fehler im Tick ({} bisher), zuletzt: {}", what, count[0], error.toString());
            return true;
        }
        return false;
    }

    /** Wie oft es in "what" schon schiefging. */
    public static synchronized int failures(String what) {
        int[] count = COUNTS.get(what);
        return count == null ? 0 : count[0];
    }
}
