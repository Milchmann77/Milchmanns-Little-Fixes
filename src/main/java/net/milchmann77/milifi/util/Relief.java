package net.milchmann77.milifi.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Huegel, Senken und Krater fuer den Planeten und die Ringe des Endes (compat/cubic/EndPlanetGenerator), wenn sie nicht
 * vollkommen rund sein sollen (Config "End: hill height"). Die Oberflaeche weicht um eine Hoehe von der runden Form ab,
 * die nur von der Stelle auf der Oberflaeche abhaengt - es gibt also keine Ueberhaenge und keine schwebenden Brocken:
 * <ul>
 * <li>Hochlaender und Becken: sehr grobes Rauschen</li>
 * <li>Huegel: Rauschen in mehreren Stufen, von Wellen ueber Hunderte Bloecke bis zu Buckeln von ein paar Bloecken</li>
 * <li>Krater in drei Groessen, jeder mit Wall, die kleinen haeufig, die grossen selten - wie auf dem Mond</li>
 * </ul>
 * Die Hoehen liegen in einem Raster alle 4 Bloecke auf der Oberflaeche und werden dazwischen gemittelt; jede Oberflaeche
 * haelt die zuletzt gebrauchten Kacheln vor. Ihre groesste Abweichung ist {@link #bound}: Damit sieht der Generator
 * schnell, welche Wuerfel ganz innen oder aussen liegen. Auf dem Planeten bleibt die Runde um den Nordpol glatt - dort
 * steht der Drachenkampf. Fuer die Fernsicht (util/EndShape) gibt es die Hoehen auch ohne Raster. Ohne Klassen von
 * Minecraft.
 */
public final class Relief {

    /** Weiter weicht eine Oberflaeche nie von der runden Form ab, als Vielfaches ihrer Huegelhoehe. */
    private static final double LIMIT = 3.0D;
    /** Huegel hoechstens ein Achtel so hoch wie der Radius des Planeten oder der Querschnitt eines Rings. */
    private static final double SHARE = 8.0D;
    /** Abstand der Rasterpunkte auf der Oberflaeche in Bloecken. */
    private static final double STEP = 4.0D;
    /** Kantenlaenge einer Kachel in Rasterabstaenden. */
    private static final int TILE = 16;
    /** So viele Kacheln haelt jede Oberflaeche vor, je gut 1 KB. */
    private static final int CACHE = 4096;
    /** Bis zu diesem Bogen um den Nordpol bleibt der Planet glatt: Saeulen, Portal, Gateways, Plattform, Flugbahn. */
    private static final double FLAT = 320.0D;
    /** Ab diesem Bogen hat der Planet die vollen Huegel, dazwischen wachsen sie allmaehlich. */
    private static final double HILLY = 768.0D;
    /** Kleinere Krater gingen im Raster unter. */
    private static final double SMALLEST = 8.0D;

    // Krater, je gross, mittel, klein: Zellgroesse und Radien als Vielfaches der Huegelhoehe, Tiefe als Anteil des Radius,
    // Anteil der Zellen mit einem Krater
    private static final double[] CELL = {7.0D, 2.4D, 0.8D};
    private static final double[] SMALLEST_RADIUS = {1.2D, 0.35D, 0.1D};
    private static final double[] LARGEST_RADIUS = {2.8D, 0.95D, 0.3D};
    private static final double[] DEPTH = {0.15D, 0.25D, 0.4D};
    private static final double[] CHANCE = {0.35D, 0.45D, 0.55D};

    private final long seed;

    /** seed: Startwert der Welt. */
    public Relief(long seed) {
        this.seed = mix(seed ^ 0x2F6B6E9A3C1D5E77L);
    }

    /** Huegelhoehe des Planeten: die aus der Config, hoechstens ein Achtel seines Radius. */
    public static double planetHills(double hills, double radius) {
        return Math.max(0.0D, Math.min(hills, radius / SHARE));
    }

    /** Huegelhoehe eines Rings: die aus der Config, hoechstens ein Achtel des Radius seines Querschnitts. */
    public static double ringHills(double hills, double tube) {
        return Math.max(0.0D, Math.min(hills, tube / SHARE));
    }

    /** So weit weicht eine Oberflaeche mit dieser Huegelhoehe hoechstens von der runden Form ab, in ganzen Bloecken. */
    public static int bound(double hills) {
        return hills < 1.0D ? 0 : (int) Math.ceil(LIMIT * hills) + 1;
    }

    /** Der Planet: eine Kugel um 0/0/0 mit diesem Radius und dieser Huegelhoehe; null ohne Huegel. */
    public Planet planet(double radius, double hills) {
        return hills < 1.0D ? null : new Planet(radius, hills);
    }

    /** Ein Ring: Torus um die y-Achse, Querschnitt ein Kreis mit Radius tube um (center, 0); null ohne Huegel. */
    public Ring ring(double center, double tube, double hills) {
        return hills < 1.0D ? null : new Ring(center, tube, hills);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Die runde Grundform, auf der die Krater liegen. */
    private interface Surface {
        /** Naechster Punkt der Grundform zu (x, y, z) nach at; false, wenn er weiter als limit entfernt ist. */
        boolean onto(double x, double y, double z, double limit, double[] at);
    }

    /** Hoehe ueber (+) oder unter (-) der runden Form an diesem Punkt der Oberflaeche, in Bloecken. */
    private double height(double x, double y, double z, double hills, Surface surface, double[] at) {
        double wave = Math.max(128.0D, Math.min(8192.0D, 8.0D * hills));
        double plains = 5.0D * wave;
        double height = 1.6D * hills * this.rolling(x / wave, y / wave, z / wave, octaves(wave))
                + 0.8D * hills * noise(x / plains + 0.37D, y / plains + 0.71D, z / plains + 0.13D, this.seed ^ 0x51ED27F1L)
                + this.craters(x, y, z, hills, surface, at);
        double limit = LIMIT * hills;
        return height > limit ? limit : height < -limit ? -limit : height;
    }

    /** Stufen von der groessten Welle bis zu etwa 16 Bloecken. */
    private static int octaves(double wave) {
        int octaves = 1;
        for (double size = wave; size > 24.0D; size /= 2.0D) {
            octaves++;
        }
        return octaves;
    }

    /** Huegel: Rauschen in Stufen, jede halb so gross und halb so hoch, gedreht, damit sich kein Raster zeigt. */
    private double rolling(double x, double y, double z, int octaves) {
        double sum = 0.0D;
        double total = 0.0D;
        double weight = 1.0D;
        for (int octave = 0; octave < octaves; octave++) {
            sum += weight * noise(x, y, z, this.seed + octave * 0x9E3779B97F4A7C15L);
            total += weight;
            weight *= 0.5D;
            double nx = 2.02D * (0.80D * y + 0.60D * z);
            double ny = 2.02D * (-0.80D * x + 0.36D * y - 0.48D * z);
            double nz = 2.02D * (-0.60D * x - 0.48D * y + 0.64D * z);
            x = nx;
            y = ny;
            z = nz;
        }
        return sum / total;
    }

    /** Krater in drei Groessen: in jeder Zelle eines Gitters vielleicht einer, sein Mittelpunkt auf die Grundform gelegt. */
    private double craters(double x, double y, double z, double hills, Surface surface, double[] at) {
        double sum = 0.0D;
        for (int size = 0; size < CELL.length; size++) {
            double largest = LARGEST_RADIUS[size] * hills;
            if (largest < SMALLEST) {
                continue;
            }
            double smallest = Math.max(SMALLEST, SMALLEST_RADIUS[size] * hills);
            double cell = CELL[size] * hills;
            double reach = 2.0D * largest + 0.5D * cell;
            int x0 = floor((x - reach) / cell);
            int x1 = floor((x + reach) / cell);
            int y0 = floor((y - reach) / cell);
            int y1 = floor((y + reach) / cell);
            int z0 = floor((z - reach) / cell);
            int z1 = floor((z + reach) / cell);
            for (int i = x0; i <= x1; i++) {
                for (int j = y0; j <= y1; j++) {
                    for (int k = z0; k <= z1; k++) {
                        long hash = mix(this.seed ^ i * 0x9E3779B97F4A7C15L ^ j * 0xC2B2AE3D27D4EB4FL
                                ^ k * 0x165667B19E3779F9L ^ (size + 1) * 0xD6E8FEB86659FD93L);
                        if (unit(hash) >= CHANCE[size]) {
                            continue;
                        }
                        hash = mix(hash);
                        double cx = (i + unit(hash)) * cell;
                        hash = mix(hash);
                        double cy = (j + unit(hash)) * cell;
                        hash = mix(hash);
                        double cz = (k + unit(hash)) * cell;
                        if (!surface.onto(cx, cy, cz, 0.5D * cell, at)) {
                            continue;
                        }
                        double dx = x - at[0];
                        double dy = y - at[1];
                        double dz = z - at[2];
                        double distance = dx * dx + dy * dy + dz * dz;
                        hash = mix(hash);
                        double share = unit(hash);
                        double radius = smallest + (largest - smallest) * share * share;
                        if (distance >= 4.0D * radius * radius) {
                            continue;
                        }
                        double depth = Math.min(DEPTH[size] * radius, 1.2D * hills);
                        double shape = crater(Math.sqrt(distance) / radius);
                        // grosse Krater mit flachem Boden
                        sum += depth * (size == 0 ? Math.max(-0.8D, shape) : shape);
                    }
                }
            }
        }
        return Math.max(-1.5D * hills, Math.min(0.6D * hills, sum));
    }

    /** Querschnitt eines Kraters der Tiefe 1 ueber dem Abstand zur Mitte in Radien: Schuessel, darum ein Wall. */
    private static double crater(double t) {
        double bowl = t < 1.0D ? t * t - 1.0D : 0.0D;
        double rim = (t - 1.0D) / 0.35D;
        double wall = 0.4D * Math.exp(-rim * rim);
        if (t > 1.6D) {
            wall *= (2.0D - t) / 0.4D;
        }
        return bowl + wall;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Gradientenrauschen (wie Perlins verbessertes Rauschen), Gradienten aus einem Hash statt einer Tabelle. */
    private static double noise(double x, double y, double z, long salt) {
        int ix = floor(x);
        int iy = floor(y);
        int iz = floor(z);
        double fx = x - ix;
        double fy = y - iy;
        double fz = z - iz;
        double u = fade(fx);
        double v = fade(fy);
        double w = fade(fz);
        double n000 = gradient(hash(ix, iy, iz, salt), fx, fy, fz);
        double n100 = gradient(hash(ix + 1, iy, iz, salt), fx - 1.0D, fy, fz);
        double n010 = gradient(hash(ix, iy + 1, iz, salt), fx, fy - 1.0D, fz);
        double n110 = gradient(hash(ix + 1, iy + 1, iz, salt), fx - 1.0D, fy - 1.0D, fz);
        double n001 = gradient(hash(ix, iy, iz + 1, salt), fx, fy, fz - 1.0D);
        double n101 = gradient(hash(ix + 1, iy, iz + 1, salt), fx - 1.0D, fy, fz - 1.0D);
        double n011 = gradient(hash(ix, iy + 1, iz + 1, salt), fx, fy - 1.0D, fz - 1.0D);
        double n111 = gradient(hash(ix + 1, iy + 1, iz + 1, salt), fx - 1.0D, fy - 1.0D, fz - 1.0D);
        return lerp(w, lerp(v, lerp(u, n000, n100), lerp(u, n010, n110)),
                lerp(v, lerp(u, n001, n101), lerp(u, n011, n111)));
    }

    private static int hash(int x, int y, int z, long salt) {
        long hash = salt ^ x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        hash = (hash ^ (hash >>> 31)) * 0xBF58476D1CE4E5B9L;
        hash = (hash ^ (hash >>> 29)) * 0x94D049BB133111EBL;
        return (int) (hash >>> 60);
    }

    private static double gradient(int hash, double x, double y, double z) {
        switch (hash) {
            case 0: case 12: return x + y;
            case 1: case 13: return -x + y;
            case 2: return x - y;
            case 3: return -x - y;
            case 4: return x + z;
            case 5: return -x + z;
            case 6: return x - z;
            case 7: return -x - z;
            case 8: return y + z;
            case 9: case 14: return -y + z;
            case 10: return y - z;
            default: return -y - z;
        }
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double smooth(double t) {
        return t * t * (3.0D - 2.0D * t);
    }

    private static int floor(double value) {
        int floor = (int) value;
        return value < floor ? floor - 1 : floor;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    private static <V> Map<Long, V> cache() {
        return new LinkedHashMap<Long, V>(256, 0.75F, true) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, V> eldest) {
                return this.size() > CACHE;
            }
        };
    }

    private static long key(int face, int u, int v) {
        return (long) face << 48 | (u & 0xFFFFFFL) << 24 | v & 0xFFFFFFL;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Der Planet. Die Hoehen liegen auf den sechs Seiten eines Wuerfels, der auf die Kugel projiziert ist: Jede Richtung
     * faellt auf die Seite ihrer groessten Koordinate, (u, v) sind die beiden anderen, auf den Radius hochgerechnet.
     */
    public final class Planet implements Surface {

        private final double radius;
        private final double hills;
        /** Groesste Abweichung vom Radius. */
        public final int bound;
        private final Map<Long, float[]> tiles = cache();
        private final double[] at = new double[3];
        private final double[] corner = new double[3];
        private float[] last;
        private long lastKey = Long.MIN_VALUE;

        private Planet(double radius, double hills) {
            this.radius = radius;
            this.hills = hills;
            this.bound = bound(hills);
        }

        /** Hoehe ueber dem Radius in Richtung des Punktes (x, y, z), gemessen vom Mittelpunkt. */
        public double height(double x, double y, double z) {
            int face = this.face(x, y, z, this.corner);
            double gu = this.corner[0] / STEP;
            double gv = this.corner[1] / STEP;
            int iu = floor(gu);
            int iv = floor(gv);
            int tu = Math.floorDiv(iu, TILE);
            int tv = Math.floorDiv(iv, TILE);
            float[] tile = this.tile(face, tu, tv);
            int index = (iu - tu * TILE) * (TILE + 1) + iv - tv * TILE;
            double fu = gu - iu;
            double fv = gv - iv;
            return lerp(fv, lerp(fu, tile[index], tile[index + TILE + 1]),
                    lerp(fu, tile[index + 1], tile[index + TILE + 2]));
        }

        /**
         * Wie {@link #height}, aber ohne Raster und Vorrat: die Hoehe genau in Richtung des Punktes. Fuer Stichproben,
         * die weit auseinanderliegen (Fernsicht, util/EndShape) - im Raster braeuchte dort jede eine eigene Kachel.
         */
        public double heightDirect(double x, double y, double z) {
            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance == 0.0D) {
                return 0.0D;
            }
            double scale = this.radius / distance;
            return this.value(x * scale, y * scale, z * scale);
        }

        /**
         * Kleinste und groesste Hoehe unter einem Wuerfel (kleinste Blockkoordinaten x, y, z, relativ zum Mittelpunkt) nach
         * range[0] und range[1]. false, wenn der Wuerfel ueber zwei Seiten reicht - dann bleibt range, wie es ist.
         */
        public boolean range(int x, int y, int z, double[] range) {
            int face = -1;
            double uMin = Double.POSITIVE_INFINITY;
            double uMax = Double.NEGATIVE_INFINITY;
            double vMin = Double.POSITIVE_INFINITY;
            double vMax = Double.NEGATIVE_INFINITY;
            for (int corner = 0; corner < 8; corner++) {
                int side = this.face(x + ((corner & 1) == 0 ? 0.5D : 15.5D), y + ((corner & 2) == 0 ? 0.5D : 15.5D),
                        z + ((corner & 4) == 0 ? 0.5D : 15.5D), this.corner);
                if (face < 0) {
                    face = side;
                } else if (side != face) {
                    return false;
                }
                uMin = Math.min(uMin, this.corner[0]);
                uMax = Math.max(uMax, this.corner[0]);
                vMin = Math.min(vMin, this.corner[1]);
                vMax = Math.max(vMax, this.corner[1]);
            }
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            for (int i = floor(uMin / STEP), i1 = floor(uMax / STEP) + 1; i <= i1; i++) {
                for (int j = floor(vMin / STEP), j1 = floor(vMax / STEP) + 1; j <= j1; j++) {
                    int tu = Math.floorDiv(i, TILE);
                    int tv = Math.floorDiv(j, TILE);
                    double value = this.tile(face, tu, tv)[(i - tu * TILE) * (TILE + 1) + j - tv * TILE];
                    low = Math.min(low, value);
                    high = Math.max(high, value);
                }
            }
            range[0] = low;
            range[1] = high;
            return true;
        }

        /** Seite des Wuerfels fuer die Richtung (x, y, z), (u, v) nach uv. */
        private int face(double x, double y, double z, double[] uv) {
            double ax = Math.abs(x);
            double ay = Math.abs(y);
            double az = Math.abs(z);
            double scale;
            if (ay >= ax && ay >= az) {
                scale = this.radius / ay;
                uv[0] = x * scale;
                uv[1] = z * scale;
                return y > 0.0D ? 2 : 3;
            }
            if (ax >= az) {
                scale = this.radius / ax;
                uv[0] = y * scale;
                uv[1] = z * scale;
                return x > 0.0D ? 0 : 1;
            }
            scale = this.radius / az;
            uv[0] = x * scale;
            uv[1] = y * scale;
            return z > 0.0D ? 4 : 5;
        }

        private float[] tile(int face, int tu, int tv) {
            long key = key(face, tu, tv);
            if (key == this.lastKey) {
                return this.last;
            }
            float[] tile = this.tiles.get(key);
            if (tile == null) {
                tile = new float[(TILE + 1) * (TILE + 1)];
                double r = this.radius;
                for (int i = 0; i <= TILE; i++) {
                    double u = (tu * TILE + i) * STEP;
                    for (int j = 0; j <= TILE; j++) {
                        double v = (tv * TILE + j) * STEP;
                        double dx;
                        double dy;
                        double dz;
                        switch (face) {
                            case 0: dx = r; dy = u; dz = v; break;
                            case 1: dx = -r; dy = u; dz = v; break;
                            case 2: dx = u; dy = r; dz = v; break;
                            case 3: dx = u; dy = -r; dz = v; break;
                            case 4: dx = u; dy = v; dz = r; break;
                            default: dx = u; dy = v; dz = -r; break;
                        }
                        double scale = r / Math.sqrt(dx * dx + dy * dy + dz * dz);
                        tile[i * (TILE + 1) + j] = (float) this.value(dx * scale, dy * scale, dz * scale);
                    }
                }
                this.tiles.put(key, tile);
            }
            this.lastKey = key;
            this.last = tile;
            return tile;
        }

        /** Hoehe an einem Punkt der Kugel: um den Nordpol glatt, dann allmaehlich die vollen Huegel. */
        private double value(double x, double y, double z) {
            double arc = this.radius * Math.acos(Math.max(-1.0D, Math.min(1.0D, y / this.radius)));
            if (arc <= FLAT) {
                return 0.0D;
            }
            double weight = arc >= HILLY ? 1.0D : smooth((arc - FLAT) / (HILLY - FLAT));
            return weight * Relief.this.height(x, y, z, this.hills, this, this.at);
        }

        @Override
        public boolean onto(double x, double y, double z, double limit, double[] point) {
            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance == 0.0D || Math.abs(distance - this.radius) > limit) {
                return false;
            }
            double scale = this.radius / distance;
            point[0] = x * scale;
            point[1] = y * scale;
            point[2] = z * scale;
            return true;
        }
    }

    /**
     * Ein Ring. Die Hoehen liegen in einem Raster ueber zwei Winkeln: phi um die y-Achse und theta um den Querschnitt,
     * beide in Schritten von etwa 4 Bloecken, die Anzahl so gerundet, dass das Raster rundum aufgeht.
     */
    public final class Ring implements Surface {

        private final double center;
        private final double tube;
        private final double hills;
        /** Groesste Abweichung vom Radius des Querschnitts. */
        public final int bound;
        private final int around;
        private final int across;
        private final double alongStep;
        private final double acrossStep;
        private final Map<Long, float[]> tiles = cache();
        private final double[] at = new double[3];
        private final double[] point = new double[3];
        private float[] last;
        private long lastKey = Long.MIN_VALUE;

        private Ring(double center, double tube, double hills) {
            this.center = center;
            this.tube = tube;
            this.hills = hills;
            this.bound = bound(hills);
            this.around = (int) Math.ceil(2.0D * Math.PI * center / STEP / TILE) * TILE;
            this.across = Math.max(1, (int) Math.ceil(2.0D * Math.PI * tube / STEP / TILE)) * TILE;
            this.alongStep = 2.0D * Math.PI / this.around;
            this.acrossStep = 2.0D * Math.PI / this.across;
        }

        /** Hoehe ueber dem Radius des Querschnitts an der Stelle des Punktes (x, y, z), y relativ zur Mitte der Ringe. */
        public double height(double x, double y, double z) {
            double phi = Math.atan2(z, x);
            double theta = Math.atan2(y, Math.sqrt(x * x + z * z) - this.center);
            double gi = phi / this.alongStep;
            double gj = theta / this.acrossStep;
            int i = floor(gi);
            int j = floor(gj);
            double fi = gi - i;
            double fj = gj - j;
            i = Math.floorMod(i, this.around);
            j = Math.floorMod(j, this.across);
            int ti = i / TILE;
            int tj = j / TILE;
            float[] tile = this.tile(ti, tj);
            int index = (i - ti * TILE) * (TILE + 1) + j - tj * TILE;
            return lerp(fj, lerp(fi, tile[index], tile[index + TILE + 1]),
                    lerp(fi, tile[index + 1], tile[index + TILE + 2]));
        }

        /**
         * Wie {@link #height}, aber ohne Raster und Vorrat: die Hoehe genau an der Stelle des Querschnitts, auf die der
         * Punkt faellt. Fuer Stichproben, die weit auseinanderliegen (Fernsicht, util/EndShape).
         */
        public double heightDirect(double x, double y, double z) {
            if (!this.onto(x, y, z, Double.POSITIVE_INFINITY, this.point)) {
                return 0.0D;
            }
            return Relief.this.height(this.point[0], this.point[1], this.point[2], this.hills, this, this.at);
        }

        /**
         * Kleinste und groesste Hoehe unter einem Wuerfel (kleinste Blockkoordinaten x, y, z, y relativ zur Mitte der Ringe)
         * nach range[0] und range[1]. false, wenn der Wuerfel zu nahe an der Mitte des Querschnitts liegt.
         */
        public boolean range(int x, int y, int z, double[] range) {
            double phi0 = 0.0D;
            double theta0 = 0.0D;
            double iMin = Double.POSITIVE_INFINITY;
            double iMax = Double.NEGATIVE_INFINITY;
            double jMin = Double.POSITIVE_INFINITY;
            double jMax = Double.NEGATIVE_INFINITY;
            for (int corner = 0; corner < 8; corner++) {
                double px = x + ((corner & 1) == 0 ? 0.5D : 15.5D);
                double py = y + ((corner & 2) == 0 ? 0.5D : 15.5D);
                double pz = z + ((corner & 4) == 0 ? 0.5D : 15.5D);
                double radial = Math.sqrt(px * px + pz * pz) - this.center;
                if (radial * radial + py * py < 0.25D * this.tube * this.tube) {
                    return false;
                }
                double phi = Math.atan2(pz, px);
                double theta = Math.atan2(py, radial);
                if (corner == 0) {
                    phi0 = phi;
                    theta0 = theta;
                } else {
                    phi = unwrap(phi, phi0);
                    theta = unwrap(theta, theta0);
                }
                iMin = Math.min(iMin, phi / this.alongStep);
                iMax = Math.max(iMax, phi / this.alongStep);
                jMin = Math.min(jMin, theta / this.acrossStep);
                jMax = Math.max(jMax, theta / this.acrossStep);
            }
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            // eine Rasterzeile Rand: die Ecken sind nicht immer die aeussersten Winkel
            for (int i = floor(iMin) - 1, i1 = floor(iMax) + 2; i <= i1; i++) {
                for (int j = floor(jMin) - 1, j1 = floor(jMax) + 2; j <= j1; j++) {
                    int wi = Math.floorMod(i, this.around);
                    int wj = Math.floorMod(j, this.across);
                    int ti = wi / TILE;
                    int tj = wj / TILE;
                    double value = this.tile(ti, tj)[(wi - ti * TILE) * (TILE + 1) + wj - tj * TILE];
                    low = Math.min(low, value);
                    high = Math.max(high, value);
                }
            }
            range[0] = low;
            range[1] = high;
            return true;
        }

        private float[] tile(int ti, int tj) {
            long key = key(0, ti, tj);
            if (key == this.lastKey) {
                return this.last;
            }
            float[] tile = this.tiles.get(key);
            if (tile == null) {
                tile = new float[(TILE + 1) * (TILE + 1)];
                for (int i = 0; i <= TILE; i++) {
                    double phi = (ti * TILE + i) * this.alongStep;
                    double cos = Math.cos(phi);
                    double sin = Math.sin(phi);
                    for (int j = 0; j <= TILE; j++) {
                        double theta = (tj * TILE + j) * this.acrossStep;
                        double ring = this.center + this.tube * Math.cos(theta);
                        tile[i * (TILE + 1) + j] = (float) Relief.this.height(ring * cos, this.tube * Math.sin(theta),
                                ring * sin, this.hills, this, this.at);
                    }
                }
                this.tiles.put(key, tile);
            }
            this.lastKey = key;
            this.last = tile;
            return tile;
        }

        @Override
        public boolean onto(double x, double y, double z, double limit, double[] point) {
            double rho = Math.sqrt(x * x + z * z);
            double radial = rho - this.center;
            double distance = Math.sqrt(radial * radial + y * y);
            if (rho == 0.0D || distance == 0.0D || Math.abs(distance - this.tube) > limit) {
                return false;
            }
            double scale = this.tube / distance;
            double ring = this.center + radial * scale;
            point[0] = x / rho * ring;
            point[1] = y * scale;
            point[2] = z / rho * ring;
            return true;
        }

        private double unwrap(double angle, double reference) {
            double difference = angle - reference;
            if (difference > Math.PI) {
                return angle - 2.0D * Math.PI;
            }
            return difference < -Math.PI ? angle + 2.0D * Math.PI : angle;
        }
    }
}
