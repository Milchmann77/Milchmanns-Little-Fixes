package net.milchmann77.milifi.util;

/**
 * Gehen zwei Gleisenden ineinander ueber? Fuer die Kilometrierung (util/Chainage) und die Faerbung des
 * Gleisbogenmessgeraets (compat/ir/TrackSpeedMap), seit 17.12.2026 abends.
 *
 * Immersive Railroading legt ein Gleis von Blockmitte zu Blockmitte: Die Kurve eines geraden Gleises der Laenge L ist
 * nur L - 1 lang, das Schienenmodell reicht an jedem Ende einen halben Block darueber hinaus. Legt man das naechste
 * Gleis im Block dahinter an, beginnt seine Kurve wieder in dessen Mitte - die beiden Kurven-Enden liegen also gut
 * einen Block auseinander (Gerade 1,0; Diagonale 1,07; nach einem Bogen 0,5 bis 1,4 und bis 0,4 seitlich), obwohl die
 * Schienen durchgehen. Bis 26w51 galten nur 0,8 Bloecke - die Kilometrierung blieb deshalb auf dem Gleisstueck, auf
 * dem man sie begonnen hatte.
 *
 * Jetzt: Zeigen die Enden in entgegengesetzte Richtungen (das Gleis geht weiter, cos 20 Grad), darf das andere Ende -
 * von beiden Seiten aus gesehen - bis AHEAD voraus oder bis BEHIND zurueck und bis SIDE seitlich liegen. Fehlt ein
 * ganzer Block Schiene (Luecke 2), ist es kein Uebergang mehr. Gleich gerichtete Enden (die beiden Zweige an einer
 * Weichenspitze) nur bis SAME. Senkrecht immer bis HEIGHT.
 */
public final class TrackJoin {

    /** Entgegengesetzt: so weit voraus, zurueck (Ueberlappung) und seitlich darf das andere Ende liegen (Bloecke). */
    public static final double AHEAD = 1.6;
    public static final double BEHIND = 0.75;
    public static final double SIDE = 0.75;
    /** Gleich gerichtet (Weichenspitze): hoechstens so weit auseinander (waagerecht). */
    public static final double SAME = 0.8;
    /** Hoechstens so viel Hoehenunterschied. */
    public static final double HEIGHT = 1.0;
    /** Richtungen gelten als entgegengesetzt bzw. gleich ab diesem Kosinus (20 Grad). */
    public static final double DIR = 0.94;
    /** So weit (waagerecht) kann ein Partner hoechstens liegen - fuer die Suche in einem Raster. */
    public static final double REACH = 1.8;

    private TrackJoin() {
    }

    /**
     * Die Luecke (Bloecke, gerade gemessen) zwischen Ende a und Ende b, oder NaN, wenn sie nicht ineinander uebergehen.
     * Je Ende der Punkt (x, y, z) und die waagerechte Richtung nach aussen (ox, oz, Laenge 1). same: auch gleich
     * gerichtete Enden (Weichenspitze).
     */
    public static double gap(double ax, double ay, double az, double aox, double aoz, double bx, double by, double bz,
            double box, double boz, boolean same) {
        double hx = bx - ax, hy = by - ay, hz = bz - az;
        if (Math.abs(hy) > HEIGHT) {
            return Double.NaN;
        }
        double gap = Math.sqrt(hx * hx + hy * hy + hz * hz);
        double dot = aox * box + aoz * boz;
        if (dot <= -DIR) {
            // von a aus gesehen und von b aus gesehen
            double along = hx * aox + hz * aoz;
            double side = Math.abs(hz * aox - hx * aoz);
            double back = -(hx * box + hz * boz);
            double sideB = Math.abs(hz * box - hx * boz);
            if (along < -BEHIND || along > AHEAD || side > SIDE || back < -BEHIND || back > AHEAD || sideB > SIDE) {
                return Double.NaN;
            }
            return gap;
        }
        if (same && dot >= DIR && hx * hx + hz * hz <= SAME * SAME) {
            return gap;
        }
        return Double.NaN;
    }
}
