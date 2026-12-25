package net.milchmann77.milifi.compat;

/**
 * ForgeEssentials: wie gross ein Grundstueck ist. Danach richten sich der Kaufpreis, das Geld
 * beim Loeschen (FE zahlt den berechneten Preis zurueck) und die Obergrenze je Spieler
 * (fe.economy.plot.limit.size).
 *
 * FE multipliziert Laenge, Hoehe und Breite als int und macht erst das Ergebnis zu long. Bei 256
 * Bloecken Hoehe fiel das nicht auf, mit Cubic Chunks schon (Preis: 1 je Kubikmeter):
 *   ab 2.147.483.648 m3  ist der Preis negativ - niemand kann sich das Grundstueck leisten
 *   ab 4.294.967.296 m3  faengt er wieder bei 0 an - 64 x 64 m, 1.048.576 m hoch, kostet nichts
 * Auch eine Kante allein laeuft ueber: 2.147.483.648 Bloecke Hoehe sind fuer FE -2.147.483.648,
 * doppelt so viele sind 0. Solche Ecken nimmt WorldEdit an (//pos1 mit Koordinaten).
 *
 * Deshalb zaehlt hier schon jede Kante als long. Reicht selbst das nicht (ab 9,2 Milliarden
 * km3), gilt Long.MAX_VALUE: unbezahlbar statt umsonst.
 *
 * core/PlotSizeTransformer ruft das aus FEs Klassen Plot und CommandPlot auf.
 */
public final class PlotSize {

    private PlotSize() {
    }

    /**
     * Bloecke zwischen zwei Ecken, beide gehoeren dazu. column: FEs Saeulen-Modus
     * (fe.economy.plot.column) - dort reicht ein Grundstueck immer von unten bis oben, und nur
     * die Flaeche zaehlt.
     */
    public static long blocks(int lowX, int lowY, int lowZ, int highX, int highY, int highZ, boolean column) {
        long area = times(edge(lowX, highX), edge(lowZ, highZ));
        return column ? area : times(area, edge(lowY, highY));
    }

    /** Was ein Spieler schon hat und was dazukommt - hoechstens Long.MAX_VALUE. */
    public static long plus(long used, long added) {
        return used > Long.MAX_VALUE - added ? Long.MAX_VALUE : used + added;
    }

    /**
     * Die Obergrenze aus den Rechten. Ist keine gesetzt, nimmt FE Integer.MAX_VALUE und meint
     * "keine" - mit richtig gerechneten Groessen waere das aber eine Grenze von 2,1 km3 fuer
     * alle Grundstuecke eines Spielers zusammen.
     */
    public static long limit(int configured) {
        return configured == Integer.MAX_VALUE ? Long.MAX_VALUE : configured;
    }

    /** 1 bis 2^32, nie 0. */
    private static long edge(int low, int high) {
        return Math.abs((long) high - low) + 1L;
    }

    /** a * b fuer a, b >= 1 - hoechstens Long.MAX_VALUE. */
    private static long times(long a, long b) {
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }
}
