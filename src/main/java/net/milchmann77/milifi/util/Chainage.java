package net.milchmann77.milifi.util;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Kilometrierung auf einem Gleisnetz (Gleisbogenmessgeraet, seit 17.12.2026): die Entfernung jeder Stelle vom
 * Nullpunkt, entlang der Gleise, in alle Richtungen - durch Weichen in jeden Zweig. Nur Rechnung, ohne Minecraft;
 * die Gleise kommen als Linien (compat/ir/TrackChainage), gezeichnet wird in client/TrackChainageOverlay.
 *
 * Netz: Jede Linie hat zwei Enden. Gehen zwei Enden ineinander ueber (util/TrackJoin: das Gleis geht weiter, auch
 * ueber die gut 1 Block grosse Luecke zwischen zwei hintereinander gelegten Gleisen von Immersive Railroading - oder
 * die beiden Zweige an einer Weichenspitze), sind sie verbunden; die Luecke zaehlt mit. Gleise, die nur quer
 * aneinanderstossen, nicht.
 * Kuerzeste Wege (Dijkstra) vom Nullpunkt und von gemerkten Enden (Known): Der Client kennt nur geladene Gleise -
 * was einmal gerechnet ist, bleibt gemerkt, so waechst die Kilometrierung mit, wenn man die Strecke abfaehrt.
 *
 * Auf einer Linie ist die Entfernung stueckweise linear mit Steigung 1: von ihrem Anfang aus, von ihrem Ende aus,
 * und auf der Linie des Nullpunkts von ihm aus - jeweils die kleinste (at). Laengen in Bloecken = Metern.
 */
public final class Chainage {

    /** So nah (waagerecht) liegt der Nullpunkt an der Mitte seiner Linie (er wurde auf sie gesetzt). */
    static final double ORIGIN_XZ = 0.05;
    static final double ORIGIN_Y = 1.0;
    /** Gemerkte Enden auf 1/16 Block gerundet. */
    static final double GRID = 16;
    /** Eine Luecke zwischen zwei Gleisen, die laenger ist (Bloecke), wird eine Bruecke (eigene gerade Linie). */
    static final double BRIDGE = 0.01;

    private Chainage() {
    }

    // ------------------------------------------------------------------ Linien

    /** Ein Gleisstueck als Linie der Gleismitte in Weltkoordinaten. */
    public static final class Line {
        public final double[] x, y, z;
        /** Bogenlaenge vom Anfang bis zum Punkt (steigend). */
        public final double[] s;
        /** Richtung nach aussen an Anfang und Ende, waagerecht mit Laenge 1: {ax, az, bx, bz}. */
        final double[] out = new double[4];
        /** So hoch liegt die Schienenoberkante ueber der Linie (fuers Zeichnen). */
        public final double lift;
        /** Spurweite (Bloecke, fuers Zeichnen). */
        public final double gauge;
        public final double minX, maxX, minZ, maxZ;

        public Line(double[] x, double[] y, double[] z, double lift, double gauge) {
            int n = x.length;
            this.x = x;
            this.y = y;
            this.z = z;
            this.lift = lift;
            this.gauge = gauge;
            s = new double[n];
            for (int i = 1; i < n; i++) {
                double dx = x[i] - x[i - 1], dy = y[i] - y[i - 1], dz = z[i] - z[i - 1];
                s[i] = s[i - 1] + Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
            double[] a = dir(0, 1);
            double[] b = dir(n - 1, n - 2);
            out[0] = a[0];
            out[1] = a[1];
            out[2] = b[0];
            out[3] = b[1];
            double lx = Double.POSITIVE_INFINITY, hx = Double.NEGATIVE_INFINITY;
            double lz = Double.POSITIVE_INFINITY, hz = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < n; i++) {
                lx = Math.min(lx, x[i]);
                hx = Math.max(hx, x[i]);
                lz = Math.min(lz, z[i]);
                hz = Math.max(hz, z[i]);
            }
            minX = lx;
            maxX = hx;
            minZ = lz;
            maxZ = hz;
        }

        /** Waagerechte Richtung vom Punkt j zum Punkt i (nach aussen, wenn i ein Ende ist). */
        private double[] dir(int i, int j) {
            double dx = x[i] - x[j], dz = z[i] - z[j];
            double len = Math.sqrt(dx * dx + dz * dz);
            return len > 1e-12 ? new double[] {dx / len, dz / len} : new double[] {0, 0};
        }

        /**
         * Eine kubische Bezierkurve (Kontrollpunkte in Weltkoordinaten) als Linie, Punkte hoechstens step
         * auseinander.
         */
        public static Line bezier(double[] cx, double[] cy, double[] cz, double step, double lift, double gauge) {
            double polygon = 0;
            for (int i = 0; i < 3; i++) {
                double dx = cx[i + 1] - cx[i], dy = cy[i + 1] - cy[i], dz = cz[i + 1] - cz[i];
                polygon += Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
            int n = straight(cx, cy, cz) ? 1 : (int) Math.min(8192, Math.max(4, Math.ceil(polygon / step)));
            double[] x = new double[n + 1], y = new double[n + 1], z = new double[n + 1];
            for (int i = 0; i <= n; i++) {
                double t = (double) i / n;
                x[i] = bezier(cx, t);
                y[i] = bezier(cy, t);
                z[i] = bezier(cz, t);
            }
            return new Line(x, y, z, lift, gauge);
        }

        /** Liegen alle Kontrollpunkte auf der Sehne? Dann reicht ein gerades Stueck. */
        static boolean straight(double[] cx, double[] cy, double[] cz) {
            double ex = cx[3] - cx[0], ey = cy[3] - cy[0], ez = cz[3] - cz[0];
            double len = Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (len < 1e-9) {
                return false;
            }
            for (int i = 1; i <= 2; i++) {
                double vx = cx[i] - cx[0], vy = cy[i] - cy[0], vz = cz[i] - cz[0];
                double along = (vx * ex + vy * ey + vz * ez) / len;
                double d2 = vx * vx + vy * vy + vz * vz - along * along;
                if (d2 > 1e-12 || along < -1e-9 || along > len + 1e-9) {
                    return false;
                }
            }
            return true;
        }

        static double bezier(double[] c, double t) {
            double u = 1 - t;
            return u * u * u * c[0] + 3 * u * u * t * c[1] + 3 * u * t * t * c[2] + t * t * t * c[3];
        }

        public double length() {
            return s[s.length - 1];
        }

        /** Punkt bei Bogenlaenge at: {x, y, z, tx, tz} mit der waagerechten Richtung entlang der Linie (Laenge 1). */
        public double[] at(double at) {
            int n = s.length;
            int b = Arrays.binarySearch(s, at);
            if (b < 0) {
                b = -b - 1;
            }
            b = Math.max(1, Math.min(n - 1, b));
            int a = b - 1;
            double f = s[b] > s[a] ? (at - s[a]) / (s[b] - s[a]) : 0;
            f = Math.max(0, Math.min(1, f));
            double tx = x[b] - x[a], tz = z[b] - z[a];
            double len = Math.sqrt(tx * tx + tz * tz);
            if (len > 1e-12) {
                tx /= len;
                tz /= len;
            }
            return new double[] {x[a] + (x[b] - x[a]) * f, y[a] + (y[b] - y[a]) * f, z[a] + (z[b] - z[a]) * f, tx, tz};
        }

        /** Die Stelle der Linie, die (px, pz) waagerecht am naechsten liegt: {Bogenlaenge, Abstand, Hoehe}. */
        public double[] nearest(double px, double pz) {
            double best = Double.POSITIVE_INFINITY, bestS = 0, bestY = y[0];
            for (int i = 0; i + 1 < x.length; i++) {
                double ax = x[i], az = z[i], dx = x[i + 1] - ax, dz = z[i + 1] - az;
                double len2 = dx * dx + dz * dz;
                double f = len2 > 0 ? Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2)) : 0;
                double qx = ax + dx * f - px, qz = az + dz * f - pz;
                double d2 = qx * qx + qz * qz;
                if (d2 < best) {
                    best = d2;
                    bestS = s[i] + (s[i + 1] - s[i]) * f;
                    bestY = y[i] + (y[i + 1] - y[i]) * f;
                }
            }
            return new double[] {bestS, Math.sqrt(best), bestY};
        }

        /** Waagerechter Abstand von (px, pz) zum umschliessenden Rechteck. */
        public double distance(double px, double pz) {
            double dx = Math.max(0, Math.max(minX - px, px - maxX));
            double dz = Math.max(0, Math.max(minZ - pz, pz - maxZ));
            return Math.sqrt(dx * dx + dz * dz);
        }
    }

    // ------------------------------------------------------------------ Gemerktes

    /** Eine Stelle auf 1/16 Block gerundet. */
    static final class Spot {
        final long x, y, z;

        Spot(double x, double y, double z) {
            this.x = Math.round(x * GRID);
            this.y = Math.round(y * GRID);
            this.z = Math.round(z * GRID);
        }

        Spot(long x, long y, long z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Spot && ((Spot) o).x == x && ((Spot) o).y == y && ((Spot) o).z == z;
        }

        @Override
        public int hashCode() {
            long h = x * 0x9E3779B97F4A7C15L + y * 0xC2B2AE3D27D4EB4FL + z;
            return (int) (h ^ (h >>> 32));
        }
    }

    /** Die gemerkten Entfernungen der Linienenden einer Kilometrierung (bleibt gemerkt, auch wenn Gleise entladen). */
    public static final class Known {
        final Map<Spot, Double> ends = new HashMap<Spot, Double>();
        /** Seit dem letzten Speichern geaendert? */
        public boolean dirty;

        public int size() {
            return ends.size();
        }

        double get(double x, double y, double z) {
            Double d = ends.get(new Spot(x, y, z));
            return d == null ? Double.POSITIVE_INFINITY : d.doubleValue();
        }

        /** Merkt d, wenn kleiner als bisher. */
        void offer(double x, double y, double z, double d) {
            if (!(d < Double.POSITIVE_INFINITY)) {
                return;
            }
            Spot key = new Spot(x, y, z);
            Double old = ends.get(key);
            if (old == null || d < old.doubleValue() - 1e-9) {
                ends.put(key, Double.valueOf(d));
                dirty = true;
            }
        }

        /** Als Text: je Zeile "x y z Entfernung" (x, y, z in 1/16 Block). */
        public void write(BufferedWriter out) throws IOException {
            for (Map.Entry<Spot, Double> e : ends.entrySet()) {
                Spot p = e.getKey();
                out.write(p.x + " " + p.y + " " + p.z + " " + String.format(Locale.ROOT, "%.6f", e.getValue()));
                out.newLine();
            }
        }

        /** Liest, was write geschrieben hat (Zeilen mit # und kaputte Zeilen werden uebersprungen). */
        public void read(BufferedReader in) throws IOException {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.startsWith("#")) {
                    continue;
                }
                String[] p = line.trim().split(" ");
                if (p.length != 4) {
                    continue;
                }
                try {
                    double d = Double.parseDouble(p[3]);
                    if (d >= 0 && d < Double.POSITIVE_INFINITY) {
                        ends.put(new Spot(Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[2])),
                                Double.valueOf(d));
                    }
                } catch (NumberFormatException e) {
                    // kaputte Zeile: weg damit
                }
            }
        }
    }

    // ------------------------------------------------------------------ Rechnen

    /** Die Entfernungen auf allen Linien. */
    public static final class Field {
        public final List<Line> lines;
        /** Entfernung an Anfang und Ende jeder Linie (unendlich: unbekannt). */
        public final double[] distA, distB;
        /** Linie und Bogenlaenge des Nullpunkts, -1: nicht geladen. */
        public final int originLine;
        public final double originS;

        Field(List<Line> lines, double[] distA, double[] distB, int originLine, double originS) {
            this.lines = lines;
            this.distA = distA;
            this.distB = distB;
            this.originLine = originLine;
            this.originS = originS;
        }

        /** Entfernung bei Bogenlaenge s auf Linie i (unendlich: unbekannt). */
        public double at(int i, double s) {
            double len = lines.get(i).length();
            double d = Math.min(distA[i] + s, distB[i] + (len - s));
            if (i == originLine) {
                d = Math.min(d, Math.abs(s - originS));
            }
            return d;
        }

        /** Kennt die Linie i eine Entfernung? */
        public boolean known(int i) {
            return distA[i] < Double.POSITIVE_INFINITY || distB[i] < Double.POSITIVE_INFINITY || i == originLine;
        }

        /** Kleinste und groesste Entfernung, die auf Linie i vorkommen kann: {von, bis}. */
        public double[] range(int i) {
            double len = lines.get(i).length();
            double a = distA[i], b = distB[i];
            double lo = Math.min(a, b);
            double hi;
            if (a < Double.POSITIVE_INFINITY && b < Double.POSITIVE_INFINITY) {
                // beide Enden bekannt: hoechstens dort, wo sich die beiden Richtungen treffen
                hi = Math.abs(a - b) <= len ? (a + b + len) / 2 : Math.min(a, b) + len;
            } else {
                hi = lo + len;
            }
            if (i == originLine) {
                lo = 0;
                hi = Math.min(hi, Math.max(originS, len - originS));
            }
            return new double[] {lo, hi};
        }

        /** Alle Bogenlaengen auf Linie i, an denen die Entfernung genau value ist (aufsteigend). */
        public double[] positions(int i, double value) {
            double len = lines.get(i).length();
            double[] c = new double[4];
            int n = 0;
            if (distA[i] < Double.POSITIVE_INFINITY) {
                c[n++] = value - distA[i];
            }
            if (distB[i] < Double.POSITIVE_INFINITY) {
                c[n++] = len - (value - distB[i]);
            }
            if (i == originLine) {
                c[n++] = originS + value;
                c[n++] = originS - value;
            }
            double[] out = new double[n];
            int k = 0;
            for (int j = 0; j < n; j++) {
                double s = c[j];
                if (s < -1e-9 || s > len + 1e-9 || Math.abs(at(i, Math.max(0, Math.min(len, s))) - value) > 1e-6) {
                    continue;
                }
                s = Math.max(0, Math.min(len, s));
                boolean twice = false;
                for (int m = 0; m < k; m++) {
                    twice |= Math.abs(out[m] - s) < 1e-6;
                }
                if (!twice) {
                    out[k++] = s;
                }
            }
            out = Arrays.copyOf(out, k);
            Arrays.sort(out);
            return out;
        }
    }

    /**
     * Rechnet die Entfernungen: vom Nullpunkt (ox, oy, oz - nur, wenn seine Linie geladen ist) und von allem, was known
     * schon kennt. Was dabei herauskommt, merkt sich known (nur kleinere Werte).
     *
     * Die Luecke zwischen zwei hintereinander gelegten Gleisen (meist gut 1 Block, siehe util/TrackJoin) wird eine
     * Bruecke: eine gerade Linie von Ende zu Ende, die hinten an die Linien angehaengt wird (Field.lines) - auch dort
     * liegen Schienen, also koennen dort Meterzahlen und Hektometertafeln stehen.
     */
    public static Field solve(List<Line> tracks, double ox, double oy, double oz, Known known) {
        List<Line> lines = new ArrayList<Line>(tracks);
        List<double[]> direct = new ArrayList<double[]>();
        List<int[]> bridged = new ArrayList<int[]>();
        for (double[] j : joints(tracks)) {
            int v = (int) j[0], w = (int) j[1];
            if (j[2] <= BRIDGE) {
                direct.add(j);
            } else {
                bridged.add(new int[] {v, w, lines.size()});
                lines.add(bridge(tracks.get(v / 2), v & 1, tracks.get(w / 2), w & 1));
            }
        }
        int n = lines.size();
        // Nullpunkt: auf welcher Linie (nur Gleise, keine Bruecke - er wurde auf ein Gleis gesetzt)?
        int originLine = -1;
        double originS = 0;
        double bestOrigin = ORIGIN_XZ;
        for (int i = 0; i < tracks.size(); i++) {
            Line l = lines.get(i);
            if (l.distance(ox, oz) > ORIGIN_XZ) {
                continue;
            }
            double[] q = l.nearest(ox, oz);
            if (q[1] <= bestOrigin && Math.abs(q[2] - oy) <= ORIGIN_Y) {
                bestOrigin = q[1];
                originLine = i;
                originS = q[0];
            }
        }
        // Knoten: 2 je Linie (Anfang, Ende), dazu der Nullpunkt
        int nodes = 2 * n + 1;
        int origin = 2 * n;
        double[] dist = new double[nodes];
        Arrays.fill(dist, Double.POSITIVE_INFINITY);
        List<List<double[]>> edges = new ArrayList<List<double[]>>(nodes);
        for (int v = 0; v < nodes; v++) {
            edges.add(new ArrayList<double[]>(2));
        }
        for (int i = 0; i < n; i++) {
            double len = lines.get(i).length();
            if (i == originLine) {
                edge(edges, 2 * i, origin, originS);
                edge(edges, origin, 2 * i + 1, len - originS);
            } else {
                edge(edges, 2 * i, 2 * i + 1, len);
            }
        }
        for (double[] j : direct) {
            edge(edges, (int) j[0], (int) j[1], j[2]);
        }
        for (int[] b : bridged) {
            edge(edges, b[0], 2 * b[2], 0);
            edge(edges, 2 * b[2] + 1, b[1], 0);
        }
        // Anfangswerte: Nullpunkt und Gemerktes
        PriorityQueue<double[]> queue = new PriorityQueue<double[]>(16, (a, b) -> Double.compare(a[0], b[0]));
        if (originLine >= 0) {
            dist[origin] = 0;
            queue.add(new double[] {0, origin});
        }
        for (int v = 0; v < 2 * n; v++) {
            double[] p = end(lines.get(v / 2), v & 1);
            double d = known.get(p[0], p[1], p[2]);
            if (d < dist[v]) {
                dist[v] = d;
                queue.add(new double[] {d, v});
            }
        }
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int v = (int) top[1];
            if (top[0] > dist[v]) {
                continue;
            }
            for (double[] e : edges.get(v)) {
                int w = (int) e[0];
                double d = dist[v] + e[1];
                if (d < dist[w] - 1e-12) {
                    dist[w] = d;
                    queue.add(new double[] {d, w});
                }
            }
        }
        double[] distA = new double[n], distB = new double[n];
        for (int i = 0; i < n; i++) {
            distA[i] = dist[2 * i];
            distB[i] = dist[2 * i + 1];
            double[] a = end(lines.get(i), 0), b = end(lines.get(i), 1);
            known.offer(a[0], a[1], a[2], distA[i]);
            known.offer(b[0], b[1], b[2], distB[i]);
        }
        return new Field(lines, distA, distB, originLine, originS);
    }

    private static void edge(List<List<double[]>> edges, int a, int b, double w) {
        edges.get(a).add(new double[] {b, w});
        edges.get(b).add(new double[] {a, w});
    }

    /** Ende e (0 Anfang, 1 Ende) einer Linie: {x, y, z}. */
    static double[] end(Line l, int e) {
        int i = e == 0 ? 0 : l.x.length - 1;
        return new double[] {l.x[i], l.y[i], l.z[i]};
    }

    /** Die gerade Linie vom Ende ea der Linie a zum Ende eb der Linie b (ueber eine Luecke). */
    static Line bridge(Line a, int ea, Line b, int eb) {
        double[] p = end(a, ea), q = end(b, eb);
        return new Line(new double[] {p[0], q[0]}, new double[] {p[1], q[1]}, new double[] {p[2], q[2]},
                (a.lift + b.lift) / 2, a.gauge);
    }

    /**
     * Enden, die ineinander uebergehen (util/TrackJoin: Gleis geht weiter oder Weichenspitze): je {Ende v, Ende w,
     * Luecke} mit v < w (Ende 2i = Anfang, 2i + 1 = Ende der Linie i). Gesucht wird in einem Raster aus ganzen
     * Bloecken, je zwei Zellen weit (TrackJoin.REACH).
     */
    static List<double[]> joints(List<Line> lines) {
        List<double[]> out = new ArrayList<double[]>();
        int n = lines.size();
        Map<Long, List<Integer>> cells = new HashMap<Long, List<Integer>>();
        for (int v = 0; v < 2 * n; v++) {
            double[] p = end(lines.get(v / 2), v & 1);
            long key = cell((long) Math.floor(p[0]), (long) Math.floor(p[2]));
            List<Integer> list = cells.get(key);
            if (list == null) {
                list = new ArrayList<Integer>(2);
                cells.put(key, list);
            }
            list.add(v);
        }
        for (int v = 0; v < 2 * n; v++) {
            Line lv = lines.get(v / 2);
            double[] p = end(lv, v & 1);
            int o = (v & 1) * 2;
            long cx = (long) Math.floor(p[0]), cz = (long) Math.floor(p[2]);
            for (long dx = -2; dx <= 2; dx++) {
                for (long dz = -2; dz <= 2; dz++) {
                    List<Integer> list = cells.get(cell(cx + dx, cz + dz));
                    if (list == null) {
                        continue;
                    }
                    for (int w : list) {
                        if (w <= v || w / 2 == v / 2) {
                            continue;
                        }
                        Line lw = lines.get(w / 2);
                        double[] q = end(lw, w & 1);
                        int u = (w & 1) * 2;
                        double gap = TrackJoin.gap(p[0], p[1], p[2], lv.out[o], lv.out[o + 1], q[0], q[1], q[2],
                                lw.out[u], lw.out[u + 1], true);
                        if (gap == gap) {
                            out.add(new double[] {v, w, gap});
                        }
                    }
                }
            }
        }
        return out;
    }

    private static long cell(long cx, long cz) {
        return (cx << 32) ^ (cz & 0xFFFFFFFFL);
    }
}
