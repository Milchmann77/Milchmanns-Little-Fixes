package net.milchmann77.milifi.util;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * Planet und Ringe des Endes fuer die Fernsicht von FarPlaneTwo (compat/cubic/EndFarGenerator): dieselbe Form wie beim
 * Erzeugen der Wuerfel (compat/cubic/EndPlanetGenerator), aber nicht Block fuer Block, sondern als Dichte an beliebigen
 * Punkten - ungefaehr der Abstand zur Oberflaeche in Bloecken, positiv innen, negativ aussen. Kugel um 0/0/0, Ringe als
 * Tori um die y-Achse mit der Mitte auf Y=0 (util/EndRings), Huegel und Krater aus util/Relief mit demselben Startwert.
 * Die Inseln von Vanilla und Ringe aus Endinseln kennt sie nicht. Haelt wie Relief Kacheln vor und ist darum nicht
 * threadsicher: je Thread eine. Ohne Klassen von Minecraft.
 */
public final class EndShape {

    /** Ein Kasten liegt ganz ausserhalb von Planet und Ringen. */
    public static final int OUTSIDE = EndRings.OUTSIDE;
    /** Ein Kasten liegt ganz innerhalb des Planeten oder eines Rings. */
    public static final int INSIDE = EndRings.INSIDE;
    /** Ein Kasten kann die Oberflaeche enthalten. */
    public static final int EDGE = EndRings.EDGE;

    /** Bis zu diesem Abstand der Stichproben kommen die Huegel aus dem Raster von Relief, genau wie beim Erzeugen. */
    private static final double GRID = 4.0D;

    private final double radius;
    /** false bei Ringen aus Endinseln (Config): Dann gibt es hier nur den Planeten. */
    private final boolean rings;
    private final double hills;
    @Nullable
    private final Relief relief;
    @Nullable
    private final Relief.Planet planet;
    /** So weit weicht der Planet hoechstens von der Kugel ab. */
    private final int planetBound;
    /** So weit weicht ein Ring hoechstens von seinem Torus ab - wie beim Erzeugen nach der Huegelhoehe der Config. */
    private final int ringBound;
    private final Map<Integer, Relief.Ring> ringReliefs = new HashMap<>();

    /**
     * seed: Startwert der Welt. radius, hills: Radius des Planeten und Huegelhoehe aus der Config. rings: massive
     * Ringe, sonst nur der Planet.
     */
    public EndShape(long seed, double radius, int hills, boolean rings) {
        this.radius = radius;
        this.rings = rings;
        this.hills = hills;
        this.relief = hills > 0 ? new Relief(seed) : null;
        this.planet = this.relief == null ? null : this.relief.planet(radius, Relief.planetHills(hills, radius));
        this.planetBound = this.planet == null ? 0 : this.planet.bound;
        this.ringBound = this.relief == null ? 0 : Relief.bound(hills);
    }

    /**
     * Dichte am Punkt (x, y, z), y relativ zum Aequator: ungefaehr der Abstand zur Oberflaeche in Bloecken, positiv
     * innen. Fuer einen Block seine Mitte nehmen, wie beim Erzeugen. spacing: Abstand der Stichproben in Bloecken.
     * Huegel und Krater nur nahe der Oberflaeche - weiter weg aendern sie das Vorzeichen nicht -, bei bis zu 4 Bloecken
     * Abstand aus dem Raster wie beim Erzeugen, darueber genau ueber dem Punkt.
     */
    public double density(double x, double y, double z, double spacing) {
        // so nah an der Oberflaeche liegen alle Ecken einer Zelle, durch die sie geht
        double margin = 2.0D * spacing;
        double best = this.radius - Math.sqrt(x * x + y * y + z * z);
        if (this.planet != null && Math.abs(best) <= this.planetBound + margin) {
            best += spacing <= GRID ? this.planet.height(x, y, z) : this.planet.heightDirect(x, y, z);
        }
        if (!this.rings) {
            return best;
        }
        // nur die Ringe um den Bereich, in den der Punkt faellt: Huegel reichen nie ueber die Leere dazwischen
        double rho = Math.sqrt(x * x + z * z);
        int index = EndRings.ringIndex(rho);
        for (int ring = Math.max(1, index - 1); ring <= index + 1; ring++) {
            double radial = rho - EndRings.ringCenter(ring);
            double value = EndRings.ringTube(ring) - Math.sqrt(radial * radial + y * y);
            if (value + this.ringBound <= best) {
                continue;
            }
            Relief.Ring relief = this.ringRelief(ring);
            if (relief != null && Math.abs(value) <= relief.bound + margin) {
                value += spacing <= GRID ? relief.height(x, y, z) : relief.heightDirect(x, y, z);
            }
            best = Math.max(best, value);
        }
        return best;
    }

    /**
     * Wie liegt der Kasten von (x0, y0, z0) bis (x1, y1, z1) zur Form, y relativ zum Aequator? INSIDE oder OUTSIDE:
     * ganz innen oder ganz aussen, auch mit den hoechsten Huegeln und tiefsten Kratern - dann hat er keine Oberflaeche.
     * EDGE: vielleicht.
     */
    public int classify(double x0, double y0, double z0, double x1, double y1, double z1) {
        double nearX = nearest(x0, x1);
        double nearY = nearest(y0, y1);
        double nearZ = nearest(z0, z1);
        double farX = farthest(x0, x1);
        double farY = farthest(y0, y1);
        double farZ = farthest(z0, z1);
        double inner = this.radius - this.planetBound;
        if (inner > 0.0D && farX * farX + farY * farY + farZ * farZ <= inner * inner) {
            return INSIDE;
        }
        double outer = this.radius + this.planetBound;
        boolean edge = nearX * nearX + nearY * nearY + nearZ * nearZ <= outer * outer;
        if (!this.rings) {
            return edge ? EDGE : OUTSIDE;
        }
        double nearRho = Math.sqrt(nearX * nearX + nearZ * nearZ);
        double farRho = Math.sqrt(farX * farX + farZ * farZ);
        int first = Math.max(1, EndRings.ringIndex(Math.max(0.0D, nearRho - this.ringBound)));
        int last = EndRings.ringIndex(farRho + this.ringBound);
        for (int ring = first; ring <= last; ring++) {
            double center = EndRings.ringCenter(ring);
            double tube = EndRings.ringTube(ring);
            double inR = Math.max(Math.abs(nearRho - center), Math.abs(farRho - center));
            double core = tube - this.ringBound;
            if (core > 0.0D && inR * inR + farY * farY <= core * core) {
                return INSIDE;
            }
            double outR = Math.max(0.0D, Math.max(nearRho - center, center - farRho));
            double hull = tube + this.ringBound;
            if (outR * outR + nearY * nearY <= hull * hull) {
                edge = true;
            }
        }
        return edge ? EDGE : OUTSIDE;
    }

    /** Huegel und Krater von Ring k wie beim Erzeugen; null, wenn er rund ist. */
    @Nullable
    private Relief.Ring ringRelief(int ring) {
        if (this.relief == null) {
            return null;
        }
        Relief.Ring relief = this.ringReliefs.get(ring);
        if (relief == null && !this.ringReliefs.containsKey(ring)) {
            double tube = EndRings.ringTube(ring);
            relief = this.relief.ring(EndRings.ringCenter(ring), tube, Relief.ringHills(this.hills, tube));
            this.ringReliefs.put(ring, relief);
        }
        return relief;
    }

    /** Kleinster Betrag zwischen low und high. */
    private static double nearest(double low, double high) {
        return low <= 0.0D && high >= 0.0D ? 0.0D : Math.min(Math.abs(low), Math.abs(high));
    }

    /** Groesster Betrag zwischen low und high. */
    private static double farthest(double low, double high) {
        return Math.max(Math.abs(low), Math.abs(high));
    }
}
