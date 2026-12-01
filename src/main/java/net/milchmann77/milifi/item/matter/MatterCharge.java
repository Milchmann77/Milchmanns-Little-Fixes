package net.milchmann77.milifi.item.matter;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Alles rund um die Ladung, was fuer alle neun Werkzeuge gleich ist.
 *
 * Die Werkzeuge erben von verschiedenen Klassen aus ProjectE und koennen
 * deshalb keine gemeinsame Oberklasse haben - die gemeinsame Rechnung steht
 * hier und wird von jeder Klasse gerufen.
 */
public final class MatterCharge {

    /**
     * Wie weit die Schere die Tiere um den Spieler schert, in Bloecken.
     *
     * ProjectE verdoppelt die Reichweite mit jeder Ladung: 2 hoch (2 + Ladung),
     * also 32 Bloecke bei Roter Materie, 64 bei Magenta - und bei Fading mit
     * voller Ladung 131072. Die Config kann das deckeln (Standard 128 Bloecke);
     * 0 heisst ohne Deckel, dann sind die geladenen Chunks die Grenze. Gesucht
     * wird dabei nicht Chunk fuer Chunk wie bei ProjectE, sondern in der Liste
     * der geladenen Wesen - siehe ItemMatterShears.
     */
    public static int shearRange(int charge) {
        int range = charge >= 28 ? (1 << 30) : 1 << (2 + Math.max(0, charge));
        int cap = Milchmann77ConfigHandler.matterShearsRange;
        return cap > 0 ? Math.min(range, cap) : range;
    }

    private static final ThreadLocal<Integer> TEMPORARY_LIMIT = new ThreadLocal<Integer>();

    private MatterCharge() {
    }

    /** Die Ladungen des Werkzeugs, gedeckelt durch die Config (0 = kein Deckel). */
    public static int cap(int charges) {
        int max = Milchmann77ConfigHandler.matterToolMaxCharge;
        return max > 0 ? Math.min(charges, max) : charges;
    }

    /**
     * Die gespeicherte Ladung, nie hoeher als erlaubt - auch wenn der Deckel
     * in der Config erst gesenkt wurde, nachdem das Werkzeug geladen war.
     */
    public static int clamp(int stored, int max) {
        int limit = max;
        Integer temporary = TEMPORARY_LIMIT.get();
        if (temporary != null) {
            limit = Math.min(limit, temporary.intValue());
        }
        return Math.max(0, Math.min(stored, limit));
    }

    /** Fuer den Balken unter dem Werkzeug: voll heisst ungeladen, wie bei ProjectE. */
    public static double durability(int charge, int max) {
        return max <= 0 ? 1.0D : 1.0D - (double) charge / max;
    }

    /**
     * Fuehrt action mit einer vorlaeufig gedeckelten Ladung aus. So laesst sich
     * eine einzelne Faehigkeit von ProjectE bremsen, ohne sie nachzubauen.
     */
    public static void withLimit(int limit, Runnable action) {
        Integer before = TEMPORARY_LIMIT.get();
        TEMPORARY_LIMIT.set(Integer.valueOf(before == null ? limit : Math.min(limit, before.intValue())));
        try {
            action.run();
        } finally {
            if (before == null) {
                TEMPORARY_LIMIT.remove();
            } else {
                TEMPORARY_LIMIT.set(before);
            }
        }
    }
}
