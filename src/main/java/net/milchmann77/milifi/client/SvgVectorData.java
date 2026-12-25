package net.milchmann77.milifi.client;

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eine SVG als Vektordaten fuer die Grafikkarte: Der Shader (assets/milifi/shaders/svg.frag) rechnet damit fuer jeden
 * Bildpunkt aus, welche Formen ihn zu welchem Anteil bedecken - gestochen scharf in jeder Naehe, mit exakter
 * Kantenglaettung.
 * <p>
 * Die Formen kommen von {@link SvgRecorder} (von unten nach oben, Linien als Umriss). Ihre Raender bleiben Boegen
 * (quadratische Bezierkurven; kubische werden so fein geteilt, dass sie hoechstens {@link #TOLERANCE} Texturbreiten
 * daneben liegen - auch direkt vor der Nase kein Bildpunkt). Ein Raster aus {@link #grid} x grid Zellen haelt fest, was
 * der Shader wo ansehen muss: je Zelle nur die Formen, die sie beruehren, zurechtgeschnitten auf die Zelle mit einem
 * Rand ({@link #margin}) - so weit darf ein Bildpunkt ueber sie hinausragen. Formen, die eine Zelle ganz decken,
 * brauchen keine Kanten, und was unter einer deckenden liegt, entfaellt.
 * <p>
 * Aufbau (Texel zu je vier Zahlen, Verweise ab dem Anfang dieser SVG, Koordinaten 0 bis 1 von oben links):
 * <pre>
 *   0            Lage im Atlas (traegt SvgVectorShader ein)
 *   1            Zellen je Kante, Rand, frei, frei
 *   2 ...        Zellen, zeilenweise:  Verweis, Formen, 0      Formen von unten nach oben
 *                                      Farbe, Deckkraft, 1     ueberall dieselbe Farbe
 *                                      0, 0, 2                 leer
 *   Form         Farbe, Deckkraft, Geraden, Boegen * 2         (Farbe = rot * 65536 + gruen * 256 + blau)
 *                Verweis, Deckkraft, Geraden, Boegen * 2 + 1    Verlauf
 *                danach die Geraden: x1, y1, x2, y2
 *                und die Boegen:     x1, y1, Kontrollpunkt x, y;  x2, y2, 0, 0
 *                keines von beiden = deckt die ganze Zelle
 *   Verlauf      a, b, c, Art   (0 linear, 1 rund; + 2 wiederholt, + 4 gespiegelt)
 *                d, e, f, 0     Ort im Verlauf: x' = a x + b y + c, y' = d x + e y + f
 *                Brennpunkt x, y, 0, 0
 *                256 Farben (rot, gruen, blau, Deckkraft)
 * </pre>
 */
@SideOnly(Side.CLIENT)
final class SvgVectorData {

    /** Groesste Abweichung der Boegen, in Texturbreiten. */
    static final double TOLERANCE = 1.0 / 16384.0;
    /** Fuer die Umrisse der Items: so genau muss die Kante eines Items sein. */
    private static final double OUTLINE_FLATNESS = 1.0 / 512.0;
    /** So viele Kanten darf eine SVG haben - mehr waeren zu viel Arbeit fuer ein Bild. */
    private static final int MAX_EDGES = 60000;
    private static final int MAX_EDGES_PER_CELL = 400;
    /** So viele Kanten je belegter Zelle sind im Schnitt recht; sonst wird das Raster feiner. */
    private static final double WANTED_EDGES = 7.0;
    private static final int[] GRIDS = {8, 16, 32};
    private static final double[] MARGINS = {0.035, 0.03, 0.02};
    /** In Bilderrahmen haengen auch Karten und Plaene, viele Bloecke gross: mehr Kanten, feinere Raster. */
    private static final int PICTURE_EDGES = 250000;
    private static final int[] PICTURE_GRIDS = {8, 16, 32, 64, 128, 256};
    private static final double[] PICTURE_MARGINS = {0.035, 0.03, 0.02, 0.01, 0.005, 0.0025};
    /** 16 MB im Grafikspeicher. */
    private static final int PICTURE_TEXELS = 1 << 20;
    /** So viele Texel muss der Shader fuer einen Bildpunkt hoechstens lesen. */
    private static final int PICTURE_TEXELS_PER_CELL = 1000;
    /** Recht sind im Schnitt aller Zellen und in der vollsten so viele; sonst wird das Raster feiner, ... */
    private static final double WANTED_TEXELS = 8.0;
    private static final int WANTED_MOST = 150;
    /** ... solange das wenigstens eines von beiden auf diesen Teil drueckt. */
    private static final double WORTHWHILE = 0.85;
    static final int HEADER = 2;
    static final int RAMP = 256;

    static final int CELL_LIST = 0;
    static final int CELL_COLOR = 1;
    static final int CELL_EMPTY = 2;

    /** Vier Zahlen je Texel. */
    final float[] data;
    final int grid;
    final double margin;
    /**
     * Umriss alles Sichtbaren (0 bis 1 von oben links), geschlossene Zuege: aussen herum und Loecher andersherum. Nur
     * fuer Items; bei Bilderrahmen leer.
     */
    final List<double[]> outline;

    private SvgVectorData(float[] data, int grid, double margin, List<double[]> outline) {
        this.data = data;
        this.grid = grid;
        this.margin = margin;
        this.outline = outline;
    }

    int texels() {
        return data.length / 4;
    }

    /**
     * Die Vektordaten der SVG, quadratisch wie die Textur mit size x size Pixeln.
     *
     * @throws UnsupportedOperationException wenn die SVG etwas enthaelt, das sich nicht als Form aufschreiben laesst
     */
    static SvgVectorData build(byte[] svg, int size) throws Exception {
        SvgRecorder recorder = new SvgRecorder();
        SvgRenderer.read(svg).record(recorder, size, size);
        return build(recorder.fills, size);
    }

    /**
     * Die Vektordaten eines ganzen Bildes fuer Bilderrahmen ({@link FramePictures}) in jedem Seitenverhaeltnis: Auch
     * hier laufen die Koordinaten in beiden Richtungen von 0 bis 1.
     */
    static SvgVectorData picture(SvgRenderer.Drawing drawing, int width, int height) throws Exception {
        SvgRecorder recorder = new SvgRecorder();
        drawing.record(recorder, width, height);
        SvgVectorData data = build(recorder.fills, width, height, true);
        if (data.texels() > PICTURE_TEXELS) {
            throw new UnsupportedOperationException("zu viele Formen (" + data.texels() / 65536 + " MB)");
        }
        return data;
    }

    static SvgVectorData build(List<SvgRecorder.Fill> fills, int size) {
        return build(fills, size, size, false);
    }

    private static SvgVectorData build(List<SvgRecorder.Fill> fills, int width, int height, boolean picture) {
        try {
            return data(fills, width, height, picture);
        } catch (InternalError e) {
            throw new IllegalStateException("Java verrechnet sich an einer der Formen", e);
        }
    }

    private static SvgVectorData data(List<SvgRecorder.Fill> fills, int width, int height, boolean picture) {
        AffineTransform unit = AffineTransform.getScaleInstance(1.0 / width, 1.0 / height);
        int limit = picture ? PICTURE_EDGES : MAX_EDGES;
        List<Layer> layers = new ArrayList<Layer>();
        Area visible = new Area();
        int edges = 0;
        for (SvgRecorder.Fill fill : fills) {
            Layer layer = new Layer();
            layer.loops = curves(fill.shape, unit);
            for (List<double[]> loop : layer.loops) {
                edges += loop.size();
            }
            if (edges > limit) {
                throw new UnsupportedOperationException("zu viele Kanten (mehr als " + limit + ")");
            }
            paint(layer, fill, unit);
            if (layer.alpha <= 0.0F || layer.loops.isEmpty()) {
                continue;
            }
            layers.add(layer);
            if (layer.alpha > 0.1F && !picture) {
                visible.add(fill.shape);
            }
        }
        Cells best = null;
        int[] grids = picture ? PICTURE_GRIDS : GRIDS;
        double[] margins = picture ? PICTURE_MARGINS : MARGINS;
        for (int i = 0; i < grids.length; i++) {
            Cells cells = new Cells(grids[i], margins[i]);
            for (int l = 0; l < layers.size(); l++) {
                cells.split(layers.get(l), layers.get(l).loops, 0, grids[i], 0, grids[i]);
            }
            if (picture && best != null && !cells.better(best)) {
                break;
            }
            best = cells;
            if (picture ? cells.mean() <= WANTED_TEXELS && cells.heaviest() <= WANTED_MOST
                    : cells.average() <= WANTED_EDGES) {
                break;
            }
        }
        if (best.most() > MAX_EDGES_PER_CELL) {
            throw new UnsupportedOperationException("zu viele Kanten auf einem Fleck (" + best.most() + ")");
        }
        if (picture && best.heaviest() > PICTURE_TEXELS_PER_CELL) {
            throw new UnsupportedOperationException("zu viele Formen auf einem Fleck (" + best.heaviest() + ")");
        }
        visible.intersect(new Area(new java.awt.geom.Rectangle2D.Double(0, 0, width, height)));
        return new SvgVectorData(best.pack(), best.grid, best.margin, loops(visible, unit, OUTLINE_FLATNESS));
    }

    // ------------------------------------------------------------------
    // Formen
    // ------------------------------------------------------------------

    /** Eine Form: ihre Raender und womit sie gefuellt ist. */
    private static final class Layer {
        /** Geschlossene Zuege aus Geraden {x1, y1, x2, y2} und Boegen {x1, y1, Kontrollpunkt x, y, x2, y2}. */
        List<List<double[]>> loops;
        float alpha;
        int color;
        /** null = eine Farbe; sonst Lage, Brennpunkt und 256 Farben des Verlaufs, fertig als Texel. */
        float[] gradient;

        boolean opaque() {
            return gradient == null && alpha >= 1.0F;
        }
    }

    /** Die Raender einer Flaeche als Geraden und Boegen, jeder fuer sich nur steigend oder fallend (in x und y). */
    private static List<List<double[]>> curves(Area shape, AffineTransform transform) {
        List<List<double[]>> out = new ArrayList<List<double[]>>();
        List<double[]> loop = new ArrayList<double[]>();
        double[] c = new double[6];
        double x = 0.0;
        double y = 0.0;
        double startX = 0.0;
        double startY = 0.0;
        for (PathIterator it = shape.getPathIterator(transform); !it.isDone(); it.next()) {
            switch (it.currentSegment(c)) {
                case PathIterator.SEG_MOVETO:
                    close(out, loop, x, y, startX, startY);
                    loop = new ArrayList<double[]>();
                    startX = c[0];
                    startY = c[1];
                    x = startX;
                    y = startY;
                    break;
                case PathIterator.SEG_LINETO:
                    line(loop, x, y, c[0], c[1]);
                    x = c[0];
                    y = c[1];
                    break;
                case PathIterator.SEG_QUADTO:
                    arc(loop, x, y, c[0], c[1], c[2], c[3]);
                    x = c[2];
                    y = c[3];
                    break;
                case PathIterator.SEG_CUBICTO:
                    cubic(loop, x, y, c);
                    x = c[4];
                    y = c[5];
                    break;
                default:
                    close(out, loop, x, y, startX, startY);
                    loop = new ArrayList<double[]>();
                    x = startX;
                    y = startY;
                    break;
            }
        }
        close(out, loop, x, y, startX, startY);
        return out;
    }

    private static void close(List<List<double[]>> out, List<double[]> loop, double x, double y, double startX,
            double startY) {
        if (!loop.isEmpty()) {
            line(loop, x, y, startX, startY);
            out.add(loop);
        }
    }

    private static void line(List<double[]> loop, double x1, double y1, double x2, double y2) {
        if (x1 != x2 || y1 != y2) {
            loop.add(new double[] {x1, y1, x2, y2});
        }
    }

    /** Ein quadratischer Bogen, geteilt, wo er in x oder y umkehrt; fast gerade wird er eine Gerade. */
    private static void arc(List<double[]> loop, double x1, double y1, double cx, double cy, double x2, double y2) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        double off = Math.abs((cx - x1) * (y2 - y1) - (cy - y1) * (x2 - x1));
        if (length > 0.0 && off <= length * TOLERANCE && (cx - x1) * (x2 - cx) + (cy - y1) * (y2 - cy) >= 0.0) {
            line(loop, x1, y1, x2, y2);
            return;
        }
        double t = turn(x1, cx, x2);
        double u = turn(y1, cy, y2);
        if (t > u) {
            double swap = t;
            t = u;
            u = swap;
        }
        double[] rest = {x1, y1, cx, cy, x2, y2};
        if (t > 0.0) {
            double[][] halves = halves(rest, t);
            straighten(halves);
            loop.add(halves[0]);
            rest = halves[1];
            u = (u - t) / (1.0 - t);
        }
        if (u > 0.0 && u < 1.0) {
            double[][] halves = halves(rest, u);
            straighten(halves);
            loop.add(halves[0]);
            rest = halves[1];
        }
        loop.add(rest);
    }

    /** Wo der Bogen umkehrt (0 bis 1, ausschliesslich); 0 = nirgends. */
    private static double turn(double a, double c, double b) {
        double d = a - 2.0 * c + b;
        double t = d == 0.0 ? 0.0 : (a - c) / d;
        return t > 1.0E-9 && t < 1.0 - 1.0E-9 ? t : 0.0;
    }

    /** An einer Umkehr steht die Tangente senkrecht oder waagerecht - Rundungsfehler duerfen das nicht verderben. */
    private static void straighten(double[][] halves) {
        double[] a = halves[0];
        double[] b = halves[1];
        for (int axis = 0; axis < 2; axis++) {
            double low = Math.min(a[axis], a[4 + axis]);
            double high = Math.max(a[axis], a[4 + axis]);
            a[2 + axis] = Math.max(low, Math.min(high, a[2 + axis]));
            low = Math.min(b[axis], b[4 + axis]);
            high = Math.max(b[axis], b[4 + axis]);
            // die zweite Haelfte kehrt vielleicht in der anderen Richtung noch einmal um
            if (Math.abs(b[2 + axis] - b[axis]) < 1.0E-9) {
                b[2 + axis] = Math.max(low, Math.min(high, b[2 + axis]));
            }
        }
    }

    /** Teilt einen quadratischen Bogen bei t in zwei. */
    private static double[][] halves(double[] q, double t) {
        double ax = q[0] + (q[2] - q[0]) * t;
        double ay = q[1] + (q[3] - q[1]) * t;
        double bx = q[2] + (q[4] - q[2]) * t;
        double by = q[3] + (q[5] - q[3]) * t;
        double x = ax + (bx - ax) * t;
        double y = ay + (by - ay) * t;
        return new double[][] {{q[0], q[1], ax, ay, x, y}, {x, y, bx, by, q[4], q[5]}};
    }

    /** Ein kubischer Bogen als so viele quadratische, dass keiner weiter als TOLERANCE daneben liegt. */
    private static void cubic(List<double[]> loop, double x0, double y0, double[] c) {
        double dx = c[4] - 3.0 * c[2] + 3.0 * c[0] - x0;
        double dy = c[5] - 3.0 * c[3] + 3.0 * c[1] - y0;
        int parts = (int) Math.ceil(Math.cbrt(Math.hypot(dx, dy) * Math.sqrt(3.0) / 36.0 / TOLERANCE));
        parts = Math.max(1, Math.min(64, parts));
        double x1 = x0;
        double y1 = y0;
        for (int i = 1; i <= parts; i++) {
            double t0 = (double) (i - 1) / parts;
            double t1 = (double) i / parts;
            double x2 = i == parts ? c[4] : at(x0, c[0], c[2], c[4], t1);
            double y2 = i == parts ? c[5] : at(y0, c[1], c[3], c[5], t1);
            // Kontrollpunkte des Stuecks: Endpunkte plus ein Drittel der Ableitung
            double h = (t1 - t0) / 3.0;
            double ax = x1 + slope(x0, c[0], c[2], c[4], t0) * h;
            double ay = y1 + slope(y0, c[1], c[3], c[5], t0) * h;
            double bx = x2 - slope(x0, c[0], c[2], c[4], t1) * h;
            double by = y2 - slope(y0, c[1], c[3], c[5], t1) * h;
            arc(loop, x1, y1, (3.0 * (ax + bx) - x1 - x2) / 4.0, (3.0 * (ay + by) - y1 - y2) / 4.0, x2, y2);
            x1 = x2;
            y1 = y2;
        }
    }

    private static double at(double a, double b, double c, double d, double t) {
        double u = 1.0 - t;
        return u * u * u * a + 3.0 * u * u * t * b + 3.0 * u * t * t * c + t * t * t * d;
    }

    private static double slope(double a, double b, double c, double d, double t) {
        double u = 1.0 - t;
        return 3.0 * (u * u * (b - a) + 2.0 * u * t * (c - b) + t * t * (d - c));
    }

    /** Die Raender einer Flaeche als Vielecke (x, y, x, y ...); Loecher laufen andersherum als die Aussenraender. */
    private static List<double[]> loops(Area shape, AffineTransform transform, double flatness) {
        List<double[]> out = new ArrayList<double[]>();
        double[] points = new double[256];
        int count = 0;
        double[] c = new double[6];
        for (PathIterator it = shape.getPathIterator(transform, flatness); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_LINETO || type == PathIterator.SEG_MOVETO) {
                if (type == PathIterator.SEG_MOVETO) {
                    add(out, points, count);
                    count = 0;
                }
                if (count + 2 > points.length) {
                    points = Arrays.copyOf(points, points.length * 2);
                }
                if (count == 0 || points[count - 2] != c[0] || points[count - 1] != c[1]) {
                    points[count++] = c[0];
                    points[count++] = c[1];
                }
            } else if (type == PathIterator.SEG_CLOSE) {
                add(out, points, count);
                count = 0;
            }
        }
        add(out, points, count);
        return out;
    }

    private static void add(List<double[]> out, double[] points, int count) {
        while (count >= 4 && points[0] == points[count - 2] && points[1] == points[count - 1]) {
            count -= 2;
        }
        if (count >= 6) {
            out.add(Arrays.copyOf(points, count));
        }
    }

    private static void paint(Layer layer, SvgRecorder.Fill fill, AffineTransform unit) {
        Paint paint = fill.paint;
        if (paint instanceof Color) {
            solid(layer, (Color) paint, fill.alpha);
        } else if (paint instanceof MultipleGradientPaint) {
            gradient(layer, (MultipleGradientPaint) paint, fill, unit);
        } else {
            throw new UnsupportedOperationException("Fuellung mit " + paint.getClass().getSimpleName());
        }
    }

    private static void solid(Layer layer, Color color, float alpha) {
        layer.color = color.getRGB() & 0xFFFFFF;
        layer.alpha = alpha * color.getAlpha() / 255.0F;
    }

    private static void gradient(Layer layer, MultipleGradientPaint paint, SvgRecorder.Fill fill,
            AffineTransform unit) {
        Color[] colors = paint.getColors();
        // vom Verlauf ueber die SVG in die Textur - und zurueck
        AffineTransform back = new AffineTransform(unit);
        back.concatenate(fill.transform);
        back.concatenate(paint.getTransform());
        try {
            back.invert();
        } catch (NoninvertibleTransformException e) {
            solid(layer, colors[colors.length - 1], fill.alpha);
            return;
        }
        AffineTransform place = new AffineTransform();
        float[] focus = new float[2];
        int kind;
        if (paint instanceof LinearGradientPaint) {
            Point2D p1 = ((LinearGradientPaint) paint).getStartPoint();
            Point2D p2 = ((LinearGradientPaint) paint).getEndPoint();
            double dx = p2.getX() - p1.getX();
            double dy = p2.getY() - p1.getY();
            double length = dx * dx + dy * dy;
            // Anfang bei x' = 0, Ende bei x' = 1
            place.setTransform(dx / length, -dy / length, dy / length, dx / length, 0, 0);
            place.translate(-p1.getX(), -p1.getY());
            kind = 0;
        } else if (paint instanceof RadialGradientPaint) {
            RadialGradientPaint radial = (RadialGradientPaint) paint;
            Point2D center = radial.getCenterPoint();
            double r = radial.getRadius();
            place.scale(1.0 / r, 1.0 / r);
            place.translate(-center.getX(), -center.getY());
            double fx = (radial.getFocusPoint().getX() - center.getX()) / r;
            double fy = (radial.getFocusPoint().getY() - center.getY()) / r;
            // wie Java2D: der Brennpunkt bleibt im Kreis
            double out = Math.sqrt(fx * fx + fy * fy) / 0.99;
            focus[0] = (float) (out > 1.0 ? fx / out : fx);
            focus[1] = (float) (out > 1.0 ? fy / out : fy);
            kind = 1;
        } else {
            throw new UnsupportedOperationException("Verlauf " + paint.getClass().getSimpleName());
        }
        if (paint.getCycleMethod() == MultipleGradientPaint.CycleMethod.REPEAT) {
            kind += 2;
        } else if (paint.getCycleMethod() == MultipleGradientPaint.CycleMethod.REFLECT) {
            kind += 4;
        }
        place.concatenate(back);
        float[] g = new float[(3 + RAMP) * 4];
        g[0] = (float) place.getScaleX();
        g[1] = (float) place.getShearX();
        g[2] = (float) place.getTranslateX();
        g[3] = kind;
        g[4] = (float) place.getShearY();
        g[5] = (float) place.getScaleY();
        g[6] = (float) place.getTranslateY();
        g[8] = focus[0];
        g[9] = focus[1];
        ramp(g, 12, paint.getFractions(), colors);
        layer.gradient = g;
        layer.alpha = fill.alpha;
    }

    /** 256 Farben von 0 bis 1, dazwischen wie Java2D gerade Linien in sRGB. */
    private static void ramp(float[] g, int at, float[] fractions, Color[] colors) {
        float[] from = new float[4];
        float[] to = new float[4];
        for (int i = 0; i < RAMP; i++) {
            float t = i / (RAMP - 1.0F);
            int s = 0;
            while (s < fractions.length - 1 && fractions[s + 1] < t) {
                s++;
            }
            int e = Math.min(s + 1, fractions.length - 1);
            float span = fractions[e] - fractions[s];
            float part = t <= fractions[s] ? 0.0F : span <= 0.0F ? 1.0F : Math.min(1.0F, (t - fractions[s]) / span);
            colors[s].getRGBComponents(from);
            colors[e].getRGBComponents(to);
            for (int c = 0; c < 4; c++) {
                g[at + i * 4 + c] = from[c] + (to[c] - from[c]) * part;
            }
        }
    }

    // ------------------------------------------------------------------
    // Zellen
    // ------------------------------------------------------------------

    /** Was von einer Form in einer Zelle liegt. */
    private static final class Piece {
        final Layer layer;
        /** Geraden und Boegen; beide leer = deckt die ganze Zelle. */
        final List<double[]> lines = new ArrayList<double[]>();
        final List<double[]> arcs = new ArrayList<double[]>();

        Piece(Layer layer) {
            this.layer = layer;
        }

        int count() {
            return lines.size() + arcs.size();
        }

        int texels() {
            return 1 + lines.size() + 2 * arcs.size();
        }
    }

    private static final class Cells {
        final int grid;
        final double margin;
        final List<List<Piece>> cells = new ArrayList<List<Piece>>();

        Cells(int grid, double margin) {
            this.grid = grid;
            this.margin = margin;
            for (int i = 0; i < grid * grid; i++) {
                cells.add(new ArrayList<Piece>(2));
            }
        }

        double low(int cell) {
            return Math.max(0.0, (double) cell / grid - margin);
        }

        double high(int cell) {
            return Math.min(1.0, (double) cell / grid + margin);
        }

        /** Verteilt die Form auf die Zellen x0 bis x1 und y0 bis y1 (ohne x1, y1), jedes Mal in zwei Haelften. */
        void split(Layer layer, List<List<double[]>> loops, int x0, int x1, int y0, int y1) {
            if (x1 - x0 == grid && y1 - y0 == grid) {
                loops = cut(cut(cut(cut(loops, 0, 0.0, true), 0, 1.0, false), 1, 0.0, true), 1, 1.0, false);
            }
            if (loops.isEmpty()) {
                return;
            }
            if (x1 - x0 == 1 && y1 - y0 == 1) {
                leaf(layer, loops, x0, y0);
            } else if (x1 - x0 >= y1 - y0) {
                int mid = (x0 + x1) / 2;
                split(layer, cut(loops, 0, high(mid), false), x0, mid, y0, y1);
                split(layer, cut(loops, 0, low(mid), true), mid, x1, y0, y1);
            } else {
                int mid = (y0 + y1) / 2;
                split(layer, cut(loops, 1, high(mid), false), x0, x1, y0, mid);
                split(layer, cut(loops, 1, low(mid), true), x0, x1, mid, y1);
            }
        }

        private void leaf(Layer layer, List<List<double[]>> loops, int x, int y) {
            double left = low(x);
            double right = high(x + 1);
            double top = low(y);
            double bottom = high(y + 1);
            double all = (right - left) * (bottom - top);
            double area = 0.0;
            for (List<double[]> loop : loops) {
                area += area(loop);
            }
            area = Math.abs(area);
            if (area <= all * 1.0E-7) {
                return;
            }
            List<Piece> cell = cells.get(y * grid + x);
            Piece piece = new Piece(layer);
            if (area >= all * (1.0 - 1.0E-7)) {
                if (layer.opaque()) {
                    cell.clear();
                }
                cell.add(piece);
                return;
            }
            collect(piece, loops, left, right, top, bottom);
            if (piece.count() > 0) {
                cell.add(piece);
            }
        }

        double average() {
            long edges = 0;
            int used = 0;
            for (List<Piece> cell : cells) {
                int n = count(cell);
                edges += n;
                used += n > 0 ? 1 : 0;
            }
            return used == 0 ? 0.0 : (double) edges / used;
        }

        /** Texel, die der Shader im Schnitt aller Zellen lesen muss. */
        double mean() {
            long texels = 0;
            for (List<Piece> cell : cells) {
                for (Piece piece : cell) {
                    texels += piece.texels();
                }
            }
            return (double) texels / cells.size();
        }

        /** Lohnt sich dieses Raster gegenueber dem groeberen? Es darf auch nicht zu viel Speicher brauchen. */
        boolean better(Cells coarser) {
            return mean() * cells.size() + cells.size() <= PICTURE_TEXELS && (mean() <= coarser.mean() * WORTHWHILE
                    || heaviest() <= coarser.heaviest() * WORTHWHILE);
        }

        int most() {
            int most = 0;
            for (List<Piece> cell : cells) {
                most = Math.max(most, count(cell));
            }
            return most;
        }

        /** Texel der Zelle, die am meisten hat. */
        int heaviest() {
            int most = 0;
            for (List<Piece> cell : cells) {
                int n = 0;
                for (Piece piece : cell) {
                    n += piece.texels();
                }
                most = Math.max(most, n);
            }
            return most;
        }

        private static int count(List<Piece> cell) {
            int n = 0;
            for (Piece piece : cell) {
                n += piece.count();
            }
            return n;
        }

        float[] pack() {
            Map<Layer, Integer> gradients = new IdentityHashMap<Layer, Integer>();
            int texels = HEADER + grid * grid;
            for (List<Piece> cell : cells) {
                for (Piece piece : cell) {
                    if (kind(cell) == CELL_LIST) {
                        texels += piece.texels();
                    }
                    if (piece.layer.gradient != null) {
                        gradients.put(piece.layer, null);
                    }
                }
            }
            for (Map.Entry<Layer, Integer> entry : gradients.entrySet()) {
                entry.setValue(Integer.valueOf(texels));
                texels += entry.getKey().gradient.length / 4;
            }
            float[] out = new float[texels * 4];
            out[4] = grid;
            out[5] = (float) margin;
            int at = HEADER + grid * grid;
            for (int c = 0; c < cells.size(); c++) {
                List<Piece> cell = cells.get(c);
                int t = (HEADER + c) * 4;
                int kind = kind(cell);
                out[t + 2] = kind;
                if (kind == CELL_COLOR) {
                    out[t] = cell.get(0).layer.color;
                    out[t + 1] = cell.get(0).layer.alpha;
                } else if (kind == CELL_LIST) {
                    out[t] = at;
                    out[t + 1] = cell.size();
                    for (Piece piece : cell) {
                        boolean gradient = piece.layer.gradient != null;
                        out[at * 4] = gradient ? gradients.get(piece.layer).intValue() : piece.layer.color;
                        out[at * 4 + 1] = piece.layer.alpha;
                        out[at * 4 + 2] = piece.lines.size();
                        out[at * 4 + 3] = piece.arcs.size() * 2 + (gradient ? 1 : 0);
                        at++;
                        for (double[] line : piece.lines) {
                            at = put(out, at, line);
                        }
                        for (double[] arc : piece.arcs) {
                            at = put(out, at, arc);
                        }
                    }
                }
            }
            for (Map.Entry<Layer, Integer> entry : gradients.entrySet()) {
                float[] g = entry.getKey().gradient;
                System.arraycopy(g, 0, out, entry.getValue().intValue() * 4, g.length);
            }
            return out;
        }

        private static int put(float[] out, int at, double[] numbers) {
            for (int i = 0; i < numbers.length; i++) {
                out[at * 4 + i] = (float) numbers[i];
            }
            return at + (numbers.length + 3) / 4;
        }

        private static int kind(List<Piece> cell) {
            if (cell.isEmpty()) {
                return CELL_EMPTY;
            }
            return cell.size() == 1 && cell.get(0).count() == 0 && cell.get(0).layer.gradient == null ? CELL_COLOR
                    : CELL_LIST;
        }
    }

    /** Flaeche eines geschlossenen Zugs mit Vorzeichen (je nachdem, wie herum er laeuft). */
    private static double area(List<double[]> loop) {
        double sum = 0.0;
        for (double[] e : loop) {
            int end = e.length - 2;
            sum += (e[0] * e[end + 1] - e[end] * e[1]) / 2.0;
            if (e.length == 6) {
                // zwischen Bogen und Sehne liegen zwei Drittel des Dreiecks mit dem Kontrollpunkt
                sum += ((e[2] - e[0]) * (e[5] - e[1]) - (e[4] - e[0]) * (e[3] - e[1])) / 3.0;
            }
        }
        return sum;
    }

    /**
     * Schneidet geschlossene Zuege an einer senkrechten (axis 0) oder waagerechten Linie ab und schliesst sie auf der
     * Linie wieder. Neue Punkte liegen genau auf bound - daran erkennt {@link #collect} die Kanten am Rand. Jede Kante
     * steigt oder faellt nur, also schneidet die Linie jede hoechstens einmal.
     */
    private static List<List<double[]>> cut(List<List<double[]>> loops, int axis, double bound, boolean above) {
        List<List<double[]>> out = new ArrayList<List<double[]>>(loops.size());
        for (List<double[]> loop : loops) {
            int first = -1;
            boolean outside = false;
            for (int i = 0; i < loop.size(); i++) {
                if (!inside(loop.get(i)[axis], bound, above)) {
                    outside = true;
                } else if (first < 0) {
                    first = i;
                }
            }
            if (!outside) {
                out.add(loop);
            }
            if (!outside || first < 0) {
                continue;
            }
            List<double[]> cut = new ArrayList<double[]>(loop.size() + 2);
            double exitX = 0.0;
            double exitY = 0.0;
            for (int i = 0; i < loop.size(); i++) {
                double[] e = loop.get((first + i) % loop.size());
                int end = e.length - 2;
                boolean from = inside(e[axis], bound, above);
                boolean to = inside(e[end + axis], bound, above);
                if (from && to) {
                    cut.add(e);
                } else if (from != to) {
                    double[][] halves = divide(e, axis, bound);
                    double[] kept = halves[from ? 0 : 1];
                    if (from) {
                        end = kept.length - 2;
                        exitX = kept[end];
                        exitY = kept[end + 1];
                        if (kept[0] != exitX || kept[1] != exitY) {
                            cut.add(kept);
                        }
                    } else {
                        line(cut, exitX, exitY, kept[0], kept[1]);
                        end = kept.length - 2;
                        if (kept[0] != kept[end] || kept[1] != kept[end + 1]) {
                            cut.add(kept);
                        }
                    }
                }
            }
            if (cut.size() >= 2) {
                out.add(cut);
            }
        }
        return out;
    }

    private static boolean inside(double value, double bound, boolean above) {
        return above ? value >= bound : value <= bound;
    }

    /** Teilt eine Kante dort, wo sie die Linie schneidet; ihre Enden liegen auf verschiedenen Seiten. */
    private static double[][] divide(double[] e, int axis, double bound) {
        double a = e[axis];
        double b = e[e.length - 2 + axis];
        if (e.length == 4) {
            double t = (bound - a) / (b - a);
            double[] point = new double[2];
            point[axis] = bound;
            point[1 - axis] = e[1 - axis] + (e[3 - axis] - e[1 - axis]) * t;
            return new double[][] {{e[0], e[1], point[0], point[1]}, {point[0], point[1], e[2], e[3]}};
        }
        double c = e[2 + axis];
        // a + 2 t (c - a) + t^2 (a - 2 c + b) = bound; genau eine Loesung zwischen 0 und 1
        double p = c - a;
        double q = a - 2.0 * c + b;
        double root = Math.sqrt(Math.max(0.0, p * p - q * (a - bound)));
        double down = p + (b >= a ? root : -root);
        double t = down != 0.0 ? (bound - a) / down : 0.5;
        t = Math.max(0.0, Math.min(1.0, t));
        double[][] halves = halves(e, t);
        halves[0][4 + axis] = bound;
        halves[1][axis] = bound;
        for (int i = 0; i < 2; i++) {
            // weiter nur steigend oder fallend, auch nach dem Runden
            double low = Math.min(halves[i][axis], halves[i][4 + axis]);
            double high = Math.max(halves[i][axis], halves[i][4 + axis]);
            halves[i][2 + axis] = Math.max(low, Math.min(high, halves[i][2 + axis]));
        }
        return halves;
    }

    /**
     * Alle Kanten einer Zelle. Die auf ihrem Rand entstehen beim Schneiden oft doppelt und gegenlaeufig; sie werden zu
     * moeglichst wenigen zusammengefasst (fuer die Flaeche zaehlt nur die Summe).
     */
    private static void collect(Piece piece, List<List<double[]>> loops, double left, double right, double top,
            double bottom) {
        List<double[]> onLeft = new ArrayList<double[]>();
        List<double[]> onRight = new ArrayList<double[]>();
        List<double[]> onTop = new ArrayList<double[]>();
        List<double[]> onBottom = new ArrayList<double[]>();
        for (List<double[]> loop : loops) {
            for (double[] e : loop) {
                if (e.length == 6) {
                    piece.arcs.add(e);
                } else if (e[0] == left && e[2] == left) {
                    onLeft.add(new double[] {e[1], e[3]});
                } else if (e[0] == right && e[2] == right) {
                    onRight.add(new double[] {e[1], e[3]});
                } else if (e[1] == top && e[3] == top) {
                    onTop.add(new double[] {e[0], e[2]});
                } else if (e[1] == bottom && e[3] == bottom) {
                    onBottom.add(new double[] {e[0], e[2]});
                } else {
                    piece.lines.add(e);
                }
            }
        }
        for (double[] r : merge(onLeft)) {
            piece.lines.add(new double[] {left, r[0], left, r[1]});
        }
        for (double[] r : merge(onRight)) {
            piece.lines.add(new double[] {right, r[0], right, r[1]});
        }
        for (double[] r : merge(onTop)) {
            piece.lines.add(new double[] {r[0], top, r[1], top});
        }
        for (double[] r : merge(onBottom)) {
            piece.lines.add(new double[] {r[0], bottom, r[1], bottom});
        }
    }

    /** Strecken auf einer Linie (von, bis - auch rueckwaerts) zu denselben, aber ohne Doppeltes und Gegenlaeufiges. */
    static List<double[]> merge(List<double[]> spans) {
        List<double[]> out = new ArrayList<double[]>();
        if (spans.isEmpty()) {
            return out;
        }
        double[] stops = new double[spans.size() * 2];
        for (int i = 0; i < spans.size(); i++) {
            stops[i * 2] = spans.get(i)[0];
            stops[i * 2 + 1] = spans.get(i)[1];
        }
        Arrays.sort(stops);
        int last = 0;
        double start = 0.0;
        for (int i = 0; i < stops.length; i++) {
            if (i > 0 && stops[i] == stops[i - 1]) {
                continue;
            }
            // wie oft die Strecke gleich nach diesem Halt vorwaerts (+) oder rueckwaerts (-) belegt ist
            int net = 0;
            for (double[] span : spans) {
                if (span[0] <= stops[i] && span[1] > stops[i]) {
                    net++;
                } else if (span[1] <= stops[i] && span[0] > stops[i]) {
                    net--;
                }
            }
            if (net != last) {
                for (int k = Math.abs(last); k > 0; k--) {
                    out.add(last > 0 ? new double[] {start, stops[i]} : new double[] {stops[i], start});
                }
                start = stops[i];
                last = net;
            }
        }
        return out;
    }
}
