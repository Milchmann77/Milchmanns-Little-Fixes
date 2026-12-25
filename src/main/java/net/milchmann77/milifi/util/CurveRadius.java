package net.milchmann77.milifi.util;

/**
 * Kruemmungsradius einer kubischen Bezierkurve in der Waagerechten - so legt Immersive Railroading
 * seine Gleisboegen an (CubicCurve: Anfang P0, Kontrollpunkte P1 und P2, Ende P3), die
 * "normalen" Kurven (TURN, eine Bezierkurve, die einen Kreisbogen annaehert) genauso wie die
 * freien Kurven (CUSTOM).
 *
 *   B(t)   = (1-t)^3 P0 + 3 (1-t)^2 t P1 + 3 (1-t) t^2 P2 + t^3 P3
 *   B'(t)  = 3 [(1-t)^2 (P1-P0) + 2 (1-t) t (P2-P1) + t^2 (P3-P2)]
 *   B''(t) = 6 [(1-t) (P2 - 2 P1 + P0) + t (P3 - 2 P2 + P1)]
 *   k(t)   = |x' z'' - z' x''| / (x'^2 + z'^2)^(3/2),   r(t) = 1 / k(t)
 *
 * Nur x und z zaehlen: Eine Steigung macht aus dem Bogen keine engere Kurve, und die Fliehkraft
 * wirkt waagerecht. Der kleinste Radius gehoert zur groessten Kruemmung: minRadius tastet die Kurve
 * in SAMPLES Schritten ab und sucht um den groessten Wert mit dem goldenen Schnitt bis auf die
 * Rechengenauigkeit von double nach. Eine Bezierkurve dritten Grades hat hoechstens wenige
 * Kruemmungsspitzen, die Abtastung findet die groesste sicher.
 *
 * Laengen in Bloecken (= Metern). Ohne Minecraft und Immersive Railroading - die Zahlen kommen
 * aus compat/ir/TrackGeometry.
 */
public final class CurveRadius {

    static final int SAMPLES = 1024;
    private static final int REFINE = 120;
    private static final double GOLDEN = (Math.sqrt(5) - 1) / 2;

    public final double x0, z0, x1, z1, x2, z2, x3, z3;

    public CurveRadius(double x0, double z0, double x1, double z1, double x2, double z2, double x3, double z3) {
        this.x0 = x0;
        this.z0 = z0;
        this.x1 = x1;
        this.z1 = z1;
        this.x2 = x2;
        this.z2 = z2;
        this.x3 = x3;
        this.z3 = z3;
    }

    public double x(double t) {
        double u = 1 - t;
        return u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3;
    }

    public double z(double t) {
        double u = 1 - t;
        return u * u * u * z0 + 3 * u * u * t * z1 + 3 * u * t * t * z2 + t * t * t * z3;
    }

    /** Kruemmung (1 / Radius) bei t, nie negativ. 0 auf einem geraden Stueck, unendlich an einer Spitze. */
    public double curvature(double t) {
        double u = 1 - t;
        double dx = 3 * (u * u * (x1 - x0) + 2 * u * t * (x2 - x1) + t * t * (x3 - x2));
        double dz = 3 * (u * u * (z1 - z0) + 2 * u * t * (z2 - z1) + t * t * (z3 - z2));
        double ddx = 6 * (u * (x2 - 2 * x1 + x0) + t * (x3 - 2 * x2 + x1));
        double ddz = 6 * (u * (z2 - 2 * z1 + z0) + t * (z3 - 2 * z2 + z1));
        double speed2 = dx * dx + dz * dz;
        double cross = Math.abs(dx * ddz - dz * ddx);
        if (speed2 <= 0) {
            return cross > 0 ? Double.POSITIVE_INFINITY : 0;
        }
        return cross / (speed2 * Math.sqrt(speed2));
    }

    /** Radius bei t in Bloecken; Double.POSITIVE_INFINITY auf einem geraden Stueck. */
    public double radius(double t) {
        double k = curvature(t);
        return k > 0 ? 1 / k : Double.POSITIVE_INFINITY;
    }

    /** Richtung der Kurve bei t (Einheitsvektor {x, z} in Richtung wachsender t); {0, 0} an einer Spitze. */
    public double[] tangent(double t) {
        double u = 1 - t;
        double dx = 3 * (u * u * (x1 - x0) + 2 * u * t * (x2 - x1) + t * t * (x3 - x2));
        double dz = 3 * (u * u * (z1 - z0) + 2 * u * t * (z2 - z1) + t * t * (z3 - z2));
        double len = Math.sqrt(dx * dx + dz * dz);
        return len > 0 ? new double[] {dx / len, dz / len} : new double[] {0, 0};
    }

    /**
     * Einheitsvektor {x, z} bei t quer zur Kurve zum Mittelpunkt des Bogens hin (nach innen);
     * {0, 0} auf einem geraden Stueck. Nach aussen fliegt, was zu schnell ist.
     */
    public double[] inward(double t) {
        double u = 1 - t;
        double dx = 3 * (u * u * (x1 - x0) + 2 * u * t * (x2 - x1) + t * t * (x3 - x2));
        double dz = 3 * (u * u * (z1 - z0) + 2 * u * t * (z2 - z1) + t * t * (z3 - z2));
        double ddx = 6 * (u * (x2 - 2 * x1 + x0) + t * (x3 - 2 * x2 + x1));
        double ddz = 6 * (u * (z2 - 2 * z1 + z0) + t * (z3 - 2 * z2 + z1));
        double len = Math.sqrt(dx * dx + dz * dz);
        double cross = dx * ddz - dz * ddx;
        if (len <= 0 || cross == 0) {
            return new double[] {0, 0};
        }
        double tx = dx / len, tz = dz / len;
        // cross > 0: der Bogen dreht von x nach z, der Mittelpunkt liegt auf der Seite (-tz, tx)
        return cross > 0 ? new double[] {-tz, tx} : new double[] {tz, -tx};
    }

    /** Kleinster Radius ueber die ganze Kurve: {Radius, t}. Radius unendlich, wenn sie gerade ist. */
    public double[] minRadius() {
        int best = 0;
        double bestK = -1;
        for (int i = 0; i <= SAMPLES; i++) {
            double k = curvature((double) i / SAMPLES);
            if (k > bestK) {
                bestK = k;
                best = i;
            }
        }
        if (Double.isInfinite(bestK)) {
            return new double[] {0, (double) best / SAMPLES};
        }
        double lo = Math.max(0, best - 1) / (double) SAMPLES;
        double hi = Math.min(SAMPLES, best + 1) / (double) SAMPLES;
        double t = maximize(lo, hi);
        double k = curvature(t);
        if (k < bestK) {
            t = (double) best / SAMPLES;
            k = bestK;
        }
        return new double[] {k > 0 ? 1 / k : Double.POSITIVE_INFINITY, t};
    }

    /** t des Kurvenpunkts, der (x, z) am naechsten liegt. */
    public double closest(double x, double z) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        int n = 256;
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            double d = dist2(t, x, z);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        double lo = Math.max(0, best - 1) / (double) n;
        double hi = Math.min(n, best + 1) / (double) n;
        // naechster Punkt = groesstes -Abstand^2
        double a = lo, b = hi;
        double c = b - GOLDEN * (b - a), d = a + GOLDEN * (b - a);
        double fc = -dist2(c, x, z), fd = -dist2(d, x, z);
        for (int i = 0; i < REFINE && b - a > 1e-15; i++) {
            if (fc > fd) {
                b = d;
                d = c;
                fd = fc;
                c = b - GOLDEN * (b - a);
                fc = -dist2(c, x, z);
            } else {
                a = c;
                c = d;
                fc = fd;
                d = a + GOLDEN * (b - a);
                fd = -dist2(d, x, z);
            }
        }
        double t = (a + b) / 2;
        return dist2(t, x, z) <= bestD ? t : (double) best / n;
    }

    /** Waagerechter Abstand von (x, z) zum Kurvenpunkt bei t. */
    public double distance(double t, double x, double z) {
        return Math.sqrt(dist2(t, x, z));
    }

    private double dist2(double t, double x, double z) {
        double dx = x(t) - x, dz = z(t) - z;
        return dx * dx + dz * dz;
    }

    /**
     * t mit der groessten Kruemmung auf [lo, hi] (goldener Schnitt, Raender eingeschlossen) - fuer eine
     * Kruemmungsspitze zwischen zwei Stuetzstellen (util/SpeedRuns).
     */
    public double peak(double lo, double hi) {
        return maximize(lo, hi);
    }

    /** Goldener Schnitt auf [lo, hi]: t mit der groessten Kruemmung. */
    private double maximize(double lo, double hi) {
        double a = lo, b = hi;
        double c = b - GOLDEN * (b - a), d = a + GOLDEN * (b - a);
        double fc = curvature(c), fd = curvature(d);
        for (int i = 0; i < REFINE && b - a > 1e-15; i++) {
            if (fc > fd) {
                b = d;
                d = c;
                fd = fc;
                c = b - GOLDEN * (b - a);
                fc = curvature(c);
            } else {
                a = c;
                c = d;
                fc = fd;
                d = a + GOLDEN * (b - a);
                fd = curvature(d);
            }
        }
        // Rand pruefen: die Kruemmungsspitze kann genau am Anfang oder Ende liegen
        double t = (a + b) / 2;
        double best = curvature(t);
        if (curvature(lo) > best) {
            t = lo;
            best = curvature(lo);
        }
        if (curvature(hi) > best) {
            t = hi;
        }
        return t;
    }

    /** Empfohlene Hoechstgeschwindigkeit in m/s fuer einen Radius (Bloecke = Meter) bei der erlaubten Querbeschleunigung. */
    public static double speed(double radius, double lateralAcceleration) {
        if (Double.isInfinite(radius)) {
            return Double.POSITIVE_INFINITY;
        }
        return Math.sqrt(Math.max(0, radius) * Math.max(0, lateralAcceleration));
    }
}
