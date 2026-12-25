package net.milchmann77.milifi.compat;

import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * FarPlane 2 (0.0.1.739), eine Kachel bei einem Spieler abmelden (AbstractTrackerManager.stopTracking): Gibt
 * es fuer die Position gar keinen Eintrag, ist der Spieler dort auch nicht angemeldet - es gibt nichts zu tun.
 * FP2 warf stattdessen "cannot remove player ... from non-existent tracking entry", und der Server stuerzte ab
 * (crash-2026-12-21_01.56.31-server.txt). core/FarPlaneTrackingTransformer schliesst die Luecke im Tracker,
 * durch die das passierte, und laesst FP2 hier zusaetzlich herkommen statt zu werfen.
 */
public final class FarPlaneTracking {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So oft steht es hoechstens im Log. */
    static final int MAX_REPORTS = 5;

    private static final AtomicInteger SEEN = new AtomicInteger();

    private FarPlaneTracking() {
    }

    /** Aus $2State.apply, wenn der Eintrag fehlt: nichts abzumelden - die ersten Male ins Log. */
    public static void missingEntry(Object tracker, Object pos) {
        int seen = SEEN.incrementAndGet();
        if (seen <= MAX_REPORTS) {
            LOG.warn("FarPlane 2: {} war fuer {} nicht angemeldet - nichts abzumelden (sonst Absturz \"non-existent"
                    + " tracking entry\").{}", pos, tracker,
                    seen == MAX_REPORTS ? " Weitere Faelle stehen nicht mehr im Log." : "");
        }
    }

    /** Wie oft es vorkam. */
    public static int seen() {
        return SEEN.get();
    }
}
