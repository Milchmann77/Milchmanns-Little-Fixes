package net.milchmann77.milifi.util;

import java.util.Arrays;

/**
 * Geschwindigkeitsstufen entlang eines Gleisbogens - fuer die Faerbung des Gleisbogenmessgeraets
 * (compat/ir/TrackSpeedMap, gezeichnet von client/TrackSpeedOverlay). Ohne Minecraft und Immersive
 * Railroading.
 *
 * Erlaubt ist v = Wurzel(a / k) bei der Kruemmung k (1 / Radius) und der Querbeschleunigung a, wie bei
 * der Anzeige des Messgeraets (CurveRadius.speed). Die Stufe ist v in km/h, abgerundet auf STEP km/h:
 * 22 km/h ist Stufe 2 ("20"), 78 km/h Stufe 7 ("70"). Ab der gruenen Geschwindigkeit ist alles eine
 * Stufe (Levels.green) - dort setzt der Bogen keine Grenze mehr, eine Gerade ohnehin nicht.
 *
 * Die Grenzen sind genau: Stufe s gilt, solange k hoechstens a / (s * STEP / 3,6)^2 ist. split tastet
 * die Kurve ab, sucht zwischen den Stuetzstellen nach Kruemmungsspitzen (eine kurze, engere Stelle darf
 * nie verschwinden) und halbiert an jedem Stufenwechsel das Intervall, bis t auf double genau ist.
 *
 * settle fasst danach entlang eines ganzen Gleiszugs zusammen, nur in eine Richtung: Ein Abschnitt, der
 * schneller ist als beide Nachbarn und kuerzer als minLength, bekommt die Stufe des schnelleren der
 * beiden Nachbarn - kein Zug beschleunigt fuer ein paar Meter und bremst gleich wieder. Langsamere
 * Abschnitte bleiben immer, wie kurz sie auch sind, und keine Grenze verschiebt sich.
 */
public final class SpeedRuns {

    /** km/h je Stufe. */
    public static final int STEP = 10;
    /** Unter dieser Geschwindigkeit (km/h) ist alles rot. */
    static final int RED_KMH = 20;

    private SpeedRuns() {
    }

    /** Die Stufen fuer eine Querbeschleunigung (m/s^2) und die Geschwindigkeit, ab der es gruen ist (km/h). */
    public static final class Levels {
        /** Diese und alle schnelleren Stufen sind eine: gruen, ohne Zahl. */
        public final int green;
        /** limit[s]: groesste Kruemmung (1/Bloecke), bei der Stufe s noch gilt; limit[0] unendlich. */
        private final double[] limit;

        public Levels(double lateral, int greenKmh) {
            green = Math.max(1, greenKmh / STEP);
            limit = new double[green + 1];
            limit[0] = Double.POSITIVE_INFINITY;
            double a = lateral > 0 ? lateral : 0;
            for (int s = 1; s <= green; s++) {
                double v = s * STEP / 3.6;
                limit[s] = a / (v * v);
            }
        }

        /** Stufe bei der Kruemmung k: green ohne Bogen, 0 an einem Knick. NaN zaehlt als Knick. */
        public int level(double k) {
            if (k != k) {
                return 0;
            }
            if (k <= 0) {
                return green;
            }
            int lo = 0, hi = green;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                if (k <= limit[mid]) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            return lo;
        }

        /** Groesste Kruemmung, bei der Stufe s (1 bis green) noch gilt - die Schwelle zwischen s - 1 und s. */
        public double limit(int s) {
            return limit[s];
        }
    }

    /** Ein Gleisbogen in Stuecken gleicher Stufe: Stueck i reicht von t[i] bis t[i + 1] und hat level[i]. */
    public static final class Split {
        public final double[] t;
        public final int[] level;

        Split(double[] t, int[] level) {
            this.t = t;
            this.level = level;
        }
    }

    /** Ein Stueck ohne Bogen: von 0 bis 1 gruen. */
    public static Split straight(Levels lv) {
        return new Split(new double[] {0, 1}, new int[] {lv.green});
    }

    /** Teilt die Kurve c in Stuecke gleicher Stufe. samples: so viele Stuetzstellen (mindestens 2). */
    public static Split split(CurveRadius c, Levels lv, int samples) {
        int n = Math.max(2, samples);
        double[] t = new double[n + 1 + n];
        double[] k = new double[t.length];
        for (int i = 0; i <= n; i++) {
            t[i] = (double) i / n;
            k[i] = c.curvature(t[i]);
        }
        // Spitzen zwischen den Stuetzstellen: liegt dort eine langsamere Stufe, kommt die Spitze dazu
        int m = n + 1;
        for (int i = 1; i < n; i++) {
            if (k[i] >= k[i - 1] && k[i] >= k[i + 1] && (k[i] > k[i - 1] || k[i] > k[i + 1])) {
                double tp = c.peak(t[i - 1], t[i + 1]);
                double kp = c.curvature(tp);
                if (lv.level(kp) < lv.level(k[i])) {
                    t[m] = tp;
                    k[m] = kp;
                    m++;
                }
            }
        }
        if (m > n + 1) {
            Integer[] order = new Integer[m];
            for (int i = 0; i < m; i++) {
                order[i] = i;
            }
            final double[] tt = t;
            Arrays.sort(order, (x, y) -> Double.compare(tt[x], tt[y]));
            double[] t2 = new double[m];
            double[] k2 = new double[m];
            for (int i = 0; i < m; i++) {
                t2[i] = t[order[i]];
                k2[i] = k[order[i]];
            }
            t = t2;
            k = k2;
        }
        double[] bt = new double[16];
        int[] bl = new int[16];
        int count = 0;
        int cur = lv.level(k[0]);
        for (int i = 1; i < m; i++) {
            int next = lv.level(k[i]);
            double lo = t[i - 1];
            while (cur != next) {
                boolean slower = next < cur;
                // Schwelle zwischen s - 1 und s
                int s = slower ? cur : cur + 1;
                double at = cross(c, lv.limit(s), lo, t[i], slower);
                if (count + 1 >= bt.length) {
                    bt = Arrays.copyOf(bt, bt.length * 2);
                    bl = Arrays.copyOf(bl, bl.length * 2);
                }
                bl[count] = cur;
                bt[++count] = at;
                cur = slower ? cur - 1 : cur + 1;
                lo = at;
            }
        }
        bl[count] = cur;
        double[] bounds = Arrays.copyOf(bt, count + 2);
        bounds[0] = 0;
        bounds[count + 1] = 1;
        return new Split(bounds, Arrays.copyOf(bl, count + 1));
    }

    /**
     * Wo auf [a, b] die Kruemmung die Schwelle limit kreuzt. slower: bei a hoechstens limit, bei b darueber
     * (sonst umgekehrt). Halbiert, bis sich t in double nicht mehr teilen laesst.
     */
    static double cross(CurveRadius c, double limit, double a, double b, boolean slower) {
        for (int i = 0; i < 1100; i++) {
            double mid = 0.5 * (a + b);
            if (mid <= a || mid >= b) {
                break;
            }
            boolean over = c.curvature(mid) > limit;
            if (over == slower) {
                b = mid;
            } else {
                a = mid;
            }
        }
        return 0.5 * (a + b);
    }

    /**
     * Fasst die Stuecke eines Gleiszugs zusammen. level und length (Bloecke): die Stuecke der Reihe nach;
     * cyclic: ein geschlossener Ring. Gibt die gezeigte Stufe je Stueck zurueck - nie hoeher als level.
     * Ein Abschnitt (Stuecke gleicher Stufe am Stueck), der schneller ist als beide Nachbarn und kuerzer als
     * minLength, bekommt die Stufe des schnelleren Nachbarn; der kuerzeste zuerst, bis keiner mehr passt.
     */
    public static int[] settle(int[] level, double[] length, boolean cyclic, double minLength) {
        int n = level.length;
        int[] out = level.clone();
        if (n < 2 || !(minLength > 0)) {
            return out;
        }
        int[] start = new int[n];
        int[] end = new int[n];
        while (true) {
            int r = 0;
            for (int i = 0; i < n; r++) {
                int j = i;
                while (j + 1 < n && out[j + 1] == out[i]) {
                    j++;
                }
                start[r] = i;
                end[r] = j;
                i = j + 1;
            }
            // im Ring gehoeren erstes und letztes zusammen, wenn sie dieselbe Stufe haben
            boolean wrap = cyclic && r > 1 && out[0] == out[n - 1];
            int runs = wrap ? r - 1 : r;
            if (runs < (cyclic ? 2 : 3)) {
                return out;
            }
            int best = -1;
            int bestTo = 0;
            double bestLength = minLength;
            for (int q = 0; q < runs; q++) {
                int left, right;
                if (cyclic) {
                    left = out[start[(q - 1 + runs) % runs]];
                    right = out[start[(q + 1) % runs]];
                } else {
                    if (q == 0 || q == runs - 1) {
                        continue;
                    }
                    left = out[start[q - 1]];
                    right = out[start[q + 1]];
                }
                int own = out[start[q]];
                if (own <= left || own <= right) {
                    continue;
                }
                double len = 0;
                for (int i = start[q]; i <= end[q]; i++) {
                    len += length[i];
                }
                if (wrap && q == 0) {
                    for (int i = start[r - 1]; i <= end[r - 1]; i++) {
                        len += length[i];
                    }
                }
                if (len < bestLength) {
                    best = q;
                    bestLength = len;
                    bestTo = Math.max(left, right);
                }
            }
            if (best < 0) {
                return out;
            }
            for (int i = start[best]; i <= end[best]; i++) {
                out[i] = bestTo;
            }
            if (wrap && best == 0) {
                for (int i = start[r - 1]; i <= end[r - 1]; i++) {
                    out[i] = bestTo;
                }
            }
        }
    }

    /** Wo in einem Abschnitt der Laenge len (Bloecke) Zahlen stehen: Abstand vom Anfang. */
    public static double[] labels(double len) {
        if (!(len > 0)) {
            return new double[0];
        }
        if (len <= 12) {
            return new double[] {len / 2};
        }
        double first = 4, last = len - 4;
        int n = Math.max(2, (int) Math.ceil((last - first) / 48) + 1);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            out[i] = first + (last - first) * i / (n - 1);
        }
        return out;
    }

    /** Die Zahl einer Stufe, wie sie am Gleis steht ("20"); leer, wenn sie gruen ist. */
    public static String text(int level, int green) {
        return level >= green ? "" : Integer.toString(level * STEP);
    }

    /** Farbe einer Stufe (0xRRGGBB): rot bis 20 km/h, ueber gelb zu gruen ab der gruenen Stufe. */
    public static int color(int level, int green) {
        double f;
        int span = green * STEP - RED_KMH;
        if (level >= green) {
            f = 1;
        } else if (span <= 0) {
            f = 0;
        } else {
            f = Math.max(0, Math.min(1, (level * STEP - RED_KMH) / (double) span));
        }
        double hue = 120 * f;
        double r = hue <= 60 ? 1 : (120 - hue) / 60;
        double g = hue >= 60 ? 1 : hue / 60;
        return ((int) Math.round(r * 255) << 16) | ((int) Math.round(g * 255) << 8);
    }
}
