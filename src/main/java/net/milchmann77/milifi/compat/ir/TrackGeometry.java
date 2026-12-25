package net.milchmann77.milifi.compat.ir;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import cam72cam.immersiverailroading.library.TrackItems;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.tile.TileRailBase;
import cam72cam.immersiverailroading.tile.TileRailPreview;
import cam72cam.immersiverailroading.track.BuilderBase;
import cam72cam.immersiverailroading.track.BuilderCubicCurve;
import cam72cam.immersiverailroading.track.BuilderSwitch;
import cam72cam.immersiverailroading.track.CubicCurve;
import cam72cam.immersiverailroading.util.RailInfo;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.util.CurveRadius;

/**
 * Was das Gleisbogenmessgeraet (item/ItemTrackGauge) an einem Gleis von Immersive Railroading
 * (1.10.0) misst - aus derselben Kurve, nach der Immersive Railroading das Gleis gebaut hat und
 * nach der seine Zuege fahren.
 *
 * Jedes Gleisstueck hat einen Hauptblock (TileRail) mit den Daten, aus denen es gebaut wurde
 * (RailInfo); die uebrigen Bloecke zeigen auf ihn. Daraus baut Immersive Railroading die Kurve
 * neu (RailInfo.getBuilder, zwischengespeichert) - eine kubische Bezierkurve (CubicCurve):
 * - Kurve (TURN): BuilderTurn, eine Bezierkurve, die einen Kreisbogen annaehert
 *   (CubicCurve.circle). Ihr Radius ist nicht ueberall genau der eingestellte - genau das
 *   misst das Geraet.
 * - Freie Kurve (CUSTOM): BuilderCubicCurve, Kontrollpunkte aus Richtung und Kurvigkeit oder fest.
 * - Weiche (SWITCH): Der Abzweig ist eine TURN- oder CUSTOM-Kurve mit eigenen Hauptbloecken; der
 *   Hauptblock der Weiche traegt nur ihren geraden Teil, gekuerzt (divergingPieces).
 * - Gerade, Steigung, Kreuzung: kein Bogen. Drehscheibe: kein fester Radius.
 *
 * Lange Kurven (Sehne ueber 158 Bloecke) zerlegt Immersive Railroading in Stuecke
 * (CubicCurve.subsplit, genaue Teilung nach de Casteljau). Jedes Stueck hat seinen eigenen
 * Hauptblock mit seiner Teilkurve; alle zeigen mit getParent() auf den Hauptblock des ersten
 * Stuecks. measure sucht deshalb von den Enden des angesehenen Stuecks aus die anschliessenden
 * Stuecke (gleiches getParent(), Anfang oder Ende an derselben Stelle) und nimmt den kleinsten
 * Radius aller Stuecke - zusammen ergeben sie genau die urspruengliche Kurve. Ist ein Nachbar
 * nicht geladen, sagt das incomplete.
 *
 * Entwuerfe (seit 17.12.2026): Die Gleisvorschau von Immersive Railroading (TileRailPreview) hat keine Gleisbloecke,
 * nur einen Vorschaublock am Anfang; man schaut durch sie auf den Boden. measurePreview sucht deshalb entlang des
 * Blicks die naechste Mitte eines Entwurfs und misst ihn wie ein gebautes Gleis - aus derselben Info, aus der
 * Immersive Railroading ihn zeichnet und spaeter baut (RailInfo.getBuilder, bei einer Weiche ihr gekuerzter gerader
 * Teil und der Abzweig).
 *
 * Nur waagerecht (CurveRadius). Laengen in Bloecken (= Metern, wie Immersive Railroading rechnet).
 */
public final class TrackGeometry {

    /** So viele Stuecke einer langen Kurve sucht measure hoechstens zusammen. */
    static final int MAX_PIECES = 64;
    /** So weit (waagerecht) darf der angesehene Punkt neben der Kurve liegen, damit "hier" gilt. */
    static final double HERE_DISTANCE = 2.5;
    /** Enden zweier Stuecke gelten bei so wenig Abstand als dieselbe Stelle. */
    static final double JOIN = 0.01;
    /** An so vielen Stellen je Stueck sucht es die groesste Steigung. */
    static final int GRADIENT_SAMPLES = 512;

    /** So lange (ms) gilt ein gefundener Abzweig, solange sich die Weiche nicht aendert. */
    static final long DIVERGING_MS = 5000;

    private static Field turnBuilder;
    private static boolean noTurnBuilder;
    /** Abzweige je Weiche: {RailInfo der Weiche, Zeitpunkt (ms), Stuecke} - Client und Server. */
    private static final Map<TileRail, Object[]> DIVERGING =
            Collections.synchronizedMap(new WeakHashMap<TileRail, Object[]>());

    private TrackGeometry() {
    }

    /** Art des gemessenen Gleises. */
    public enum Kind {
        /** Gerade, Steigung, Kreuzung: kein Bogen. */
        STRAIGHT,
        /** Kurve oder freie Kurve. */
        CURVE,
        /** Weiche: geradeaus kein Bogen, Abzweig mit Radius. */
        SWITCH,
        /** Drehscheibe: kein Gleisbogen. */
        TURNTABLE
    }

    /** Ergebnis einer Messung. */
    public static final class Measurement {
        public final Kind kind;
        /** Name der Gleisart, wie Immersive Railroading sie nennt (uebersetzt). */
        public final String typeName;
        /** Kleinster waagerechter Radius in Bloecken; unendlich ohne Bogen, NaN ohne Radius. */
        public final double minRadius;
        /** Radius an der angesehenen Stelle; NaN, wenn sie nicht auf dem Bogen liegt. */
        public final double hereRadius;
        /** Aus so vielen Stuecken besteht der gemessene Bogen. */
        public final int pieces;
        /** Ein anschliessendes Stueck war nicht geladen - der Bogen kann noch enger werden. */
        public final boolean incomplete;
        /** Gemessen an einem Entwurf (Gleisvorschau), nicht an einem gebauten Gleis. */
        public final boolean preview;
        /**
         * Steigung (Hoehe je waagerechter Laenge, ohne Vorzeichen; 0,01 = 10 Promille): die groesste des gemessenen
         * Gleises und die an der angesehenen Stelle. NaN: unbekannt, nicht auf dem Gleis.
         */
        public final double maxGradient;
        public final double hereGradient;

        Measurement(Kind kind, String typeName, double minRadius, double hereRadius, int pieces, boolean incomplete) {
            this(kind, typeName, minRadius, hereRadius, pieces, incomplete, false);
        }

        Measurement(Kind kind, String typeName, double minRadius, double hereRadius, int pieces, boolean incomplete,
                boolean preview) {
            this(kind, typeName, minRadius, hereRadius, pieces, incomplete, preview, Double.NaN, Double.NaN);
        }

        Measurement(Kind kind, String typeName, double minRadius, double hereRadius, int pieces, boolean incomplete,
                boolean preview, double maxGradient, double hereGradient) {
            this.kind = kind;
            this.typeName = typeName;
            this.minRadius = minRadius;
            this.hereRadius = hereRadius;
            this.pieces = pieces;
            this.incomplete = incomplete;
            this.preview = preview;
            this.maxGradient = maxGradient;
            this.hereGradient = hereGradient;
        }

        /** Dieselbe Messung mit der Steigung dieser Stuecke (groesste, und bei (x, z) auf dem naechsten). */
        Measurement withGradient(List<Piece> parts, double x, double z) {
            if (parts.isEmpty()) {
                return this;
            }
            double max = 0;
            for (Piece p : parts) {
                max = Math.max(max, p.maxGradient());
            }
            return new Measurement(kind, typeName, minRadius, hereRadius, pieces, incomplete, preview, max,
                    hereGradient(parts, x, z));
        }
    }

    /** Ein Stueck Bogen in Weltkoordinaten. */
    static final class Piece {
        final CurveRadius curve;
        final Vec3d start;
        final Vec3d end;
        /** Hoehe der vier Kontrollpunkte (Welt) - daraus die Steigung. */
        final double y0, y1, y2, y3;

        /** Hoehe gleichmaessig vom Anfang zum Ende. */
        Piece(CurveRadius curve, Vec3d start, Vec3d end) {
            this(curve, start, end, start.y, start.y + (end.y - start.y) / 3, start.y + 2 * (end.y - start.y) / 3,
                    end.y);
        }

        Piece(CurveRadius curve, Vec3d start, Vec3d end, double y0, double y1, double y2, double y3) {
            this.curve = curve;
            this.start = start;
            this.end = end;
            this.y0 = y0;
            this.y1 = y1;
            this.y2 = y2;
            this.y3 = y3;
        }

        /** Steigung bei t: Hoehe je waagerechter Laenge, ohne Vorzeichen (senkrecht: unendlich). */
        double gradient(double t) {
            double u = 1 - t;
            double a = u * u;
            double b = 2 * u * t;
            double c = t * t;
            CurveRadius r = curve;
            double dx = a * (r.x1 - r.x0) + b * (r.x2 - r.x1) + c * (r.x3 - r.x2);
            double dz = a * (r.z1 - r.z0) + b * (r.z2 - r.z1) + c * (r.z3 - r.z2);
            double dy = a * (y1 - y0) + b * (y2 - y1) + c * (y3 - y2);
            double flat = Math.sqrt(dx * dx + dz * dz);
            if (flat < 1e-12) {
                return Math.abs(dy) < 1e-12 ? 0 : Double.POSITIVE_INFINITY;
            }
            return Math.abs(dy) / flat;
        }

        /** Groesste Steigung (an GRADIENT_SAMPLES + 1 Stellen); 0 ohne Hoehenunterschied. */
        double maxGradient() {
            if (y0 == y1 && y1 == y2 && y2 == y3) {
                return 0;
            }
            double max = 0;
            for (int i = 0; i <= GRADIENT_SAMPLES; i++) {
                max = Math.max(max, gradient((double) i / GRADIENT_SAMPLES));
            }
            return max;
        }
    }

    /**
     * Misst das Gleis, zu dem der Block an pos gehoert. hitX/hitZ: die angesehene Stelle.
     * null, wenn dort kein Gleis von Immersive Railroading ist.
     */
    public static Measurement measure(World world, Vec3i pos, double hitX, double hitZ) {
        TileRailBase rail = world.getBlockEntity(pos, TileRailBase.class);
        if (rail == null) {
            return null;
        }
        TileRail seg = own(rail);
        if (seg == null || seg.info == null) {
            return null;
        }
        TrackItems type = seg.info.settings.type;
        switch (type) {
            case STRAIGHT:
            case SLOPE:
            case CROSSING: {
                Measurement m = new Measurement(Kind.STRAIGHT, name(type), Double.POSITIVE_INFINITY,
                        Double.POSITIVE_INFINITY, 1, false);
                if (type == TrackItems.CROSSING) {
                    // eine Kreuzung ist eben
                    return new Measurement(m.kind, m.typeName, m.minRadius, m.hereRadius, 1, false, false, 0, 0);
                }
                // Gerade und Steigung haben ihre Kurve (BuilderStraight, BuilderSlope)
                Piece p = piece(world, seg);
                return p == null ? m : m.withGradient(Collections.singletonList(p), hitX, hitZ);
            }
            case TURNTABLE:
                return new Measurement(Kind.TURNTABLE, name(type), Double.NaN, Double.NaN, 1, false);
            case SWITCH:
                return switchMeasure(world, seg, hitX, hitZ);
            case TURN:
            case CUSTOM:
                TileRail sw = switchOf(world, seg);
                if (sw != null) {
                    return switchMeasure(world, sw, hitX, hitZ);
                }
                return curveMeasure(world, seg, hitX, hitZ);
            default:
                return null;
        }
    }

    /** Name der Gleisart, wie Immersive Railroading ihn anzeigt (TrackItems.toString uebersetzt). */
    static String name(TrackItems type) {
        try {
            return type.toString();
        } catch (RuntimeException e) {
            return type.name();
        }
    }

    /** Der Hauptblock des Stuecks, zu dem rail gehoert. */
    static TileRail own(TileRailBase rail) {
        if (rail instanceof TileRail && ((TileRail) rail).info != null) {
            return (TileRail) rail;
        }
        return rail.getParentTile();
    }

    static Measurement curveMeasure(World world, TileRail seg, double hitX, double hitZ) {
        String name = name(seg.info.settings.type);
        Piece first = piece(world, seg);
        if (first == null) {
            return new Measurement(Kind.CURVE, name, Double.NaN, Double.NaN, 1, false);
        }
        Vec3i key = seg.getParent();
        List<Piece> all = new ArrayList<Piece>();
        all.add(first);
        boolean incomplete = false;
        if (key != null) {
            Set<Vec3i> known = new HashSet<Vec3i>();
            known.add(seg.getPos());
            Map<Vec3i, Piece> cache = new HashMap<Vec3i, Piece>();
            for (int side = 0; side < 2; side++) {
                Piece cur = first;
                for (int i = 0; i < MAX_PIECES && all.size() < MAX_PIECES; i++) {
                    Vec3d at = side == 0 ? cur.end : cur.start;
                    Object[] found = neighbour(world, at, key, known, cache);
                    incomplete |= found[2] == Boolean.TRUE;
                    if (found[0] == null) {
                        break;
                    }
                    cur = (Piece) found[0];
                    known.add((Vec3i) found[1]);
                    all.add(cur);
                }
            }
        }
        double min = Double.POSITIVE_INFINITY;
        for (Piece p : all) {
            min = Math.min(min, p.curve.minRadius()[0]);
        }
        return new Measurement(Kind.CURVE, name, min, here(all, hitX, hitZ), all.size(), incomplete)
                .withGradient(all, hitX, hitZ);
    }

    static Measurement switchMeasure(World world, TileRail sw, double hitX, double hitZ) {
        String name = name(TrackItems.SWITCH);
        List<Piece> pieces = divergingPieces(world, sw);
        if (pieces.isEmpty()) {
            return new Measurement(Kind.SWITCH, name, Double.NaN, Double.NaN, 1, false);
        }
        double min = Double.POSITIVE_INFINITY;
        for (Piece p : pieces) {
            min = Math.min(min, p.curve.minRadius()[0]);
        }
        return new Measurement(Kind.SWITCH, name, min, here(pieces, hitX, hitZ), pieces.size(), false)
                .withGradient(pieces, hitX, hitZ);
    }

    /**
     * Die Weiche, zu deren Abzweig das Kurvenstueck seg gehoert, oder null: Der (erste) Hauptblock des
     * Abzweigs zeigt auf den der Weiche, die weiteren Stuecke eines langen Abzweigs auf den ersten.
     */
    static TileRail switchOf(World world, TileRail seg) {
        TileRail cur = seg;
        for (int i = 0; i < 2; i++) {
            Vec3i up = cur.getParent();
            if (up == null || up.equals(cur.getPos()) || !world.isBlockLoaded(up)) {
                return null;
            }
            TileRail parent = world.getBlockEntity(up, TileRail.class);
            if (parent == null || parent.info == null) {
                return null;
            }
            if (parent.info.settings.type == TrackItems.SWITCH) {
                return parent;
            }
            if (!isCurve(parent)) {
                return null;
            }
            cur = parent;
        }
        return null;
    }

    /**
     * Der Abzweig der Weiche sw in Weltkoordinaten - nicht aus ihrem Hauptblock: Der traegt nur den
     * geraden Teil, mit der Laenge, auf die BuilderSwitch ihn kuerzt (Ueberlappung mit dem Abzweig mal
     * 1,2 plus 3). Ein Builder aus dieser Info haette einen viel engeren Abzweig; Immersive Railroading
     * zeichnet den Hauptblock deshalb auch nur als Gerade (RailBaseModel). Der echte Abzweig hat eigene
     * Hauptbloecke (TURN oder CUSTOM): der erste zeigt auf die Weiche, die weiteren Stuecke eines langen
     * Abzweigs auf den ersten. Leer, wenn er nicht geladen ist. Gefunden wird er unter allen geladenen
     * Bloecken mit Daten - deshalb DIVERGING_MS lang je Weiche gemerkt (DerailTrains fragt jedes Drehgestell).
     * Die Liste nicht aendern.
     */
    @SuppressWarnings("unchecked")
    static List<Piece> divergingPieces(World world, TileRail sw) {
        long now = System.currentTimeMillis();
        Object[] known = DIVERGING.get(sw);
        if (known != null && known[0] == sw.info && now - (Long) known[1] < DIVERGING_MS) {
            return (List<Piece>) known[2];
        }
        List<Piece> out = findDiverging(world, sw);
        if (!out.isEmpty()) {
            DIVERGING.put(sw, new Object[] {sw.info, now, out});
        }
        return out;
    }

    private static List<Piece> findDiverging(World world, TileRail sw) {
        List<Piece> out = new ArrayList<Piece>();
        Vec3i at = sw.getPos();
        List<TileRail> rails = world.getBlockEntities(TileRail.class);
        TileRail first = null;
        for (TileRail r : rails) {
            if (isCurve(r) && at.equals(r.getParent()) && !at.equals(r.getPos())) {
                first = r;
                break;
            }
        }
        if (first == null) {
            return out;
        }
        Piece p = piece(world, first);
        if (p != null) {
            out.add(p);
        }
        Vec3i key = first.getPos();
        for (TileRail r : rails) {
            if (r != first && isCurve(r) && key.equals(r.getParent()) && !key.equals(r.getPos())) {
                Piece q = piece(world, r);
                if (q != null) {
                    out.add(q);
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** Das Stueck, dessen Kurve (x, z) am naechsten liegt; null ohne Stuecke. */
    static Piece nearest(List<Piece> pieces, double x, double z) {
        Piece best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Piece p : pieces) {
            double d = p.curve.distance(p.curve.closest(x, z), x, z);
            if (d < bestDistance) {
                bestDistance = d;
                best = p;
            }
        }
        return best;
    }

    /** Kurve oder freie Kurve mit Daten. */
    static boolean isCurve(TileRail r) {
        return r.info != null && (r.info.settings.type == TrackItems.TURN || r.info.settings.type == TrackItems.CUSTOM);
    }

    /**
     * Radius an der angesehenen Stelle: auf dem Stueck, dessen Kurve ihr am naechsten liegt (ein
     * Block an der Naht zweier Stuecke gehoert nur einem davon). NaN, wenn sie weiter als
     * HERE_DISTANCE neben jeder Kurve liegt.
     */
    static double here(List<Piece> pieces, double hitX, double hitZ) {
        double here = Double.NaN;
        double best = HERE_DISTANCE;
        for (Piece p : pieces) {
            double t = p.curve.closest(hitX, hitZ);
            double d = p.curve.distance(t, hitX, hitZ);
            if (d <= best) {
                best = d;
                here = p.curve.radius(t);
            }
        }
        return here;
    }

    /** Steigung an der angesehenen Stelle (wie here: das naechste Stueck bis HERE_DISTANCE daneben), sonst NaN. */
    static double hereGradient(List<Piece> pieces, double hitX, double hitZ) {
        double gradient = Double.NaN;
        double best = HERE_DISTANCE;
        for (Piece p : pieces) {
            double t = p.curve.closest(hitX, hitZ);
            double d = p.curve.distance(t, hitX, hitZ);
            if (d <= best) {
                best = d;
                gradient = p.gradient(t);
            }
        }
        return gradient;
    }

    /**
     * Sucht um die Stelle at das anschliessende Stueck derselben Kurve.
     * {Piece oder null, Position seines Hauptblocks, Boolean: ein Block war nicht geladen}.
     */
    static Object[] neighbour(World world, Vec3d at, Vec3i key, Set<Vec3i> known, Map<Vec3i, Piece> cache) {
        int bx = (int) Math.floor(at.x), by = (int) Math.floor(at.y), bz = (int) Math.floor(at.z);
        boolean unloaded = false;
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    Vec3i pos = new Vec3i(bx + dx, by + dy, bz + dz);
                    if (!world.isBlockLoaded(pos)) {
                        unloaded = true;
                        continue;
                    }
                    TileRailBase rail = world.getBlockEntity(pos, TileRailBase.class);
                    if (rail == null) {
                        continue;
                    }
                    TileRail seg = own(rail);
                    if (seg == null || seg.info == null || known.contains(seg.getPos())) {
                        continue;
                    }
                    TrackItems type = seg.info.settings.type;
                    if ((type != TrackItems.TURN && type != TrackItems.CUSTOM) || !key.equals(seg.getParent())) {
                        continue;
                    }
                    Piece p;
                    if (cache.containsKey(seg.getPos())) {
                        p = cache.get(seg.getPos());
                    } else {
                        p = piece(world, seg);
                        cache.put(seg.getPos(), p);
                    }
                    if (p != null && (p.start.distanceTo(at) <= JOIN || p.end.distanceTo(at) <= JOIN)) {
                        return new Object[] {p, seg.getPos(), unloaded};
                    }
                }
            }
        }
        return new Object[] {null, null, unloaded};
    }

    /** Die Kurve des Stuecks seg in Weltkoordinaten; null, wenn es keine Kurve hat. */
    static Piece piece(World world, TileRail seg) {
        BuilderBase builder = seg.info.getBuilder(world);
        CubicCurve curve = null;
        if (builder instanceof BuilderCubicCurve) {
            curve = ((BuilderCubicCurve) builder).getCurve();
        } else if (builder instanceof BuilderSwitch) {
            curve = diverging((BuilderSwitch) builder);
        }
        return curve == null ? null : toWorld(seg, curve);
    }

    /**
     * getCurve() rechnet ab der Platzierung des Stuecks (Anfang bei 0); in der Welt liegt sie
     * bei Hauptblock + placementInfo.placementPosition (so setzt BuilderBase die Bloecke).
     */
    static Piece toWorld(TileRail seg, CubicCurve c) {
        return toWorld(seg.getPos(), seg.info, c);
    }

    /** Wie toWorld(TileRail, CubicCurve), fuer eine Kurve aus info, gebaut ab pos (Hauptblock oder Entwurf). */
    static Piece toWorld(Vec3i pos, RailInfo info, CubicCurve c) {
        Vec3d place = info.placementInfo.placementPosition;
        double ox = pos.x + place.x, oy = pos.y + place.y, oz = pos.z + place.z;
        CurveRadius radius = new CurveRadius(ox + c.p1.x, oz + c.p1.z, ox + c.ctrl1.x, oz + c.ctrl1.z,
                ox + c.ctrl2.x, oz + c.ctrl2.z, ox + c.p2.x, oz + c.p2.z);
        return new Piece(radius, new Vec3d(ox + c.p1.x, oy + c.p1.y, oz + c.p1.z), new Vec3d(ox + c.p2.x, oy + c.p2.y,
                oz + c.p2.z), oy + c.p1.y, oy + c.ctrl1.y, oy + c.ctrl2.y, oy + c.p2.y);
    }

    /** Der Abzweig einer Weiche (BuilderSwitch.turnBuilder ist privat). */
    static CubicCurve diverging(BuilderSwitch builder) {
        if (noTurnBuilder) {
            return null;
        }
        try {
            Field field = turnBuilder;
            if (field == null) {
                field = BuilderSwitch.class.getDeclaredField("turnBuilder");
                field.setAccessible(true);
                turnBuilder = field;
            }
            Object turn = field.get(builder);
            return turn instanceof BuilderCubicCurve ? ((BuilderCubicCurve) turn).getCurve() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            noTurnBuilder = true;
            return null;
        }
    }

    /**
     * Der gerade Teil einer Weiche, gekuerzt wie gebaut (BuilderSwitch.straightBuilder ist privat). Nur fuer einen
     * Entwurf: Die Info eines gebauten Hauptblocks ist schon gekuerzt, ein Builder daraus kuerzte noch einmal.
     */
    static CubicCurve switchStraight(BuilderSwitch builder) {
        if (noStraightBuilder) {
            return null;
        }
        try {
            Field field = straightBuilder;
            if (field == null) {
                field = BuilderSwitch.class.getDeclaredField("straightBuilder");
                field.setAccessible(true);
                straightBuilder = field;
            }
            Object straight = field.get(builder);
            return straight instanceof BuilderCubicCurve ? ((BuilderCubicCurve) straight).getCurve() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            noStraightBuilder = true;
            return null;
        }
    }

    // ------------------------------------------------------------------ Entwuerfe (Gleisvorschau)

    /** So nah (Bloecke) muss der Blick an der Mitte eines Entwurfs vorbeigehen. */
    static final double PREVIEW_AIM = 1.5;
    /** Abstand (Bloecke), in dem eine Kurve fuer den Blick abgetastet wird. */
    static final double PREVIEW_STEP = 0.25;
    /** So hoch ueber der Kurve liegt etwa die Mitte des gezeichneten Gleises (Schwellen bis Schienenkopf). */
    static final double PREVIEW_LIFT = 0.15;
    /** So lange (ms) gilt die Liste der Entwuerfe einer Welt. */
    static final long PREVIEW_LIST_MS = 1000;

    private static Field straightBuilder;
    private static boolean noStraightBuilder;
    /** Je Entwurf: {RailInfo, Draft} - neu, sobald Immersive Railroading eine neue Info hat. */
    private static final Map<TileRailPreview, Object[]> DRAFTS =
            Collections.synchronizedMap(new WeakHashMap<TileRailPreview, Object[]>());
    private static WeakReference<World> previewWorld = new WeakReference<World>(null);
    private static long previewTime;
    private static List<TileRailPreview> previewList = Collections.emptyList();

    /** Ein Entwurf in Weltkoordinaten. */
    static final class Draft {
        final Kind kind;
        final String typeName;
        /** Boegen: Kurve, freie Kurve, Abzweig einer Weiche. */
        final List<Piece> curves;
        /** Alle Linien des Entwurfs, auch die geraden - an ihnen findet ihn der Blick. */
        final List<Piece> all;

        Draft(Kind kind, String typeName, List<Piece> curves, List<Piece> all) {
            this.kind = kind;
            this.typeName = typeName;
            this.curves = curves;
            this.all = all;
        }
    }

    /**
     * Misst den Entwurf, an dessen Mitte der Blick vom Auge (ex, ey, ez) in Richtung (lx, ly, lz, Laenge 1) bis
     * reach Bloecke weit am naechsten vorbeigeht, hoechstens PREVIEW_AIM daneben. null, wenn dort keiner ist.
     */
    public static Measurement measurePreview(World world, double ex, double ey, double ez, double lx, double ly,
            double lz, double reach) {
        Draft found = null;
        Piece foundPiece = null;
        double foundT = 0;
        double best = PREVIEW_AIM;
        for (TileRailPreview preview : previews(world)) {
            Draft d = draft(world, preview);
            if (d == null) {
                continue;
            }
            for (Piece p : d.all) {
                double[] r = aim(p, ex, ey, ez, lx, ly, lz, reach);
                if (r[0] < best) {
                    best = r[0];
                    found = d;
                    foundPiece = p;
                    foundT = r[1];
                }
            }
        }
        if (found == null) {
            return null;
        }
        double maxGradient = 0;
        for (Piece p : found.all) {
            maxGradient = Math.max(maxGradient, p.maxGradient());
        }
        double hereGradient = foundPiece.gradient(foundT);
        if (found.kind == Kind.STRAIGHT) {
            return new Measurement(Kind.STRAIGHT, found.typeName, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1,
                    false, true, maxGradient, hereGradient);
        }
        if (found.curves.isEmpty()) {
            return new Measurement(found.kind, found.typeName, Double.NaN, Double.NaN, 1, false, true, maxGradient,
                    hereGradient);
        }
        double min = Double.POSITIVE_INFINITY;
        for (Piece p : found.curves) {
            min = Math.min(min, p.curve.minRadius()[0]);
        }
        // auf dem Bogen der Radius genau dort; auf dem geraden Teil einer Weiche nur nahe ihrer Spitze
        double here = found.curves.contains(foundPiece) ? foundPiece.curve.radius(foundT)
                : here(found.curves, foundPiece.curve.x(foundT), foundPiece.curve.z(foundT));
        return new Measurement(found.kind, found.typeName, min, here, 1, false, true, maxGradient, hereGradient);
    }

    /**
     * Wie nah der Blick an der Mitte von p vorbeigeht: {Abstand, t der naechsten Stelle}. Abgetastet alle
     * PREVIEW_STEP Bloecke; die Hoehe zwischen Anfang und Ende gerade verbunden (genug fuer Steigungen).
     */
    static double[] aim(Piece p, double ex, double ey, double ez, double lx, double ly, double lz, double reach) {
        CurveRadius c = p.curve;
        double polygon = Math.hypot(c.x1 - c.x0, c.z1 - c.z0) + Math.hypot(c.x2 - c.x1, c.z2 - c.z1)
                + Math.hypot(c.x3 - c.x2, c.z3 - c.z2);
        int n = (int) Math.min(8192, Math.max(8, Math.ceil(polygon / PREVIEW_STEP)));
        double[] best = {Double.POSITIVE_INFINITY, 0};
        for (int i = 0; i <= n; i++) {
            aimAt(p, (double) i / n, ex, ey, ez, lx, ly, lz, reach, best);
        }
        // um die beste Stelle feiner (1/32 des Schritts)
        double from = best[1];
        for (int i = -32; i <= 32 && best[0] < Double.POSITIVE_INFINITY; i++) {
            double t = from + i / (32.0 * n);
            if (t >= 0 && t <= 1) {
                aimAt(p, t, ex, ey, ez, lx, ly, lz, reach, best);
            }
        }
        return new double[] {Math.sqrt(Math.max(0, best[0])), best[1]};
    }

    /** Abstand^2 des Blicks zur Stelle t von p; kleiner als best[0]: in best {Abstand^2, t}. */
    private static void aimAt(Piece p, double t, double ex, double ey, double ez, double lx, double ly, double lz,
            double reach, double[] best) {
        CurveRadius c = p.curve;
        double vx = c.x(t) - ex;
        double vy = p.start.y + (p.end.y - p.start.y) * t + PREVIEW_LIFT - ey;
        double vz = c.z(t) - ez;
        double along = vx * lx + vy * ly + vz * lz;
        if (along < 0 || along > reach) {
            return;
        }
        double d2 = vx * vx + vy * vy + vz * vz - along * along;
        if (d2 < best[0]) {
            best[0] = d2;
            best[1] = t;
        }
    }

    /** Die Entwuerfe der Welt (geladene Vorschaubloecke), PREVIEW_LIST_MS lang gemerkt. */
    static List<TileRailPreview> previews(World world) {
        long now = System.currentTimeMillis();
        if (previewWorld.get() != world || now - previewTime > PREVIEW_LIST_MS || now < previewTime) {
            previewList = world.getBlockEntities(TileRailPreview.class);
            previewWorld = new WeakReference<World>(world);
            previewTime = now;
        }
        return previewList;
    }

    /** Der Entwurf eines Vorschaublocks in Weltkoordinaten (je Info einmal gerechnet), null ohne Info. */
    static Draft draft(World world, TileRailPreview preview) {
        RailInfo info = preview.getRailRenderInfo();
        if (info == null || info.settings == null || info.placementInfo == null) {
            return null;
        }
        Object[] known = DRAFTS.get(preview);
        if (known != null && known[0] == info) {
            return (Draft) known[1];
        }
        Draft d = makeDraft(world, previewBase(preview), info);
        DRAFTS.put(preview, new Object[] {info, d});
        return d;
    }

    /** Ab hier baut Immersive Railroading den Entwurf (und zeichnet ihn): ueber Schienen einen Block tiefer. */
    static Vec3i previewBase(TileRailPreview preview) {
        return preview.isAboveRails() ? preview.getPos().down() : preview.getPos();
    }

    /** Linien eines Entwurfs aus info, gebaut ab base; null fuer eine Drehscheibe (kein Gleisbogen). */
    static Draft makeDraft(World world, Vec3i base, RailInfo info) {
        TrackItems type = info.settings.type;
        String name = name(type);
        List<Piece> curves = new ArrayList<Piece>(1);
        List<Piece> all = new ArrayList<Piece>(2);
        switch (type) {
            case STRAIGHT:
            case SLOPE: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    all.add(toWorld(base, info, ((BuilderCubicCurve) b).getCurve()));
                }
                return new Draft(Kind.STRAIGHT, name, curves, all);
            }
            case CROSSING: {
                // wie TrackSpeedMap: zwei Geraden ueber 3 Bloecke durch die Mitte
                Vec3d place = info.placementInfo.placementPosition;
                double ox = base.x + place.x, oy = base.y + place.y, oz = base.z + place.z;
                double r = 1.5 * info.settings.gauge.scale();
                all.add(line(ox - r, oy, oz, ox + r, oy, oz));
                all.add(line(ox, oy, oz - r, ox, oy, oz + r));
                return new Draft(Kind.STRAIGHT, name, curves, all);
            }
            case TURN:
            case CUSTOM: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    Piece p = toWorld(base, info, ((BuilderCubicCurve) b).getCurve());
                    curves.add(p);
                    all.add(p);
                }
                return new Draft(Kind.CURVE, name, curves, all);
            }
            case SWITCH: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderSwitch) {
                    CubicCurve turn = diverging((BuilderSwitch) b);
                    CubicCurve straight = switchStraight((BuilderSwitch) b);
                    if (turn != null) {
                        Piece p = toWorld(base, info, turn);
                        curves.add(p);
                        all.add(p);
                    }
                    if (straight != null) {
                        all.add(toWorld(base, info, straight));
                    }
                }
                return new Draft(Kind.SWITCH, name, curves, all);
            }
            default:
                return null;
        }
    }

    /** Eine Gerade als Stueck (Kontrollpunkte auf Drittel). */
    static Piece line(double ax, double ay, double az, double bx, double by, double bz) {
        CurveRadius c = new CurveRadius(ax, az, ax + (bx - ax) / 3, az + (bz - az) / 3, ax + 2 * (bx - ax) / 3,
                az + 2 * (bz - az) / 3, bx, bz);
        return new Piece(c, new Vec3d(ax, ay, az), new Vec3d(bx, by, bz));
    }
}
