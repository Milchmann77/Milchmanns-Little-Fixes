package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import cam72cam.immersiverailroading.library.TrackItems;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.tile.TileRailPreview;
import cam72cam.immersiverailroading.track.BuilderBase;
import cam72cam.immersiverailroading.track.BuilderCubicCurve;
import cam72cam.immersiverailroading.track.BuilderSwitch;
import cam72cam.immersiverailroading.track.CubicCurve;
import cam72cam.immersiverailroading.util.RailInfo;
import cam72cam.immersiverailroading.util.VecUtil;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.util.CurveRadius;
import net.milchmann77.milifi.util.SpeedRuns;
import net.milchmann77.milifi.util.TickGuard;
import net.milchmann77.milifi.util.TrackJoin;

/**
 * Die Faerbung des Gleisbogenmessgeraets (item/ItemTrackGauge): alle Gleise von Immersive Railroading
 * (1.10.0) um den Spieler, eingefaerbt nach der Geschwindigkeit, die ihre Boegen erlauben (util/SpeedRuns),
 * mit einer Marke an jeder Grenze und der Zahl ueber jedem langsamen Abschnitt. Hier wird nur gerechnet;
 * gezeichnet wird in client/TrackSpeedOverlay.
 *
 * Jeder Hauptblock (TileRail) ist ein Stueck mit eigener Kurve, in Weltkoordinaten wie TrackGeometry.toWorld:
 * - Kurve, freie Kurve: seine Bezierkurve. Lange Kurven hat Immersive Railroading schon in Stuecke mit
 *   eigenem Hauptblock geteilt; der Abzweig einer Weiche hat ebenso eigene Hauptbloecke.
 * - Gerade, Steigung: ohne Bogen, gruen.
 * - Weiche: Ihr Hauptblock traegt nur den geraden Teil, gekuerzt - so zeichnet ihn auch Immersive
 *   Railroading (RailBaseModel). Gerade, gruen.
 * - Kreuzung: zwei Geraden ueber 3 Bloecke. Drehscheibe: nichts.
 *
 * Stuecke, deren Enden aufeinandertreffen und in dieselbe Richtung weiterfuehren, bilden einen Gleiszug; an
 * einer Weichenspitze treffen sich drei Enden, dort endet jeder Zug. Entlang eines Zugs fasst SpeedRuns.settle
 * zusammen - Grenzen gibt es nur, wo sich die Stufe aendert, nicht an jeder Naht zwischen zwei Stuecken. Wo ein
 * Zug in einem langsamen Abschnitt endet (Weichenspitze, Gleisende), steht ebenfalls eine Marke.
 *
 * Die Kurve eines Stuecks rechnet update nur einmal (je Hauptblock und RailInfo zwischengespeichert), den Rest
 * nur, wenn sich die Stuecke aendern oder der Spieler ein Stueck weit gegangen ist.
 *
 * Entwuerfe (Gleisvorschau, TileRailPreview, seit 17.12.2026) werden genauso eingefaerbt, aus ihrer Info ab dem
 * Block, ab dem Immersive Railroading sie baut: eine Weiche als ihr gekuerzter gerader Teil und der Abzweig, eine
 * lange Kurve als ein Stueck. Ein Entwurf, der an ein Gleis anschliesst, gehoert zu dessen Gleiszug.
 */
public final class TrackSpeedMap {

    /** Abstand der Punkte des Bands (Bloecke): im Bogen, ohne Bogen. */
    static final double STEP_CURVE = 0.5;
    static final double STEP_STRAIGHT = 2;
    /** Stuetzstellen je Block fuer die Stufen (SpeedRuns.split). */
    static final int SAMPLES_PER_BLOCK = 8;
    /** So lang (Bloecke) wird ein Gleis von 1 Block Laenge gerechnet - seine Kurve ist bei IR nur ein Punkt. */
    static final double POINT = 0.002;
    /** Ueber der Schienenoberkante (Bloecke): das Band; Hoehe der Grenzmarke; die Zahl. */
    static final double LIFT = 0.04;
    static final double MARK_HEIGHT = 1.2;
    static final double LABEL_LIFT = 1.1;
    /** So hoch liegt die Schienenoberkante ueber der Kurve, wenn das Gleismodell es nicht sagt (je Spurweite). */
    static final double FALLBACK_HEIGHT = 0.25;
    /** Hauptbloecke so weit ausserhalb der Reichweite zaehlen noch mit (ein Stueck ist hoechstens ~160 lang). */
    static final double COLLECT_MARGIN = 96;
    /** Hoechstens so viele Stuecke. */
    static final int MAX_PIECES = 4096;
    /** Erst ab so viel Weg (Bloecke) wird neu zusammengestellt, wenn sich an den Stuecken nichts aendert. */
    static final double MOVE = 8;
    /** Deckkraft des Bands und der Marken (0 bis 255), Farbe der Marken. */
    static final int ALPHA = 0x78;
    static final int MARK_COLOR = 0xE8FFFFFF;

    /** Ein Stueck Gleis in Weltkoordinaten mit seinen Stufen. */
    static final class Piece {
        /** Punkte des Bands: Gleismitte, schon auf Schienenhoehe + LIFT. */
        final double[] x, y, z;
        /** Waagerecht quer zur Kurve (Einheitsvektor) je Punkt. */
        final double[] nx, nz;
        /** Bogenlaenge vom Anfang bis zum Punkt. */
        final double[] s;
        /** Je Abschnitt von Punkt i zu i + 1: Nummer des Stuecks gleicher Stufe. */
        final int[] atomAt;
        /** Grenzen der Stuecke gleicher Stufe: Index des Punkts (Laenge Stuecke + 1). */
        final int[] atomPoint;
        /** Stufe je Stueck gleicher Stufe (SpeedRuns.split) und gezeigt (nach settle). */
        final int[] level;
        int[] shown;
        final double halfWidth;
        /** Enden: Lage der Kurve (ohne Schienenhoehe) und Richtung nach aussen (waagerecht). */
        final double[] end = new double[10];
        final double minX, maxX, minZ, maxZ;

        Piece(double[] x, double[] y, double[] z, double[] nx, double[] nz, double[] s, int[] atomAt, int[] atomPoint,
                int[] level, double halfWidth) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.nx = nx;
            this.nz = nz;
            this.s = s;
            this.atomAt = atomAt;
            this.atomPoint = atomPoint;
            this.level = level;
            this.shown = level.clone();
            this.halfWidth = halfWidth;
            double a = Double.POSITIVE_INFINITY, b = Double.NEGATIVE_INFINITY;
            double c = Double.POSITIVE_INFINITY, d = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < x.length; i++) {
                a = Math.min(a, x[i]);
                b = Math.max(b, x[i]);
                c = Math.min(c, z[i]);
                d = Math.max(d, z[i]);
            }
            minX = a;
            maxX = b;
            minZ = c;
            maxZ = d;
        }

        int atoms() {
            return level.length;
        }

        /** Bogenlaenge des Stuecks gleicher Stufe a. */
        double atomLength(int a) {
            return s[atomPoint[a + 1]] - s[atomPoint[a]];
        }

        /** Waagerechter Abstand von (px, pz) zum umschliessenden Rechteck. */
        double distance(double px, double pz) {
            double dx = Math.max(0, Math.max(minX - px, px - maxX));
            double dz = Math.max(0, Math.max(minZ - pz, pz - maxZ));
            return Math.sqrt(dx * dx + dz * dz);
        }

        /** Punkt bei Bogenlaenge at: {x, y, z, nx, nz}. */
        double[] at(double at) {
            int n = s.length;
            if (at <= s[0]) {
                return new double[] {x[0], y[0], z[0], nx[0], nz[0]};
            }
            if (at >= s[n - 1]) {
                return new double[] {x[n - 1], y[n - 1], z[n - 1], nx[n - 1], nz[n - 1]};
            }
            int i = Arrays.binarySearch(s, at);
            if (i >= 0) {
                return new double[] {x[i], y[i], z[i], nx[i], nz[i]};
            }
            int b = -i - 1;
            int a = b - 1;
            double f = s[b] > s[a] ? (at - s[a]) / (s[b] - s[a]) : 0;
            double qx = nx[a] + (nx[b] - nx[a]) * f, qz = nz[a] + (nz[b] - nz[a]) * f;
            double len = Math.sqrt(qx * qx + qz * qz);
            if (len > 0) {
                qx /= len;
                qz /= len;
            }
            return new double[] {x[a] + (x[b] - x[a]) * f, y[a] + (y[b] - y[a]) * f, z[a] + (z[b] - z[a]) * f, qx, qz};
        }
    }

    /** Was gezeichnet wird, in Weltkoordinaten. */
    public static final class Model {
        /** Je Viereck vier Ecken (x, y, z). */
        public final double[] quads;
        /** Farbe je Viereck (ARGB). */
        public final int[] quadColor;
        public final int quadCount;
        /** Je Zahl (x, y, z) der Mitte. */
        public final double[] labelPos;
        public final String[] labelText;
        /** Farbe je Zahl (RGB). */
        public final int[] labelColor;
        public final int labelCount;
        /** Wie viele Grenzmarken (fuer Tests). */
        public final int marks;

        Model(Builder b) {
            quads = Arrays.copyOf(b.quads, b.quadCount * 12);
            quadColor = Arrays.copyOf(b.quadColor, b.quadCount);
            quadCount = b.quadCount;
            labelPos = Arrays.copyOf(b.labelPos, b.labelCount * 3);
            labelText = b.labelText.toArray(new String[0]);
            labelColor = Arrays.copyOf(b.labelColor, b.labelCount);
            labelCount = b.labelCount;
            marks = b.marks;
        }
    }

    /** Sammelt das Model. */
    static final class Builder {
        double[] quads = new double[12 * 256];
        int[] quadColor = new int[256];
        int quadCount;
        double[] labelPos = new double[3 * 16];
        final List<String> labelText = new ArrayList<String>();
        int[] labelColor = new int[16];
        int labelCount;
        int marks;

        void quad(double[] c, int color) {
            if (quadCount == quadColor.length) {
                quadColor = Arrays.copyOf(quadColor, quadCount * 2);
                quads = Arrays.copyOf(quads, quadCount * 24);
            }
            System.arraycopy(c, 0, quads, quadCount * 12, 12);
            quadColor[quadCount++] = color;
        }

        void label(double px, double py, double pz, String text, int color) {
            if (labelCount == labelColor.length) {
                labelColor = Arrays.copyOf(labelColor, labelCount * 2);
                labelPos = Arrays.copyOf(labelPos, labelCount * 6);
            }
            labelPos[labelCount * 3] = px;
            labelPos[labelCount * 3 + 1] = py;
            labelPos[labelCount * 3 + 2] = pz;
            labelText.add(text);
            labelColor[labelCount++] = color;
        }
    }

    /** Was je Hauptblock zwischengespeichert ist. */
    private static final class Entry {
        final RailInfo info;
        final List<Piece> pieces;

        Entry(RailInfo info, List<Piece> pieces) {
            this.info = info;
            this.pieces = pieces;
        }
    }

    private final Map<TileRail, Entry> cache = new WeakHashMap<TileRail, Entry>();
    private final Map<TileRailPreview, Entry> previewCache = new WeakHashMap<TileRailPreview, Entry>();
    private SpeedRuns.Levels levels;
    private double levelsLateral = Double.NaN;
    private int levelsGreen = -1;
    private List<Piece> lastPieces = new ArrayList<Piece>();
    private Model lastModel;
    private double lastX, lastZ, lastMerge = Double.NaN;
    private int lastRange = -1;

    /** Vergisst, was zuletzt gezeichnet wurde (das Messgeraet ist weggelegt); die Kurven bleiben gespeichert. */
    public void forget() {
        lastPieces = new ArrayList<Piece>();
        lastModel = null;
    }

    /** Vergisst alles (nach einem Fehler). */
    public void clear() {
        cache.clear();
        previewCache.clear();
        lastPieces = new ArrayList<Piece>();
        lastModel = null;
    }

    /**
     * Stellt zusammen, was um (px, pz) bis range Bloecke weit zu zeichnen ist. lateral: Querbeschleunigung
     * (m/s^2), greenKmh: ab da gruen, mergeLength: kuerzere schnellere Abschnitte gehen im langsameren auf.
     */
    public Model update(World world, double px, double pz, int range, double lateral, int greenKmh,
            double mergeLength) {
        if (levels == null || lateral != levelsLateral || greenKmh != levelsGreen) {
            levels = new SpeedRuns.Levels(lateral, greenKmh);
            levelsLateral = lateral;
            levelsGreen = greenKmh;
            cache.clear();
            previewCache.clear();
            lastModel = null;
        }
        double reach = range + COLLECT_MARGIN;
        List<TileRail> near = new ArrayList<TileRail>();
        for (TileRail rail : world.getBlockEntities(TileRail.class)) {
            if (rail.info == null) {
                continue;
            }
            Vec3i pos = rail.getPos();
            double dx = pos.x + 0.5 - px, dz = pos.z + 0.5 - pz;
            if (dx * dx + dz * dz <= reach * reach) {
                near.add(rail);
            }
        }
        if (near.size() > MAX_PIECES) {
            final double fx = px, fz = pz;
            near.sort((a, b) -> Double.compare(dist2(a, fx, fz), dist2(b, fx, fz)));
            near = new ArrayList<TileRail>(near.subList(0, MAX_PIECES));
        }
        List<Piece> pieces = new ArrayList<Piece>();
        for (TileRail rail : near) {
            Entry e = cache.get(rail);
            if (e == null || e.info != rail.info) {
                List<Piece> made;
                try {
                    made = pieces(world, rail, levels);
                } catch (RuntimeException ex) {
                    // dieses Stueck bleibt ungefaerbt, die anderen nicht
                    made = new ArrayList<Piece>();
                    TickGuard.fail("Gleisbogenmessgeraet (Faerbung eines Gleisstuecks)", ex);
                }
                e = new Entry(rail.info, made);
                cache.put(rail, e);
            }
            pieces.addAll(e.pieces);
        }
        for (TileRailPreview preview : world.getBlockEntities(TileRailPreview.class)) {
            RailInfo info = preview.getRailRenderInfo();
            if (info == null || info.settings == null || info.placementInfo == null) {
                continue;
            }
            Entry e = previewCache.get(preview);
            if (e == null || e.info != info) {
                List<Piece> made;
                try {
                    made = previewPieces(world, TrackGeometry.previewBase(preview), info, levels);
                } catch (RuntimeException ex) {
                    made = new ArrayList<Piece>();
                    TickGuard.fail("Gleisbogenmessgeraet (Faerbung eines Entwurfs)", ex);
                }
                e = new Entry(info, made);
                previewCache.put(preview, e);
            }
            for (Piece p : e.pieces) {
                if (p.distance(px, pz) <= reach) {
                    pieces.add(p);
                }
            }
        }
        double mx = px - lastX, mz = pz - lastZ;
        if (lastModel != null && same(pieces, lastPieces) && range == lastRange && mergeLength == lastMerge
                && mx * mx + mz * mz < MOVE * MOVE) {
            return lastModel;
        }
        lastModel = model(pieces, levels.green, mergeLength, px, pz, range);
        lastPieces = pieces;
        lastX = px;
        lastZ = pz;
        lastRange = range;
        lastMerge = mergeLength;
        return lastModel;
    }

    private static double dist2(TileRail r, double px, double pz) {
        Vec3i p = r.getPos();
        double dx = p.x + 0.5 - px, dz = p.z + 0.5 - pz;
        return dx * dx + dz * dz;
    }

    private static boolean same(List<Piece> a, List<Piece> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Stuecke

    /** Die Stuecke eines Hauptblocks (keins, eins, bei einer Kreuzung zwei). */
    static List<Piece> pieces(World world, TileRail rail, SpeedRuns.Levels lv) {
        RailInfo info = rail.info;
        List<Piece> out = new ArrayList<Piece>(2);
        double height = trackHeight(info);
        double half = info.settings.gauge.value() / 2 + 0.2;
        TrackItems type = info.settings.type;
        switch (type) {
            case TURN:
            case CUSTOM:
            case STRAIGHT:
            case SLOPE: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    boolean straight = type == TrackItems.STRAIGHT || type == TrackItems.SLOPE;
                    out.add(fromCurve(rail, ((BuilderCubicCurve) b).getCurve(), straight, lv, height, half));
                }
                break;
            }
            case SWITCH: {
                // nur der gerade Teil, wie Immersive Railroading ihn zeichnet; der Abzweig hat eigene Hauptbloecke
                BuilderBase b = info.withSettings(m -> m.type = TrackItems.STRAIGHT).getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    out.add(fromCurve(rail, ((BuilderCubicCurve) b).getCurve(), true, lv, height, half));
                }
                break;
            }
            case CROSSING: {
                Vec3i pos = rail.getPos();
                Vec3d place = info.placementInfo.placementPosition;
                double ox = pos.x + place.x, oy = pos.y + place.y, oz = pos.z + place.z;
                double r = 1.5 * info.settings.gauge.scale();
                out.add(make(line(ox - r, ox + r), line(oy, oy), line(oz, oz), true, lv, height, half));
                out.add(make(line(ox, ox), line(oy, oy), line(oz - r, oz + r), true, lv, height, half));
                break;
            }
            default:
                break;
        }
        return out;
    }

    /**
     * Die Stuecke eines Entwurfs (info, gebaut ab base): wie ein gebautes Gleis, nur eine Weiche als gekuerzter gerader
     * Teil und Abzweig aus ihrem Builder (die Info eines Entwurfs ist noch nicht gekuerzt).
     */
    static List<Piece> previewPieces(World world, Vec3i base, RailInfo info, SpeedRuns.Levels lv) {
        List<Piece> out = new ArrayList<Piece>(2);
        double height = trackHeight(info);
        double half = info.settings.gauge.value() / 2 + 0.2;
        TrackItems type = info.settings.type;
        switch (type) {
            case TURN:
            case CUSTOM:
            case STRAIGHT:
            case SLOPE: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    boolean straight = type == TrackItems.STRAIGHT || type == TrackItems.SLOPE;
                    out.add(fromCurve(base, info, ((BuilderCubicCurve) b).getCurve(), straight, lv, height, half));
                }
                break;
            }
            case SWITCH: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderSwitch) {
                    CubicCurve straight = TrackGeometry.switchStraight((BuilderSwitch) b);
                    CubicCurve turn = TrackGeometry.diverging((BuilderSwitch) b);
                    if (straight != null) {
                        out.add(fromCurve(base, info, straight, true, lv, height, half));
                    }
                    if (turn != null) {
                        out.add(fromCurve(base, info, turn, false, lv, height, half));
                    }
                }
                break;
            }
            case CROSSING: {
                Vec3d place = info.placementInfo.placementPosition;
                double ox = base.x + place.x, oy = base.y + place.y, oz = base.z + place.z;
                double r = 1.5 * info.settings.gauge.scale();
                out.add(make(line(ox - r, ox + r), line(oy, oy), line(oz, oz), true, lv, height, half));
                out.add(make(line(ox, ox), line(oy, oy), line(oz - r, oz + r), true, lv, height, half));
                break;
            }
            default:
                break;
        }
        return out;
    }

    /** Hoehe der Schienenoberkante ueber der Kurve, wie Immersive Railroading die Zuege setzt (MovementTrack). */
    static double trackHeight(RailInfo info) {
        double scale = info.settings.gauge.scale();
        try {
            double h = info.getTrackHeight();
            if (h == h && h >= 0 && h < 4) {
                return h * scale;
            }
        } catch (RuntimeException | LinkageError e) {
            // Gleismodell nicht zu haben (etwa im Test): geschaetzt
        }
        return FALLBACK_HEIGHT * scale;
    }

    private static double[] line(double a, double b) {
        return new double[] {a, a + (b - a) / 3, a + 2 * (b - a) / 3, b};
    }

    /** Die Kurve c des Hauptblocks rail in Weltkoordinaten (wie TrackGeometry.toWorld). */
    static Piece fromCurve(TileRail rail, CubicCurve c, boolean straight, SpeedRuns.Levels lv, double height,
            double half) {
        return fromCurve(rail.getPos(), rail.info, c, straight, lv, height, half);
    }

    /** Die Kurve c aus info, gebaut ab pos (Hauptblock oder Entwurf), in Weltkoordinaten. */
    static Piece fromCurve(Vec3i pos, RailInfo info, CubicCurve c, boolean straight, SpeedRuns.Levels lv,
            double height, double half) {
        double[][] k = controls(pos, info, c);
        return make(k[0], k[1], k[2], straight, lv, height, half);
    }

    /**
     * Die Kontrollpunkte der Kurve c aus info, gebaut ab pos, in Weltkoordinaten: {x[4], y[4], z[4]}. Ein gerades Gleis
     * von 1 Block Laenge hat bei IR eine Kurve, die nur ein Punkt ist (Blockmitte bis Blockmitte) - daraus wird ein
     * winziges Stueck (POINT) in Gleisrichtung, damit seine Enden Richtungen haben (fuer die Uebergaenge).
     */
    static double[][] controls(Vec3i pos, RailInfo info, CubicCurve c) {
        Vec3d place = info.placementInfo.placementPosition;
        double ox = pos.x + place.x, oy = pos.y + place.y, oz = pos.z + place.z;
        double[] cx = {ox + c.p1.x, ox + c.ctrl1.x, ox + c.ctrl2.x, ox + c.p2.x};
        double[] cy = {oy + c.p1.y, oy + c.ctrl1.y, oy + c.ctrl2.y, oy + c.p2.y};
        double[] cz = {oz + c.p1.z, oz + c.ctrl1.z, oz + c.ctrl2.z, oz + c.p2.z};
        double spread = 0;
        for (int i = 1; i < 4; i++) {
            spread = Math.max(spread, Math.abs(cx[i] - cx[0]) + Math.abs(cy[i] - cy[0]) + Math.abs(cz[i] - cz[0]));
        }
        if (spread < 1e-6) {
            Vec3d d = VecUtil.fromYaw(POINT / 2, info.placementInfo.yaw);
            cx = new double[] {cx[0] - d.x, cx[0] - d.x / 3, cx[0] + d.x / 3, cx[0] + d.x};
            cz = new double[] {cz[0] - d.z, cz[0] - d.z / 3, cz[0] + d.z / 3, cz[0] + d.z};
        }
        return new double[][] {cx, cy, cz};
    }

    /** Ein Stueck aus den Kontrollpunkten einer kubischen Bezierkurve (Weltkoordinaten). */
    static Piece make(double[] cx, double[] cy, double[] cz, boolean straight, SpeedRuns.Levels lv, double height,
            double half) {
        double polygon = 0;
        for (int i = 0; i < 3; i++) {
            double dx = cx[i + 1] - cx[i], dy = cy[i + 1] - cy[i], dz = cz[i + 1] - cz[i];
            polygon += Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        CurveRadius curve = new CurveRadius(cx[0], cz[0], cx[1], cz[1], cx[2], cz[2], cx[3], cz[3]);
        SpeedRuns.Split split;
        if (straight) {
            split = SpeedRuns.straight(lv);
        } else {
            int samples = (int) Math.min(16384, Math.max(64, Math.ceil(polygon * SAMPLES_PER_BLOCK)));
            split = SpeedRuns.split(curve, lv, samples);
        }
        // Punkte des Bands: gleichmaessig in t, dazu jede Grenze genau
        int steps = (int) Math.min(4096, Math.max(1, Math.ceil(polygon / (straight ? STEP_STRAIGHT : STEP_CURVE))));
        int atoms = split.level.length;
        double[] t = new double[steps + atoms + 1];
        int[] atomAt = new int[t.length];
        int[] atomPoint = new int[atoms + 1];
        int n = 0;
        int atom = 0;
        t[n++] = 0;
        for (int i = 1; i <= steps; i++) {
            double ti = (double) i / steps;
            while (atom < atoms - 1 && split.t[atom + 1] <= ti) {
                double b = split.t[atom + 1];
                if (b - t[n - 1] > 1e-12) {
                    atomAt[n - 1] = atom;
                    t[n++] = b;
                }
                atom++;
                atomPoint[atom] = n - 1;
            }
            if (ti - t[n - 1] > 1e-12) {
                atomAt[n - 1] = atom;
                t[n++] = ti;
            } else if (i == steps) {
                t[n - 1] = 1;
            }
        }
        atomPoint[atoms] = n - 1;
        t = Arrays.copyOf(t, n);
        atomAt = Arrays.copyOf(atomAt, Math.max(1, n - 1));
        double[] x = new double[n], y = new double[n], z = new double[n], nx = new double[n], nz = new double[n];
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = bezier(cx, t[i]);
            y[i] = bezier(cy, t[i]) + height + LIFT;
            z[i] = bezier(cz, t[i]);
            double[] d = direction(cx, cz, t[i]);
            nx[i] = -d[1];
            nz[i] = d[0];
            if (i > 0) {
                double dx = x[i] - x[i - 1], dy = y[i] - y[i - 1], dz = z[i] - z[i - 1];
                s[i] = s[i - 1] + Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
        }
        Piece p = new Piece(x, y, z, nx, nz, s, atomAt, atomPoint, split.level, half);
        double[] d0 = direction(cx, cz, 0), d1 = direction(cx, cz, 1);
        double[] e = p.end;
        e[0] = cx[0];
        e[1] = cy[0];
        e[2] = cz[0];
        e[3] = -d0[0];
        e[4] = -d0[1];
        e[5] = cx[3];
        e[6] = cy[3];
        e[7] = cz[3];
        e[8] = d1[0];
        e[9] = d1[1];
        return p;
    }

    static double bezier(double[] c, double t) {
        double u = 1 - t;
        return u * u * u * c[0] + 3 * u * u * t * c[1] + 3 * u * t * t * c[2] + t * t * t * c[3];
    }

    /** Waagerechte Richtung der Kurve bei t (Einheitsvektor {x, z}); an einer Spitze die Sehne. */
    static double[] direction(double[] cx, double[] cz, double t) {
        double u = 1 - t;
        double dx = 3 * (u * u * (cx[1] - cx[0]) + 2 * u * t * (cx[2] - cx[1]) + t * t * (cx[3] - cx[2]));
        double dz = 3 * (u * u * (cz[1] - cz[0]) + 2 * u * t * (cz[2] - cz[1]) + t * t * (cz[3] - cz[2]));
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-9) {
            dx = cx[3] - cx[0];
            dz = cz[3] - cz[0];
            len = Math.sqrt(dx * dx + dz * dz);
        }
        return len > 0 ? new double[] {dx / len, dz / len} : new double[] {1, 0};
    }

    // ------------------------------------------------------------------ Gleiszuege

    /** Ein Stueck in einem Gleiszug: vorwaerts oder rueckwaerts durchlaufen. */
    static final class Step {
        final Piece piece;
        final boolean forward;

        Step(Piece piece, boolean forward) {
            this.piece = piece;
            this.forward = forward;
        }
    }

    /** Ein Gleiszug: Stuecke der Reihe nach, ring: geschlossen. */
    static final class Chain {
        final List<Step> steps = new ArrayList<Step>();
        boolean ring;
    }

    /** Verbindet die Stuecke zu Gleiszuegen. */
    static List<Chain> chains(List<Piece> pieces) {
        int n = pieces.size();
        int[] link = new int[2 * n];
        Arrays.fill(link, -1);
        Map<Long, List<Integer>> cells = new HashMap<Long, List<Integer>>();
        for (int e = 0; e < 2 * n; e++) {
            double[] q = pieces.get(e / 2).end;
            int o = (e & 1) * 5;
            long key = cell(q[o], q[o + 2]);
            List<Integer> list = cells.get(key);
            if (list == null) {
                list = new ArrayList<Integer>(2);
                cells.put(key, list);
            }
            list.add(e);
        }
        int[] count = new int[2 * n];
        int[] match = new int[2 * n];
        for (int e = 0; e < 2 * n; e++) {
            double[] q = pieces.get(e / 2).end;
            int o = (e & 1) * 5;
            long cx = (long) Math.floor(q[o]), cz = (long) Math.floor(q[o + 2]);
            for (long dx = -2; dx <= 2; dx++) {
                for (long dz = -2; dz <= 2; dz++) {
                    List<Integer> list = cells.get(key(cx + dx, cz + dz));
                    if (list == null) {
                        continue;
                    }
                    for (int f : list) {
                        if (f / 2 == e / 2 || !joins(q, o, pieces.get(f / 2).end, (f & 1) * 5)) {
                            continue;
                        }
                        count[e]++;
                        match[e] = f;
                    }
                }
            }
        }
        for (int e = 0; e < 2 * n; e++) {
            if (count[e] == 1 && count[match[e]] == 1 && match[match[e]] == e) {
                link[e] = match[e];
            }
        }
        boolean[] done = new boolean[n];
        List<Chain> out = new ArrayList<Chain>();
        for (int i = 0; i < n; i++) {
            if (done[i]) {
                continue;
            }
            Chain chain = new Chain();
            done[i] = true;
            chain.steps.add(new Step(pieces.get(i), true));
            // vorwaerts ab dem Ende von i
            int e = 2 * i + 1;
            while (link[e] >= 0) {
                int f = link[e];
                int j = f / 2;
                if (j == i) {
                    chain.ring = true;
                    break;
                }
                if (done[j]) {
                    break;
                }
                done[j] = true;
                chain.steps.add(new Step(pieces.get(j), (f & 1) == 0));
                e = f ^ 1;
            }
            if (!chain.ring) {
                // rueckwaerts ab dem Anfang von i
                List<Step> before = new ArrayList<Step>();
                e = 2 * i;
                while (link[e] >= 0) {
                    int f = link[e];
                    int j = f / 2;
                    if (done[j]) {
                        break;
                    }
                    done[j] = true;
                    before.add(new Step(pieces.get(j), (f & 1) == 1));
                    e = f ^ 1;
                }
                for (Step st : before) {
                    chain.steps.add(0, st);
                }
            }
            out.add(chain);
        }
        return out;
    }

    /** Raster fuer die Suche nach Partnern: ganze Bloecke, gesucht je zwei Zellen weit (TrackJoin.REACH). */
    private static long cell(double x, double z) {
        return key((long) Math.floor(x), (long) Math.floor(z));
    }

    private static long key(long cx, long cz) {
        return (cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    /**
     * Geht Ende a (ab Index o in qa) in Ende b (ab ob in qb) ueber - das Gleis geht weiter? Seit 17.12.2026 abends wie
     * die Kilometrierung (util/TrackJoin): auch ueber die gut 1 Block grosse Luecke zwischen zwei hintereinander
     * gelegten Gleisen; bis dahin nur bis 0,8 Bloecke, so dass jedes neu angesetzte Gleis einen eigenen Gleiszug
     * begann.
     */
    static boolean joins(double[] qa, int o, double[] qb, int ob) {
        double gap = TrackJoin.gap(qa[o], qa[o + 1], qa[o + 2], qa[o + 3], qa[o + 4], qb[ob], qb[ob + 1], qb[ob + 2],
                qb[ob + 3], qb[ob + 4], false);
        return gap == gap;
    }

    // ------------------------------------------------------------------ Zusammenstellen

    /** Ein Stueck gleicher Stufe in einem Gleiszug. */
    private static final class Atom {
        final Piece piece;
        final int index;
        final boolean forward;

        Atom(Piece piece, int index, boolean forward) {
            this.piece = piece;
            this.index = index;
            this.forward = forward;
        }

        double length() {
            return piece.atomLength(index);
        }

        /** Punkt-Index des Anfangs und des Endes in Laufrichtung des Zugs. */
        int first() {
            return forward ? piece.atomPoint[index] : piece.atomPoint[index + 1];
        }

        int last() {
            return forward ? piece.atomPoint[index + 1] : piece.atomPoint[index];
        }

        /** Bogenlaenge im Stueck, d Bloecke nach dem Anfang in Laufrichtung. */
        double along(double d) {
            return forward ? piece.s[piece.atomPoint[index]] + d : piece.s[piece.atomPoint[index + 1]] - d;
        }
    }

    /** Gleiszuege, Stufen, Band, Marken und Zahlen. */
    static Model model(List<Piece> pieces, int green, double mergeLength, double px, double pz, int range) {
        Builder out = new Builder();
        for (Chain chain : chains(pieces)) {
            List<Atom> atoms = new ArrayList<Atom>();
            for (Step st : chain.steps) {
                int k = st.piece.atoms();
                for (int i = 0; i < k; i++) {
                    atoms.add(new Atom(st.piece, st.forward ? i : k - 1 - i, st.forward));
                }
            }
            int n = atoms.size();
            int[] level = new int[n];
            double[] length = new double[n];
            for (int i = 0; i < n; i++) {
                Atom a = atoms.get(i);
                level[i] = a.piece.level[a.index];
                length[i] = a.length();
            }
            int[] shown = SpeedRuns.settle(level, length, chain.ring, mergeLength);
            for (int i = 0; i < n; i++) {
                Atom a = atoms.get(i);
                a.piece.shown[a.index] = shown[i];
            }
            // im Ring an einer Grenze anfangen, damit kein Abschnitt ueber den Anfang laeuft
            int from = 0;
            if (chain.ring) {
                for (int i = 0; i < n; i++) {
                    if (shown[i] != shown[(i - 1 + n) % n]) {
                        from = i;
                        break;
                    }
                }
            }
            int i = 0;
            while (i < n) {
                int first = i;
                int lv = shown[(from + i) % n];
                double len = 0;
                while (i < n && shown[(from + i) % n] == lv) {
                    len += atoms.get((from + i) % n).length();
                    i++;
                }
                Atom head = atoms.get((from + first) % n);
                Atom tail = atoms.get((from + i - 1) % n);
                boolean ringAll = chain.ring && first == 0 && i == n;
                // Marke am Anfang: Stufenwechsel, oder ein langsamer Zug beginnt hier
                if (!ringAll && (first > 0 || chain.ring ? lv != shown[(from + first - 1 + n) % n] : lv < green)) {
                    mark(out, head.piece, head.first(), px, pz, range);
                }
                // Ende eines langsamen Zugs (der Wechsel dazwischen hat seine Marke schon am Anfang des naechsten)
                if (!chain.ring && i == n && lv < green) {
                    mark(out, tail.piece, tail.last(), px, pz, range);
                }
                if (lv < green) {
                    for (double d : SpeedRuns.labels(len)) {
                        label(out, atoms, from, first, i, n, d, lv, green, px, pz, range);
                    }
                }
            }
        }
        for (Piece p : pieces) {
            if (p.distance(px, pz) > range) {
                continue;
            }
            ribbon(out, p, green);
        }
        return new Model(out);
    }

    /** Das Band eines Stuecks: je Abschnitt zwischen zwei Punkten ein Viereck in der Farbe seiner Stufe. */
    private static void ribbon(Builder out, Piece p, int green) {
        double w = p.halfWidth;
        double[] c = new double[12];
        for (int i = 0; i + 1 < p.x.length; i++) {
            int lv = p.shown[p.atomAt[i]];
            int color = (ALPHA << 24) | SpeedRuns.color(lv, green);
            c[0] = p.x[i] + p.nx[i] * w;
            c[1] = p.y[i];
            c[2] = p.z[i] + p.nz[i] * w;
            c[3] = p.x[i] - p.nx[i] * w;
            c[4] = p.y[i];
            c[5] = p.z[i] - p.nz[i] * w;
            c[6] = p.x[i + 1] - p.nx[i + 1] * w;
            c[7] = p.y[i + 1];
            c[8] = p.z[i + 1] - p.nz[i + 1] * w;
            c[9] = p.x[i + 1] + p.nx[i + 1] * w;
            c[10] = p.y[i + 1];
            c[11] = p.z[i + 1] + p.nz[i + 1] * w;
            out.quad(c, color);
        }
    }

    /** Grenzmarke am Punkt k des Stuecks p: eine Tafel quer ueber dem Gleis und ein Streifen auf dem Band. */
    private static void mark(Builder out, Piece p, int k, double px, double pz, int range) {
        double dx = p.x[k] - px, dz = p.z[k] - pz;
        if (dx * dx + dz * dz > (double) range * range) {
            return;
        }
        out.marks++;
        double w = p.halfWidth + 0.15;
        double ax = p.nx[k] * w, az = p.nz[k] * w;
        // laengs: quer um 90 Grad gedreht
        double lx = p.nz[k] * 0.08, lz = -p.nx[k] * 0.08;
        double x = p.x[k], y = p.y[k], z = p.z[k];
        out.quad(new double[] {x + ax, y, z + az, x - ax, y, z - az, x - ax, y + MARK_HEIGHT, z - az,
            x + ax, y + MARK_HEIGHT, z + az}, MARK_COLOR);
        double yb = y + 0.005;
        out.quad(new double[] {x + ax - lx, yb, z + az - lz, x - ax - lx, yb, z - az - lz, x - ax + lx, yb, z - az + lz,
            x + ax + lx, yb, z + az + lz}, MARK_COLOR);
    }

    /** Zahl d Bloecke nach dem Anfang des Abschnitts (Stuecke first bis end - 1 ab from, im Ring reihum). */
    private static void label(Builder out, List<Atom> atoms, int from, int first, int end, int n, double d, int lv,
            int green, double px, double pz, int range) {
        double rest = d;
        for (int i = first; i < end; i++) {
            Atom a = atoms.get((from + i) % n);
            double len = a.length();
            if (rest <= len || i == end - 1) {
                double[] q = a.piece.at(a.along(Math.min(rest, len)));
                double dx = q[0] - px, dz = q[2] - pz;
                if (dx * dx + dz * dz <= (double) range * range) {
                    out.label(q[0], q[1] + LABEL_LIFT, q[2], SpeedRuns.text(lv, green), SpeedRuns.color(lv, green));
                }
                return;
            }
            rest -= len;
        }
    }
}
