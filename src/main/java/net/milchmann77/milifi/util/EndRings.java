package net.milchmann77.milifi.util;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Das Ende wie in Minecraft 1.14 bis 26.2: Ab 370.728 Bloecken vom Mittelpunkt hoeren die aeusseren Inseln auf, weiter
 * draussen wechseln sich Inseln und Leere in Ringen ab (MC-159283, in 26.3 Snapshot 6 behoben).
 * <p>
 * In den neueren Versionen kommt der Abstand zur Hauptinsel aus x * x + z * z in int (x, z in Zellen zu 8 Bloecken). Ab
 * 8 * sqrt(2^31) Bloecken laeuft die Summe ins Negative, die Wurzel daraus ist NaN, und NaN macht das Gelaende zu Luft:
 * Alle Vergleiche mit NaN sind falsch, die Dichte wird nie groesser als 0. Ab 8 * sqrt(2^32) = 524.288 Bloecken ist die
 * Summe wieder positiv und die Inseln kommen zurueck, bis sie bei 8 * sqrt(1,5 * 2^32) wieder kippt, und so weiter in immer
 * schmaleren Ringen. 1.12.2 rechnet an der Stelle mit float und kennt darum keine Ringe. core/EndTransformer laesst
 * ChunkGeneratorEnd.getIslandHeightValue den Abstand ueber {@link #mainIslandDistance} holen, wieder mit int.
 * <p>
 * Ist das Ende eine Cubic-Chunks-Welt, wird daraus ein Planet mit Ringen (compat/cubic/EndPlanetGenerator). Die Masse
 * dafuer stehen hier, ohne Klassen von Minecraft oder Cubic Chunks.
 */
public final class EndRings {

    /** 8 * sqrt(2^31): Bis hier reichen die aeusseren Inseln, danach kommt die erste Leere. */
    public static final double RINGS_FROM = 8.0D * Math.sqrt(2147483648.0D);
    /** 8 * sqrt(2^32): Ring k (ab 1) reicht von UNIT * sqrt(k) bis UNIT * sqrt(k + 1/2), dahinter ist Leere. */
    public static final double UNIT = 8.0D * 65536.0D;

    /**
     * So weit nach oben und unten muss die Welt im Ende reichen, damit der dickste Ring (k = 1) ganz hineinpasst: Sein
     * Querschnitt hat fast 58.916 Bloecke Radius um Y=0. Auf Wuerfel gerundet, wie Cubic Chunks die Hoehe speichert.
     */
    public static final int WORLD_HEIGHT = (((int) Math.floor(ringTube(1) - 0.5D) + 1 + 15) >> 4) << 4;

    /** Woraus die Ringe bestehen (Config). */
    public enum Fill {
        /** ein durchgehender Torus aus Endstein */
        SOLID,
        /** schwebende Endinseln, die den Torus in allen Hoehen fuellen */
        ISLANDS
    }

    /** Ein Wuerfel liegt ganz ausserhalb eines Koerpers. */
    public static final int OUTSIDE = 0;
    /** Ein Wuerfel liegt ganz innerhalb. */
    public static final int INSIDE = 1;
    /** Ein Wuerfel liegt teils innen, teils aussen: Block fuer Block pruefen. */
    public static final int EDGE = 2;

    private EndRings() {
    }

    /**
     * Statt MathHelper.sqrt(f * f + f1 * f1) am Anfang von getIslandHeightValue: der Abstand zum Mittelpunkt in Zellen,
     * mit dem Ueberlauf von 1.14 bis 26.2.
     *
     * @param vanilla was 1.12.2 an die Wurzel gibt, der quadrierte Abstand als float
     */
    public static float mainIslandDistance(float vanilla, int chunkX, int chunkZ, int cellX, int cellZ) {
        if (!Milchmann77ConfigHandler.endRings) {
            return (float) Math.sqrt(vanilla);
        }
        int x = chunkX * 2 + cellX;
        int z = chunkZ * 2 + cellZ;
        return (float) Math.sqrt((float) (x * x + z * z)); // Ueberlauf gewollt
    }

    /** In wessen Bereich ein waagerechter Abstand faellt: k fuer Ring k und die Leere dahinter, 0 innerhalb von UNIT. */
    public static int ringIndex(double distance) {
        double units = distance / UNIT;
        return (int) Math.floor(units * units);
    }

    /** Waagerechter Abstand der Mitte des Querschnitts von Ring k. */
    public static double ringCenter(int ring) {
        return UNIT * (Math.sqrt(ring) + Math.sqrt(ring + 0.5D)) / 2.0D;
    }

    /** Radius des kreisrunden Querschnitts von Ring k: halb so viel, wie der Ring breit ist. */
    public static double ringTube(int ring) {
        return UNIT * (Math.sqrt(ring + 0.5D) - Math.sqrt(ring)) / 2.0D;
    }

    /** Naechste Blockmitte eines Wuerfels in einer Richtung, gemessen von 0; min ist die kleinste Blockkoordinate. */
    public static double nearest(int min) {
        double low = min + 0.5D;
        double high = min + 15.5D;
        return low <= 0.0D && high >= 0.0D ? 0.0D : Math.min(Math.abs(low), Math.abs(high));
    }

    /** Fernste Blockmitte eines Wuerfels in einer Richtung, gemessen von 0. */
    public static double farthest(int min) {
        return Math.max(Math.abs(min + 0.5D), Math.abs(min + 15.5D));
    }

    /**
     * Wie liegt ein Wuerfel (kleinste Blockkoordinaten x, y, z) zur Kugel um (0, centerY, 0)? Gemessen an den Blockmitten.
     */
    public static int sphere(int x, int y, int z, double centerY, double radius) {
        double nearX = nearest(x);
        double nearY = nearest(y, centerY);
        double nearZ = nearest(z);
        if (nearX * nearX + nearY * nearY + nearZ * nearZ > radius * radius) {
            return OUTSIDE;
        }
        double farX = farthest(x);
        double farY = farthest(y, centerY);
        double farZ = farthest(z);
        return farX * farX + farY * farY + farZ * farZ <= radius * radius ? INSIDE : EDGE;
    }

    /**
     * Wie liegt ein Wuerfel zu einem Ring um die y-Achse, dessen Querschnitt ein Kreis mit Radius tube um (center,
     * centerY) ist? near und far: waagerechter Abstand der naechsten und fernsten Blockmitte des Wuerfels zur y-Achse.
     */
    public static int torus(double near, double far, int y, double centerY, double center, double tube) {
        double outR = Math.max(0.0D, Math.max(near - center, center - far));
        double outY = nearest(y, centerY);
        if (outR * outR + outY * outY > tube * tube) {
            return OUTSIDE;
        }
        double inR = Math.max(Math.abs(near - center), Math.abs(far - center));
        double inY = farthest(y, centerY);
        return inR * inR + inY * inY <= tube * tube ? INSIDE : EDGE;
    }

    /** Liegt die Blockmitte (Abstand distance zur y-Achse, Hoehe y + 0,5) im Querschnitt? */
    public static boolean inTube(double distance, int y, double centerY, double center, double tube) {
        double r = distance - center;
        double h = y + 0.5D - centerY;
        return r * r + h * h <= tube * tube;
    }

    private static double nearest(int min, double center) {
        double low = min + 0.5D - center;
        double high = min + 15.5D - center;
        return low <= 0.0D && high >= 0.0D ? 0.0D : Math.min(Math.abs(low), Math.abs(high));
    }

    private static double farthest(int min, double center) {
        return Math.max(Math.abs(min + 0.5D - center), Math.abs(min + 15.5D - center));
    }
}
