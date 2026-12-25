package net.milchmann77.milifi.client;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import net.milchmann77.milifi.util.FrameAddress;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zeichnet eine gelesene SVG - in ein Bild oder in {@link SvgRecorder}, der nur die Formen aufschreibt. Ersetzt seit dem
 * 25.12.2026 svgSalamander, das viele gewoehnliche SVGs falsch oder gar nicht zeichnete (currentColor, Prozentwerte,
 * symbol, Masken, mehrere Ausschnitte, Pfeilspitzen ...). Verglichen mit Chromium an einigen tausend Dateien.
 * <p>
 * Kann: alle Grundformen, Pfade, Striche mit Strichelung, Verlaeufe, Muster, Marker, Ausschnitte (clipPath, exakt mit
 * Kantenglaettung), Masken, Filter ({@link SvgFilter}), Deckkraft und Mischen von Gruppen, use, symbol, svg in svg,
 * switch, Text ({@link SvgText}), eingebettete Bilder. Nicht: Animationen (es gilt der Anfang), Skripte, foreignObject.
 * Nichts wird nachgeladen.
 * <p>
 * Koordinaten: "Seite" ist das Bild in Pixeln. Eine {@link View} haelt fest, wie die Koordinaten eines Elements dorthin
 * kommen, was davon sichtbar ist und worauf sich Prozentwerte beziehen. Gruppen, die erst fuer sich gezeichnet und dann
 * als Ganzes eingesetzt werden muessen, bekommen eine eigene {@link Layer}.
 */
@SideOnly(Side.CLIENT)
final class SvgPainter {

    private static final String SVG = "http://www.w3.org/2000/svg";
    private static final String XLINK = "http://www.w3.org/1999/xlink";
    private static final Set<String> SHAPES = new HashSet<String>(Arrays.asList("path", "rect", "circle", "ellipse",
            "line", "polyline", "polygon"));
    private static final Set<String> DRAWN = new HashSet<String>(Arrays.asList("path", "rect", "circle", "ellipse",
            "line", "polyline", "polygon", "g", "a", "svg", "use", "switch", "text", "image"));
    /** So lange darf eine SVG brauchen: Mit ein paar Zeilen use laesst sich beliebig viel Arbeit verlangen. */
    private static final long MAX_NANOS = 30000000000L;
    private static final int MAX_DEPTH = 400;
    private static final int MAX_TILES = 4000;
    private static final int MAX_DASHES = 20000;
    /** Feinere Strichelung (in Pixeln) sieht niemand. */
    private static final double MIN_DASH = 0.05;
    /** Duennere Striche (in Pixeln) auch nicht. */
    private static final double THINNEST = 0.001;
    /** So viele Pixel neben dem Bild fangen die Formen an, von denen nur das im Bild gezeichnet wird. */
    private static final double FAR = 1.0E6;
    /** So stark darf ein Element (als Flaeche) vergroessert sein; darueber ist nichts mehr zu erkennen. */
    private static final double MAX_SCALE = 1.0E30;

    final SvgCss css;
    private final Element root;
    private final Map<String, Element> ids = new HashMap<String, Element>();
    /** Eingebettete Bilder: ein BufferedImage, eine SvgRenderer.Drawing oder "" fuer ein unlesbares. */
    private final Map<Element, Object> images = new IdentityHashMap<Element, Object>();
    /** Was gerade gezeichnet wird: Kommt es ueber Verweise in sich selbst noch einmal vor, entfaellt es dort. */
    private final Set<Element> active = Collections.newSetFromMap(new IdentityHashMap<Element, Boolean>());
    private long deadline;
    private int work;
    private int depth;
    /** Pixel der Seite je Pixel der SVG in ihrer eigenen Groesse. */
    private double pixels = 1.0;

    /** Eine Flaeche, auf die gezeichnet wird: das Bild selbst oder ein Zwischenbild an der Stelle x, y der Seite. */
    static final class Layer {
        final Graphics2D g;
        final BufferedImage image;
        final int x;
        final int y;
        /** Nur messen statt zeichnen: Umfang der Formen ohne und mit ihren Strichen. */
        Rectangle2D geometry;
        Rectangle2D painted;
        final boolean measure;

        Layer(Graphics2D g, BufferedImage image, int x, int y) {
            this.g = g;
            this.image = image;
            this.x = x;
            this.y = y;
            this.measure = g == null;
        }

        boolean vector() {
            return g instanceof SvgRecorder;
        }
    }

    /** Wie die Koordinaten auf die Seite kommen (at), was sichtbar ist (clip, auf der Seite; null = alles). */
    static final class View {
        final AffineTransform at;
        final Area clip;
        final double width;
        final double height;

        View(AffineTransform at, Area clip, double width, double height) {
            this.at = at;
            this.clip = clip;
            this.width = width;
            this.height = height;
        }

        View moved(AffineTransform by) {
            if (by == null) {
                return this;
            }
            AffineTransform t = new AffineTransform(at);
            t.concatenate(by);
            return new View(t, clip, width, height);
        }

        View clipped(Area area) {
            Area both = new Area(area);
            if (clip != null) {
                both.intersect(clip);
            }
            return new View(at, both, width, height);
        }

        View sized(double w, double h) {
            return new View(at, clip, w, h);
        }

        double diagonal() {
            return Math.sqrt((width * width + height * height) / 2.0);
        }
    }

    SvgPainter(Document document) {
        root = document.getDocumentElement();
        css = new SvgCss(document);
        NodeList all = document.getElementsByTagNameNS("*", "*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            String id = e.getAttribute("id").trim();
            if (!id.isEmpty() && !ids.containsKey(id)) {
                ids.put(id, e);
            }
        }
    }

    /**
     * Alles in ein Bild von w x h Pixeln, mit at von den Koordinaten der SVG (width x height) dorthin. pixels: so viel
     * mal so gross ist es wie sie selbst.
     */
    void paint(Graphics2D g, BufferedImage image, int w, int h, AffineTransform at, double width, double height,
            double pixels) {
        this.pixels = pixels;
        deadline = System.nanoTime() + MAX_NANOS;
        work = 0;
        root(new Layer(g, image, 0, 0), new Rectangle(w, h), new View(new AffineTransform(), null, width, height), at);
    }

    /** Fuer eine SVG als Bild in einer anderen: zeichnet diese dort hinein, in der Zeit, die der anderen noch bleibt. */
    void into(Layer to, View view, Rectangle2D field, AffineTransform at, double width, double height, long until) {
        deadline = until;
        pixels = Math.sqrt(Math.abs(view.at.getDeterminant()));
        root(to, field, view.sized(width, height), at);
    }

    private void root(Layer to, Rectangle2D field, View view, AffineTransform at) {
        depth = 0;
        active.clear();
        SvgCss.Style style = css.style(root, null);
        if (style.is("display", "none")) {
            return;
        }
        String back = style.own("background-color") != null ? style.own("background-color") : style.own("background");
        Integer color = back == null ? null : SvgValues.color(back);
        if (color != null) {
            fill(to, field, new Color(color.intValue() | 0xFF000000), (color.intValue() >>> 24) / 255.0, view);
        }
        layered(to, root, "g", style, view.moved(at));
    }

    /** Die viewBox einer SVG, die keine hat: so weit, wie ihr Inhalt reicht; null, wenn sie leer ist. */
    double[] extent() {
        deadline = System.nanoTime() + MAX_NANOS;
        Layer ruler = new Layer(null, null, 0, 0);
        // 300 x 150 ist das Mass der Browser fuer eine SVG ohne jede Angabe
        group(ruler, root, css.style(root, null), new View(new AffineTransform(), null, 300.0, 150.0));
        return SvgRenderer.extent(ruler.painted);
    }

    // ------------------------------------------------------------------
    // Baum
    // ------------------------------------------------------------------

    private void children(Layer to, Element parent, SvgCss.Style style, View view) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element) {
                draw(to, (Element) n, style, view);
            }
        }
    }

    private void tick() {
        if ((++work & 127) == 0 && System.nanoTime() > deadline) {
            throw new IllegalStateException("zu aufwendig (mehr als " + MAX_NANOS / 1000000000L + " Sekunden)");
        }
    }

    private static boolean isSvg(Element e) {
        return e.getNamespaceURI() == null || SVG.equals(e.getNamespaceURI());
    }

    void draw(Layer to, Element e, SvgCss.Style parent, View outside) {
        String name = SvgCss.name(e);
        if (!DRAWN.contains(name) || !isSvg(e)) {
            return;
        }
        tick();
        SvgCss.Style style = css.style(e, parent);
        if (style.is("display", "none")) {
            return;
        }
        if (++depth > MAX_DEPTH) {
            throw new IllegalStateException("viel zu tief verschachtelt");
        }
        boolean mine = active.add(e);
        try {
            View view = outside.moved(transform(e, name, style, outside));
            double size = Math.abs(view.at.getDeterminant());
            if (size > 0.0 && size < MAX_SCALE) {
                layered(to, e, name, style, view);
            }
        } catch (InternalError ex) {
            // Java verrechnet sich bei manchen hauchduennen Formen: ohne dieses Element weiter
        } finally {
            depth--;
            if (mine) {
                active.remove(e);
            }
        }
    }

    private AffineTransform transform(Element e, String name, SvgCss.Style style, View view) {
        AffineTransform t = SvgValues.transform(style.get("transform"));
        String origin = t == null ? null : style.get("transform-origin");
        if (origin == null) {
            return t;
        }
        Rectangle2D box = new Rectangle2D.Double(0.0, 0.0, view.width, view.height);
        if (style.is("transform-box", "fill-box") || style.is("transform-box", "content-box")) {
            box = bounds(e, name, style, view, false);
            if (box == null) {
                return t;
            }
        }
        String[] parts = origin.trim().toLowerCase(Locale.ROOT).split("\\s+");
        boolean swapped = "top".equals(parts[0]) || "bottom".equals(parts[0]);
        double x = origin(swapped ? parts.length > 1 ? parts[1] : "center" : parts[0], box.getX(), box.getWidth());
        double y = origin(swapped ? parts[0] : parts.length > 1 ? parts[1] : "center", box.getY(), box.getHeight());
        AffineTransform around = AffineTransform.getTranslateInstance(x, y);
        around.concatenate(t);
        around.translate(-x, -y);
        return around;
    }

    private static double origin(String text, double from, double size) {
        switch (text) {
            case "left":
            case "top":
                return from;
            case "center":
                return from + size / 2.0;
            case "right":
            case "bottom":
                return from + size;
            default:
                return from + SvgValues.length(text, size, 16.0, 0.0);
        }
    }

    /** Ausschnitt, Maske, Filter und Deckkraft; dann der Inhalt. */
    private void layered(Layer to, Element e, String name, SvgCss.Style style, View outside) {
        View view = outside;
        Element clip = reference(style.get("clip-path"), "clipPath");
        if (clip != null && !to.measure) {
            view = view.clipped(clip(clip, e, name, style, view, 0));
            if (view.clip.isEmpty()) {
                return;
            }
        }
        double opacity = style.opacity("opacity");
        if (opacity <= 0.0 && !to.measure) {
            return;
        }
        Element mask = reference(style.get("mask"), "mask");
        Element filter = reference(style.get("filter"), "filter");
        String blend = style.get("mix-blend-mode", "normal").toLowerCase(Locale.ROOT);
        blend = SvgFilter.MODES.contains(blend) ? blend : "normal";
        if (to.measure || mask == null && filter == null && "normal".equals(blend)
                && (opacity >= 1.0 || SHAPES.contains(name) && simple(style))) {
            content(to, e, name, style, view, to.measure ? 1.0 : opacity);
        } else if (to.vector()) {
            vectorLayer(to, e, name, style, view, opacity, mask, filter, blend);
        } else {
            pixelLayer(to, e, name, style, view, opacity, mask, filter, blend);
        }
    }

    /** Nur Fuellung oder nur Strich: Dann ist die Deckkraft des Elements die seiner Farbe. */
    private static boolean simple(SvgCss.Style style) {
        return (style.is("fill", "none") || style.get("stroke") == null || style.is("stroke", "none"))
                && style.get("marker-start") == null && style.get("marker-mid") == null
                && style.get("marker-end") == null && style.get("marker") == null;
    }

    private void content(Layer to, Element e, String name, SvgCss.Style style, View view, double alpha) {
        switch (name) {
            case "g":
            case "a":
                group(to, e, style, view);
                break;
            case "switch":
                Element chosen = choose(e);
                if (chosen != null) {
                    draw(to, chosen, style, view);
                }
                break;
            case "svg":
                nested(to, e, style, view, e, "0", "0");
                break;
            case "use":
                use(to, e, style, view);
                break;
            case "image":
                image(to, e, style, view);
                break;
            case "text":
                for (SvgText.Run run : new SvgText(this, view).layout(e, style)) {
                    paint(to, run.outline, null, run.style, view, 1.0, run.box);
                }
                break;
            default:
                SvgPath path = path(e, name, style, view, false);
                if (path != null) {
                    paint(to, path.shape, path, style, view, alpha, null);
                }
                break;
        }
    }

    private void group(Layer to, Element e, SvgCss.Style style, View view) {
        children(to, e, style, view);
    }

    /** switch: das erste Kind, das wir zeichnen koennen, in der Sprache des Spiels. */
    private static Element choose(Element e) {
        String language = language();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element) || !DRAWN.contains(SvgCss.name((Element) n)) || !isSvg((Element) n)
                    || !((Element) n).getAttribute("requiredExtensions").trim().isEmpty()) {
                continue;
            }
            Element child = (Element) n;
            if (!child.hasAttribute("systemLanguage")) {
                return child;
            }
            for (String s : child.getAttribute("systemLanguage").toLowerCase(Locale.ROOT).split("[\\s,]+")) {
                if (!s.isEmpty() && (s.equals(language) || s.startsWith(language + "-"))) {
                    return child;
                }
            }
        }
        return null;
    }

    private static String language() {
        try {
            String code = Minecraft.getMinecraft().gameSettings.language;
            return code.substring(0, 2).toLowerCase(Locale.ROOT);
        } catch (RuntimeException | LinkageError e) {
            return "de";
        }
    }

    // ------------------------------------------------------------------
    // Verweise
    // ------------------------------------------------------------------

    /** Das Element hinter url(#name), wenn es eines dieser Art ist (kind null = jede). */
    Element reference(String value, String kind) {
        if (value == null || !value.regionMatches(true, 0, "url(", 0, 4)) {
            return null;
        }
        int end = value.indexOf(')');
        if (end < 0) {
            return null;
        }
        String id = value.substring(4, end).trim();
        if (id.length() > 1 && (id.charAt(0) == '"' || id.charAt(0) == '\'')) {
            id = id.substring(1, id.length() - 1).trim();
        }
        Element e = id.startsWith("#") ? ids.get(id.substring(1)) : null;
        return e != null && (kind == null || kind.equals(SvgCss.name(e))) ? e : null;
    }

    static String href(Element e) {
        String s = e.getAttribute("href");
        return (s.isEmpty() ? e.getAttributeNS(XLINK, "href") : s).trim();
    }

    /** Das Element, auf das href zeigt; null, wenn es das nicht gibt oder woanders liegt. */
    Element target(Element e) {
        String s = href(e);
        return s.startsWith("#") ? ids.get(s.substring(1)) : null;
    }

    private void use(Layer to, Element e, SvgCss.Style style, View view) {
        Element target = target(e);
        if (target == null || active.contains(target)) {
            return;
        }
        double x = SvgValues.length(e.getAttribute("x"), view.width, style.fontSize(), 0.0);
        double y = SvgValues.length(e.getAttribute("y"), view.height, style.fontSize(), 0.0);
        View there = x == 0.0 && y == 0.0 ? view : view.moved(AffineTransform.getTranslateInstance(x, y));
        String name = SvgCss.name(target);
        if (!"symbol".equals(name) && !"svg".equals(name)) {
            draw(to, target, style, there);
            return;
        }
        active.add(target);
        try {
            nested(to, target, css.style(target, style), there, e, target.getAttribute("x"), target.getAttribute("y"));
        } finally {
            active.remove(target);
        }
    }

    /** svg in svg oder ein symbol: eigener Ausschnitt mit eigener viewBox. size sagt, wie gross (use oder es selbst). */
    private void nested(Layer to, Element e, SvgCss.Style style, View view, Element size, String left, String top) {
        double font = style.fontSize();
        String wide = size.getAttribute("width").isEmpty() ? e.getAttribute("width") : size.getAttribute("width");
        String high = size.getAttribute("height").isEmpty() ? e.getAttribute("height") : size.getAttribute("height");
        double x = SvgValues.length(size == e ? e.getAttribute("x") : left, view.width, font, 0.0);
        double y = SvgValues.length(size == e ? e.getAttribute("y") : top, view.height, font, 0.0);
        double w = SvgValues.length(wide, view.width, font, view.width);
        double h = SvgValues.length(high, view.height, font, view.height);
        if (!(w > 0.0) || !(h > 0.0)) {
            return;
        }
        View inner = view.moved(AffineTransform.getTranslateInstance(x, y));
        if (!style.is("overflow", "visible") && !style.is("overflow", "auto") && !to.measure) {
            inner = inner.clipped(new Area(inner.at.createTransformedShape(new Rectangle2D.Double(0, 0, w, h))));
        }
        double[] box = box(e.getAttribute("viewBox"));
        if (box != null) {
            inner = inner.moved(fit(box, w, h, e.getAttribute("preserveAspectRatio"))).sized(box[2], box[3]);
        } else {
            inner = inner.sized(w, h);
        }
        children(to, e, style, inner);
    }

    /** viewBox als x, y, Breite, Hoehe; null, wenn sie fehlt oder keine Flaeche hat. */
    static double[] box(String text) {
        double[] box = SvgValues.numbers(text);
        return box.length == 4 && box[2] > 0.0 && box[3] > 0.0 ? box : null;
    }

    /** Von der viewBox in ein Feld w x h, nach preserveAspectRatio (ohne Angabe: ganz und mittig). */
    static AffineTransform fit(double[] box, double w, double h, String aspect) {
        String how = aspect == null ? "" : aspect;
        double sx = w / box[2];
        double sy = h / box[3];
        AffineTransform t = new AffineTransform();
        if (!how.contains("none")) {
            sx = sy = how.contains("slice") ? Math.max(sx, sy) : Math.min(sx, sy);
            t.translate((w - box[2] * sx) * (how.contains("xMin") ? 0.0 : how.contains("xMax") ? 1.0 : 0.5),
                    (h - box[3] * sy) * (how.contains("YMin") ? 0.0 : how.contains("YMax") ? 1.0 : 0.5));
        }
        t.scale(sx, sy);
        t.translate(-box[0], -box[1]);
        return t;
    }

    // ------------------------------------------------------------------
    // Formen
    // ------------------------------------------------------------------

    private static double measure(Element e, SvgCss.Style style, String name, double whole, double otherwise) {
        String value = e.getAttribute(name);
        if (value.isEmpty() || style.own(name) != null) {
            value = style.own(name) != null ? style.own(name) : value;
        }
        return SvgValues.length(value, whole, style.fontSize(), otherwise);
    }

    /** Der Umriss einer Grundform oder eines Pfads; null, wenn nichts zu zeichnen ist. */
    private static SvgPath path(Element e, String name, SvgCss.Style style, View view, boolean clip) {
        int rule = style.is(clip ? "clip-rule" : "fill-rule", "evenodd") ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO;
        double w = view.width;
        double h = view.height;
        SvgPath path = new SvgPath(rule);
        switch (name) {
            case "path":
                path = SvgPath.parse(e.getAttribute("d"), rule);
                break;
            case "rect":
                double width = measure(e, style, "width", w, 0.0);
                double height = measure(e, style, "height", h, 0.0);
                if (!(width > 0.0) || !(height > 0.0)) {
                    return null;
                }
                double rx = measure(e, style, "rx", w, Double.NaN);
                double ry = measure(e, style, "ry", h, Double.NaN);
                rx = rx >= 0.0 ? rx : Double.NaN;
                ry = ry >= 0.0 ? ry : Double.NaN;
                double across = Double.isNaN(rx) ? Double.isNaN(ry) ? 0.0 : ry : rx;
                double down = Double.isNaN(ry) ? across : ry;
                double left = measure(e, style, "x", w, 0.0);
                double top = measure(e, style, "y", h, 0.0);
                across = Math.min(across, width / 2.0);
                down = Math.min(down, height / 2.0);
                path.shape.append(across > 0.0 && down > 0.0 ? new RoundRectangle2D.Double(left, top, width, height,
                        2.0 * across, 2.0 * down) : new Rectangle2D.Double(left, top, width, height), false);
                return path;
            case "circle":
            case "ellipse":
                boolean circle = "circle".equals(name);
                double a = measure(e, style, circle ? "r" : "rx", circle ? view.diagonal() : w, Double.NaN);
                double b = circle ? a : measure(e, style, "ry", h, Double.NaN);
                a = Double.isNaN(a) ? b : a;
                b = Double.isNaN(b) ? a : b;
                if (!(a > 0.0) || !(b > 0.0)) {
                    return null;
                }
                path.shape.append(new Ellipse2D.Double(measure(e, style, "cx", w, 0.0) - a,
                        measure(e, style, "cy", h, 0.0) - b, 2.0 * a, 2.0 * b), false);
                return path;
            case "line":
                path.move(measure(e, style, "x1", w, 0.0), measure(e, style, "y1", h, 0.0));
                path.line(measure(e, style, "x2", w, 0.0), measure(e, style, "y2", h, 0.0));
                break;
            default:
                double[] points = SvgValues.numbers(e.getAttribute("points"));
                for (int i = 0; i + 1 < points.length; i += 2) {
                    if (i == 0) {
                        path.move(points[0], points[1]);
                    } else {
                        path.line(points[i], points[i + 1]);
                    }
                }
                if ("polygon".equals(name) && points.length >= 2) {
                    path.close();
                }
                break;
        }
        return path.corners.isEmpty() ? null : path;
    }

    /** Fuellung, Strich und Marker. box: Umfang fuer Verlaeufe, wenn er nicht der der Form ist (Text). */
    private void paint(Layer to, Shape shape, SvgPath path, SvgCss.Style style, View view, double alpha,
            Rectangle2D box) {
        Rectangle2D bounds = box != null ? box : shape.getBounds2D();
        String visibility = style.get("visibility", "visible");
        boolean visible = !"hidden".equals(visibility) && !"collapse".equals(visibility);
        Shape stroke = style.get("stroke") == null || style.is("stroke", "none") ? null : stroke(shape, style, view);
        if (to.measure) {
            to.geometry = join(to.geometry, view.at.createTransformedShape(bounds).getBounds2D());
            to.painted = join(to.painted, to.geometry);
            if (stroke != null) {
                to.painted = join(to.painted, view.at.createTransformedShape(stroke.getBounds2D()).getBounds2D());
            }
        } else if (visible) {
            boolean strokeFirst = style.get("paint-order", "normal").trim().startsWith("stroke");
            if (strokeFirst && stroke != null) {
                paint(to, stroke, bounds, style, "stroke", alpha, view);
            }
            paint(to, shape, bounds, style, "fill", alpha, view);
            if (!strokeFirst && stroke != null) {
                paint(to, stroke, bounds, style, "stroke", alpha, view);
            }
        }
        if (path != null && !path.corners.isEmpty() && (visible || to.measure)) {
            markers(to, path, style, view);
        }
    }

    static Rectangle2D join(Rectangle2D a, Rectangle2D b) {
        return a == null ? b : b == null ? a : a.createUnion(b);
    }

    private Shape stroke(Shape shape, SvgCss.Style style, View view) {
        double width = style.length("stroke-width", view.diagonal(), 1.0);
        double size = Math.sqrt(Math.abs(view.at.getDeterminant()));
        if (!(width * size > THINNEST)) {
            return null;
        }
        String cap = style.get("stroke-linecap", "butt");
        String join = style.get("stroke-linejoin", "miter");
        float[] dashes = dashes(style, view);
        float offset = 0.0F;
        if (dashes != null) {
            double total = 0.0;
            for (float d : dashes) {
                total += d;
            }
            offset = (float) (((style.length("stroke-dashoffset", view.diagonal(), 0.0) % total) + total) % total);
            Rectangle2D b = shape.getBounds2D();
            if ((b.getWidth() + b.getHeight()) * 4.0 / total * dashes.length > MAX_DASHES
                    || total * size < MIN_DASH) {
                dashes = null;
            }
        }
        boolean fixed = style.is("vector-effect", "non-scaling-stroke");
        Shape s = shape;
        if (fixed) {
            // so breit, wie es in der eigenen Groesse der SVG waere
            width *= pixels;
            offset *= pixels;
            s = view.at.createTransformedShape(shape);
            for (int i = 0; dashes != null && i < dashes.length; i++) {
                dashes[i] *= pixels;
            }
        }
        // Java rechnet Striche mit float: sehr kleine oder grosse Zeichnungen vorher auf handliche Zahlen bringen
        double handy = fixed ? 1.0 : handy(s);
        if (handy != 1.0) {
            s = AffineTransform.getScaleInstance(handy, handy).createTransformedShape(s);
            for (int i = 0; dashes != null && i < dashes.length; i++) {
                dashes[i] *= handy;
            }
        }
        BasicStroke stroke = new BasicStroke((float) (width * handy), "round".equals(cap) ? BasicStroke.CAP_ROUND
                : "square".equals(cap) ? BasicStroke.CAP_SQUARE : BasicStroke.CAP_BUTT, "round".equals(join)
                ? BasicStroke.JOIN_ROUND : "bevel".equals(join) ? BasicStroke.JOIN_BEVEL : BasicStroke.JOIN_MITER,
                (float) Math.max(1.0, style.number("stroke-miterlimit", 4.0)), dashes, (float) (offset * handy));
        Shape out = stroke.createStrokedShape(s);
        try {
            if (fixed) {
                return view.at.createInverse().createTransformedShape(out);
            }
            return handy == 1.0 ? out : AffineTransform.getScaleInstance(1.0 / handy, 1.0 / handy)
                    .createTransformedShape(out);
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    private static double handy(Shape s) {
        Rectangle2D b = s.getBounds2D();
        double size = Math.max(b.getWidth(), b.getHeight());
        return size > 0.0 && (size < 50.0 || size > 5000.0) ? 1000.0 / size : 1.0;
    }

    private static float[] dashes(SvgCss.Style style, View view) {
        String text = style.get("stroke-dasharray");
        if (text == null || "none".equals(text)) {
            return null;
        }
        String[] parts = text.trim().split("[\\s,]+");
        float[] out = new float[parts.length % 2 == 0 ? parts.length : parts.length * 2];
        double total = 0.0;
        for (int i = 0; i < out.length; i++) {
            double d = SvgValues.length(parts[i % parts.length], view.diagonal(), style.fontSize(), -1.0);
            if (!(d >= 0.0)) {
                return null;
            }
            out[i] = (float) d;
            total += d;
        }
        return total > 0.0 ? out : null;
    }

    // ------------------------------------------------------------------
    // Farbe
    // ------------------------------------------------------------------

    /** Fuellt die Flaeche mit dem, was in fill oder stroke steht. */
    private void paint(Layer to, Shape area, Rectangle2D box, SvgCss.Style style, String property, double alpha,
            View view) {
        double all = alpha * style.opacity(property + "-opacity");
        String value = style.get(property, "fill".equals(property) ? "black" : "none");
        if (all <= 0.0 || "none".equalsIgnoreCase(value)) {
            return;
        }
        Integer color;
        if (value.regionMatches(true, 0, "url(", 0, 4)) {
            Element e = reference(value, null);
            String name = e == null ? "" : SvgCss.name(e);
            if ("linearGradient".equals(name) || "radialGradient".equals(name)) {
                Paint gradient = SvgPaints.gradient(this, e, box, view, style);
                if (gradient != null) {
                    if (gradient instanceof Color) {
                        all *= ((Color) gradient).getAlpha() / 255.0;
                        gradient = new Color(((Color) gradient).getRGB() | 0xFF000000);
                    }
                    fill(to, area, gradient, all, view);
                }
                return;
            }
            if ("pattern".equals(name)) {
                pattern(to, area, box, e, all, view, style);
                return;
            }
            String rest = value.substring(value.indexOf(')') + 1).trim();
            color = rest.isEmpty() || "none".equals(rest) ? null : "currentcolor".equalsIgnoreCase(rest)
                    ? style.currentColor() : SvgValues.color(rest);
        } else {
            color = value.startsWith("context-") ? Integer.valueOf(0xFF000000) : style.color(property);
            if (color == null && style.get(property) == null) {
                color = Integer.valueOf(0xFF000000);
            }
        }
        if (color != null) {
            fill(to, area, new Color(color.intValue() | 0xFF000000), all * (color.intValue() >>> 24) / 255.0, view);
        }
    }

    private static void fill(Layer to, Shape shape, Paint paint, double alpha, View view) {
        if (alpha <= 0.0) {
            return;
        }
        Shape s = shape;
        if (view.clip != null) {
            s = clipped(shape, view);
            if (s == null) {
                return;
            }
        }
        s = near(to, s, view);
        if (s == null) {
            return;
        }
        to.g.setTransform(onto(to, view.at));
        to.g.setPaint(paint);
        to.g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1.0, alpha)));
        to.g.fill(s);
    }

    /** Java braucht ewig fuer Formen, die riesig weit aus dem Bild fuehren: von solchen nur, was darin liegt. */
    private static Shape near(Layer to, Shape shape, View view) {
        Rectangle2D box = view.at.createTransformedShape(shape.getBounds2D()).getBounds2D();
        if (to.vector() || box.getMinX() > -FAR && box.getMinY() > -FAR && box.getMaxX() < FAR && box.getMaxY() < FAR) {
            return shape;
        }
        return clipped(shape, new View(view.at, new Area(new Rectangle(to.x - 1, to.y - 1, to.image.getWidth() + 2,
                to.image.getHeight() + 2)), 0.0, 0.0));
    }

    /** Was von der Form sichtbar ist, in ihren eigenen Koordinaten; null = nichts. */
    private static Shape clipped(Shape shape, View view) {
        Shape page = view.at.createTransformedShape(shape);
        Rectangle2D box = page.getBounds2D();
        if (!view.clip.intersects(box.getX(), box.getY(), Math.max(box.getWidth(), 1.0E-9),
                Math.max(box.getHeight(), 1.0E-9))) {
            return null;
        }
        if (view.clip.contains(box)) {
            return shape;
        }
        Area area = new Area(page);
        area.intersect(view.clip);
        if (area.isEmpty()) {
            return null;
        }
        try {
            return area.createTransformedArea(view.at.createInverse());
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    private static AffineTransform onto(Layer to, AffineTransform at) {
        AffineTransform t = AffineTransform.getTranslateInstance(-to.x, -to.y);
        t.concatenate(at);
        return t;
    }

    // ------------------------------------------------------------------
    // Muster und Marker
    // ------------------------------------------------------------------

    /** Kacheln, jede ausgeschnitten mit der Form - so bleibt ein Muster auch als Vektoren scharf. */
    private void pattern(Layer to, Shape area, Rectangle2D box, Element first, double alpha, View view,
            SvgCss.Style user) {
        List<Element> chain = chain(first);
        Element holder = null;
        for (Element e : chain) {
            if (holder == null && hasElements(e)) {
                holder = e;
            }
        }
        boolean units = !"userSpaceOnUse".equals(inherited(chain, "patternUnits"));
        boolean content = "objectBoundingBox".equals(inherited(chain, "patternContentUnits"));
        double w = units ? 1.0 : view.width;
        double h = units ? 1.0 : view.height;
        double font = user.fontSize();
        double x = SvgValues.length(inherited(chain, "x"), w, font, 0.0);
        double y = SvgValues.length(inherited(chain, "y"), h, font, 0.0);
        double width = SvgValues.length(inherited(chain, "width"), w, font, 0.0);
        double height = SvgValues.length(inherited(chain, "height"), h, font, 0.0);
        if (units) {
            x = box.getX() + x * box.getWidth();
            y = box.getY() + y * box.getHeight();
            width *= box.getWidth();
            height *= box.getHeight();
        }
        if (holder == null || !(width > 0.0) || !(height > 0.0)) {
            return;
        }
        AffineTransform turn = SvgValues.transform(inherited(chain, "patternTransform"));
        View base = view.moved(turn);
        Shape seen = view.clip == null ? area : clipped(area, view);
        seen = seen == null ? null : near(to, seen, view);
        double size = Math.abs(base.at.getDeterminant());
        if (seen == null || !(width * height * size > 1.0E-6) || size > MAX_SCALE) {
            return;
        }
        Area page = new Area(view.at.createTransformedShape(seen));
        Rectangle2D reach;
        try {
            reach = base.at.createInverse().createTransformedShape(page.getBounds2D()).getBounds2D();
        } catch (NoninvertibleTransformException e) {
            return;
        }
        // als double: Bei winzigen Kacheln waeren es mehr, als long zaehlen kann
        double count = (reach.getWidth() / width + 2.0) * (reach.getHeight() / height + 2.0);
        long x0 = (long) Math.floor((reach.getMinX() - x) / width);
        long x1 = (long) Math.ceil((reach.getMaxX() - x) / width);
        long y0 = (long) Math.floor((reach.getMinY() - y) / height);
        long y1 = (long) Math.ceil((reach.getMaxY() - y) / height);
        double[] viewBox = box(inherited(chain, "viewBox"));
        boolean cut = !"visible".equals(css.style(holder, null).get("overflow"));
        if (!active.add(holder)) {
            return;
        }
        try {
            Layer layer = alpha >= 1.0 ? to : to.vector() ? new Layer(new SvgRecorder(), null, 0, 0)
                    : between(to, page.getBounds2D());
            if (layer == null) {
                return;
            }
            // eine Kachel, wie sie bei 0, 0 auf der Seite laege
            View tile = base.moved(AffineTransform.getTranslateInstance(x, y));
            Area field = cut ? new Area(tile.at.createTransformedShape(new Rectangle2D.Double(0, 0, width, height)))
                    : null;
            View inner = new View(tile.at, field, view.width, view.height);
            if (viewBox != null) {
                inner = inner.moved(fit(viewBox, width, height, inherited(chain, "preserveAspectRatio")));
            } else if (content) {
                inner = inner.moved(AffineTransform.getScaleInstance(box.getWidth(), box.getHeight()));
            }
            SvgCss.Style own = css.style(holder, parents(holder));
            if (count > MAX_TILES || !tiles(layer, holder, own, inner, page, base.at, width, height,
                    new long[] {x0, y0, x1, y1})) {
                texture(layer, holder, own, inner, page, tile, width, height);
            }
            if (layer != to) {
                merge(to, layer, alpha, "normal");
            }
        } finally {
            active.remove(holder);
        }
    }

    /**
     * Das Muster aus Formen: jede Form der Kachel ueber alle Kacheln hinweg auf einmal gefuellt, sonst blieben zwischen
     * ihnen haarfeine Naehte. false = es ist etwas darin, das keine Form ist.
     */
    private boolean tiles(Layer to, Element holder, SvgCss.Style style, View inner, Area page, AffineTransform at,
            double width, double height, long[] range) {
        SvgRecorder tile = new SvgRecorder();
        try {
            children(new Layer(tile, null, 0, 0), holder, style, inner);
        } catch (UnsupportedOperationException e) {
            if (to.vector()) {
                throw e;
            }
            return false;
        }
        for (SvgRecorder.Fill f : tile.fills) {
            Path2D.Double all = new Path2D.Double(Path2D.WIND_NON_ZERO);
            for (long j = range[1]; j < range[3]; j++) {
                for (long i = range[0]; i < range[2]; i++) {
                    tick();
                    double[] way = {i * width, j * height};
                    at.deltaTransform(way, 0, way, 0, 1);
                    AffineTransform there = AffineTransform.getTranslateInstance(way[0], way[1]);
                    if (f.paint instanceof Color) {
                        all.append(f.shape.getPathIterator(there), false);
                    } else {
                        Area one = new Area(f.shape);
                        one.transform(there);
                        one.intersect(page);
                        there.concatenate(f.transform);
                        page(to, one, f.paint, f.alpha, there);
                    }
                }
            }
            if (f.paint instanceof Color) {
                Area area = new Area(all);
                area.intersect(page);
                page(to, area, f.paint, f.alpha, new AffineTransform());
            }
        }
        return true;
    }

    /** Fuellt eine Flaeche der Seite mit einer Farbe, deren Koordinaten erst mit at dorthin kommen. */
    private static void page(Layer to, Area area, Paint paint, double alpha, AffineTransform at) {
        try {
            if (!area.isEmpty()) {
                fill(to, area.createTransformedArea(at.createInverse()), paint, alpha, new View(at, null, 0.0, 0.0));
            }
        } catch (NoninvertibleTransformException e) {
            // ohne Flaeche: nichts zu sehen
        }
    }

    /** Das Muster aus einem Bild der Kachel. */
    private void texture(Layer to, Element holder, SvgCss.Style style, View inner, Area page, View tile, double width,
            double height) {
        if (to.vector()) {
            throw new UnsupportedOperationException("ein Muster aus sehr vielen Kacheln");
        }
        double wide = width * Math.hypot(tile.at.getScaleX(), tile.at.getShearY());
        double high = height * Math.hypot(tile.at.getScaleY(), tile.at.getShearX());
        int w = (int) Math.max(1.0, Math.min(2048.0, Math.ceil(wide)));
        int h = (int) Math.max(1.0, Math.min(2048.0, Math.ceil(high)));
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        hints(g);
        try {
            AffineTransform t = AffineTransform.getScaleInstance(w / width, h / height);
            t.concatenate(tile.at.createInverse());
            t.concatenate(inner.at);
            children(new Layer(g, image, 0, 0), holder, style, new View(t, null, inner.width, inner.height));
            to.g.setTransform(onto(to, tile.at));
            to.g.setPaint(new TexturePaint(image, new Rectangle2D.Double(0, 0, width, height)));
            to.g.setComposite(AlphaComposite.SrcOver);
            to.g.fill(page.createTransformedArea(tile.at.createInverse()));
        } catch (NoninvertibleTransformException e) {
            // ohne Flaeche: nichts zu sehen
        } finally {
            g.dispose();
        }
    }

    static boolean hasElements(Element e) {
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element) {
                return true;
            }
        }
        return false;
    }

    /** Das Element und alle, von denen es ueber href etwas uebernimmt. */
    List<Element> chain(Element e) {
        List<Element> chain = new ArrayList<Element>();
        for (Element next = e; next != null && !chain.contains(next); next = target(next)) {
            chain.add(next);
        }
        return chain;
    }

    static String inherited(List<Element> chain, String name) {
        for (Element e : chain) {
            if (e.hasAttribute(name)) {
                return e.getAttribute(name);
            }
        }
        return "";
    }

    private void markers(Layer to, SvgPath path, SvgCss.Style style, View view) {
        String all = style.get("marker");
        Element start = reference(style.get("marker-start", all), "marker");
        Element mid = reference(style.get("marker-mid", all), "marker");
        Element end = reference(style.get("marker-end", all), "marker");
        if (start == null && mid == null && end == null) {
            return;
        }
        int last = path.corners.size() - 1;
        for (int i = 0; i <= last; i++) {
            double[] c = path.corners.get(i);
            double way = Double.isNaN(c[2]) ? Double.isNaN(c[3]) ? 0.0 : c[3] : Double.isNaN(c[3]) ? c[2]
                    : Math.atan2(Math.sin(c[2]) + Math.sin(c[3]), Math.cos(c[2]) + Math.cos(c[3]));
            if (i == 0 && start != null) {
                marker(to, start, c, way, true, style, view);
            }
            if (i > 0 && i < last && mid != null) {
                marker(to, mid, c, way, false, style, view);
            }
            if (i == last && end != null) {
                marker(to, end, c, way, false, style, view);
            }
        }
    }

    private void marker(Layer to, Element marker, double[] corner, double way, boolean start, SvgCss.Style style,
            View view) {
        tick();
        // ein Marker erbt von dort, wo er steht, nicht von der Linie
        SvgCss.Style own = css.style(marker, parents(marker));
        double font = own.fontSize();
        double w = SvgValues.length(marker.getAttribute("markerWidth"), view.width, font, 3.0);
        double h = SvgValues.length(marker.getAttribute("markerHeight"), view.height, font, 3.0);
        String orient = marker.getAttribute("orient").trim();
        double turn = orient.startsWith("auto") ? way + (start && orient.contains("reverse") ? Math.PI : 0.0)
                : Math.toRadians(SvgValues.ratio(orient.replace("deg", ""), 0.0));
        double size = "userSpaceOnUse".equals(marker.getAttribute("markerUnits")) ? 1.0
                : style.length("stroke-width", view.diagonal(), 1.0);
        double[] box = box(marker.getAttribute("viewBox"));
        if (!(w > 0.0) || !(h > 0.0) || !(size > 0.0) || !active.add(marker)) {
            return;
        }
        try {
            AffineTransform t = AffineTransform.getTranslateInstance(corner[0], corner[1]);
            t.rotate(turn);
            t.scale(size, size);
            AffineTransform inside = box == null ? new AffineTransform() : fit(box, w, h,
                    marker.getAttribute("preserveAspectRatio"));
            double[] reference = {point(marker.getAttribute("refX"), box, 0, w), point(marker.getAttribute("refY"), box, 1,
                    h)};
            inside.transform(reference, 0, reference, 0, 1);
            t.translate(-reference[0], -reference[1]);
            View there = view.moved(t);
            if (!own.is("overflow", "visible") && !own.is("overflow", "auto") && !to.measure) {
                there = there.clipped(new Area(there.at.createTransformedShape(new Rectangle2D.Double(0, 0, w, h))));
            }
            children(to, marker, own, there.moved(inside).sized(box == null ? w : box[2], box == null ? h : box[3]));
        } finally {
            active.remove(marker);
        }
    }

    private static double point(String text, double[] box, int axis, double size) {
        String s = text.trim();
        boolean word = !s.isEmpty() && Character.isLetter(s.charAt(0));
        return box == null ? origin(s, 0.0, size) : word ? origin(s, box[axis], box[2 + axis])
                : SvgValues.length(s, box[2 + axis], 16.0, 0.0);
    }

    /** Was ein Element in defs von den Elementen darueber erbt. */
    SvgCss.Style parents(Element e) {
        Node parent = e.getParentNode();
        return parent instanceof Element ? css.style((Element) parent, parents((Element) parent)) : null;
    }

    // ------------------------------------------------------------------
    // Ausschnitt (clipPath)
    // ------------------------------------------------------------------

    /** Der Umfang eines Elements ohne Striche, in seinen eigenen Koordinaten; null, wenn es leer ist. */
    private Rectangle2D bounds(Element e, String name, SvgCss.Style style, View view, boolean strokes) {
        Layer ruler = new Layer(null, null, 0, 0);
        content(ruler, e, name, style, new View(new AffineTransform(), null, view.width, view.height), 1.0);
        return strokes ? ruler.painted : ruler.geometry;
    }

    /** Die Flaeche des Ausschnitts auf der Seite. */
    private Area clip(Element clip, Element e, String name, SvgCss.Style style, View view, int nested) {
        View inner = view.moved(SvgValues.transform(css.style(clip, null).get("transform")));
        if ("objectBoundingBox".equals(clip.getAttribute("clipPathUnits"))) {
            Rectangle2D box = bounds(e, name, style, view, false);
            if (box == null) {
                return new Area();
            }
            inner = inner.moved(new AffineTransform(box.getWidth(), 0, 0, box.getHeight(), box.getX(), box.getY()));
        }
        SvgCss.Style own = css.style(clip, parents(clip));
        Area area = new Area();
        for (Node n = clip.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && isSvg((Element) n)) {
                clipChild(area, (Element) n, own, inner, nested);
            }
        }
        Element further = nested > 8 ? null : reference(own.get("clip-path"), "clipPath");
        if (further != null && further != clip) {
            area.intersect(clip(further, e, name, style, view, nested + 1));
        }
        return area;
    }

    private void clipChild(Area area, Element e, SvgCss.Style parent, View outside, int nested) {
        tick();
        String name = SvgCss.name(e);
        SvgCss.Style style = css.style(e, parent);
        if (style.is("display", "none") || style.is("visibility", "hidden")) {
            return;
        }
        View view = outside.moved(transform(e, name, style, outside));
        Area own = new Area();
        if (SHAPES.contains(name)) {
            SvgPath path = path(e, name, style, view, true);
            if (path != null) {
                own.add(new Area(view.at.createTransformedShape(path.shape)));
            }
        } else if ("text".equals(name)) {
            for (SvgText.Run run : new SvgText(this, view).layout(e, style)) {
                own.add(new Area(view.at.createTransformedShape(run.outline)));
            }
        } else if ("use".equals(name) && target(e) != null && nested < 8) {
            double x = SvgValues.length(e.getAttribute("x"), view.width, style.fontSize(), 0.0);
            double y = SvgValues.length(e.getAttribute("y"), view.height, style.fontSize(), 0.0);
            clipChild(own, target(e), style, view.moved(AffineTransform.getTranslateInstance(x, y)), nested + 8);
        }
        Element further = nested > 8 ? null : reference(style.get("clip-path"), "clipPath");
        if (further != null) {
            own.intersect(clip(further, e, name, style, view, nested + 1));
        }
        area.add(own);
    }

    // ------------------------------------------------------------------
    // Ebenen: Deckkraft von Gruppen, Masken, Filter, Mischen
    // ------------------------------------------------------------------

    static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
    }

    /** Ein leeres Zwischenbild fuer diesen Teil der Seite; null, wenn davon nichts im Bild liegt. */
    private static Layer between(Layer to, Rectangle2D page) {
        Rectangle r = new Rectangle((int) Math.floor(page.getX()) - 1, (int) Math.floor(page.getY()) - 1,
                (int) Math.min(1.0E6, Math.ceil(page.getWidth())) + 3, (int) Math.min(1.0E6, Math.ceil(page.getHeight()))
                + 3).intersection(new Rectangle(to.x, to.y, to.image.getWidth(), to.image.getHeight()));
        if (r.isEmpty()) {
            return null;
        }
        BufferedImage image = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        hints(g);
        return new Layer(g, image, r.x, r.y);
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private void pixelLayer(Layer to, Element e, String name, SvgCss.Style style, View view, double opacity,
            Element mask, Element filter, String blend) {
        Rectangle2D box = bounds(e, name, style, view, false);
        Rectangle2D reach = bounds(e, name, style, view, true);
        if (reach == null) {
            return;
        }
        if (filter != null) {
            reach = SvgFilter.region(filter, box, view, style);
        }
        Rectangle2D page = view.at.createTransformedShape(reach).getBounds2D();
        if (view.clip != null && filter == null) {
            page = page.createIntersection(view.clip.getBounds2D());
        }
        Layer layer = page.isEmpty() ? null : between(to, page);
        if (layer == null) {
            return;
        }
        // Ein Filter braucht auch, was der Ausschnitt spaeter abschneidet
        content(layer, e, name, style, filter == null ? view : new View(view.at, null, view.width, view.height), 1.0);
        layer.g.dispose();
        int[] own = pixels(layer.image);
        if (filter != null) {
            new SvgFilter(this, filter, box, view, style).apply(own, layer.image.getWidth(), layer.image.getHeight());
            if (view.clip != null) {
                cut(layer, view.clip);
            }
        }
        if (mask != null) {
            Layer cover = between(to, new Rectangle2D.Double(layer.x + 1, layer.y + 1, layer.image.getWidth() - 3,
                    layer.image.getHeight() - 3));
            if (cover == null || cover.image.getWidth() != layer.image.getWidth()
                    || cover.image.getHeight() != layer.image.getHeight()) {
                return;
            }
            mask(cover, mask, box, view, style);
            cover.g.dispose();
            boolean alphaOnly = css.style(mask, null).is("mask-type", "alpha");
            int[] by = pixels(cover.image);
            for (int i = 0; i < own.length; i++) {
                int m = by[i];
                // die Farben sind schon mit ihrer Deckkraft malgenommen
                int v = alphaOnly ? m >>> 24 : (54 * (m >> 16 & 255) + 183 * (m >> 8 & 255) + 19 * (m & 255) + 128) >> 8;
                own[i] = scale(own[i], v);
            }
        }
        merge(to, layer, opacity, blend);
    }

    private static int scale(int c, int by) {
        if (by >= 255) {
            return c;
        }
        int a = ((c >>> 24) * by + 127) / 255;
        int r = ((c >> 16 & 255) * by + 127) / 255;
        int g = ((c >> 8 & 255) * by + 127) / 255;
        int b = ((c & 255) * by + 127) / 255;
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Zeichnet den Inhalt der Maske, wie ihn element sieht. */
    private void mask(Layer cover, Element mask, Rectangle2D box, View view, SvgCss.Style style) {
        boolean units = !"userSpaceOnUse".equals(mask.getAttribute("maskUnits"));
        Rectangle2D region = region(mask, units, box, view, style);
        if (region == null) {
            return;
        }
        SvgCss.Style own = css.style(mask, parents(mask));
        View inner = new View(view.at, null, view.width, view.height);
        inner = inner.clipped(new Area(view.at.createTransformedShape(region)));
        if ("objectBoundingBox".equals(mask.getAttribute("maskContentUnits"))) {
            if (box == null) {
                return;
            }
            inner = inner.moved(new AffineTransform(box.getWidth(), 0, 0, box.getHeight(), box.getX(), box.getY()));
        }
        if (active.add(mask)) {
            try {
                children(cover, mask, own, inner);
            } finally {
                active.remove(mask);
            }
        }
    }

    /** x, y, width und height von mask und filter: ohne Angabe 10 Prozent mehr als das Element. */
    static Rectangle2D region(Element e, boolean units, Rectangle2D box, View view, SvgCss.Style style) {
        if (units && box == null) {
            return null;
        }
        double w = units ? 1.0 : view.width;
        double h = units ? 1.0 : view.height;
        double font = style.fontSize();
        double x = SvgValues.length(e.getAttribute("x"), w, font, -0.1 * w);
        double y = SvgValues.length(e.getAttribute("y"), h, font, -0.1 * h);
        double width = SvgValues.length(e.getAttribute("width"), w, font, 1.2 * w);
        double height = SvgValues.length(e.getAttribute("height"), h, font, 1.2 * h);
        return units ? new Rectangle2D.Double(box.getX() + x * box.getWidth(), box.getY() + y * box.getHeight(),
                width * box.getWidth(), height * box.getHeight()) : new Rectangle2D.Double(x, y, width, height);
    }

    /** Laesst nur stehen, was im Ausschnitt liegt, mit glatten Raendern. */
    private static void cut(Layer layer, Area clip) {
        Graphics2D g = layer.image.createGraphics();
        hints(g);
        g.setTransform(AffineTransform.getTranslateInstance(-layer.x, -layer.y));
        g.setComposite(AlphaComposite.DstIn);
        BufferedImage cover = new BufferedImage(layer.image.getWidth(), layer.image.getHeight(),
                BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D c = cover.createGraphics();
        hints(c);
        Shape seen = near(layer, clip, new View(new AffineTransform(), null, 0.0, 0.0));
        if (seen != null) {
            c.setTransform(AffineTransform.getTranslateInstance(-layer.x, -layer.y));
            c.setPaint(Color.BLACK);
            c.fill(seen);
        }
        c.dispose();
        g.setTransform(new AffineTransform());
        g.drawImage(cover, 0, 0, null);
        g.dispose();
    }

    /** Setzt das Zwischenbild (oder die Formen darin) ein. */
    private static void merge(Layer to, Layer layer, double opacity, String blend) {
        if (to.vector()) {
            ((SvgRecorder) to.g).add(((SvgRecorder) layer.g).fills, (float) opacity);
            return;
        }
        if (!"normal".equals(blend)) {
            int[] over = pixels(layer.image);
            BufferedImage below = new BufferedImage(layer.image.getWidth(), layer.image.getHeight(),
                    BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = below.createGraphics();
            g.drawImage(to.image, to.x - layer.x, to.y - layer.y, null);
            g.dispose();
            SvgFilter.blend(over, pixels(below), blend);
        }
        to.g.setTransform(new AffineTransform());
        to.g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) opacity));
        to.g.drawImage(layer.image, layer.x - to.x, layer.y - to.y, null);
    }

    /** Dasselbe mit Formen statt Pixeln: geht fuer Deckkraft und fuer Masken nur aus Weiss und Schwarz. */
    private void vectorLayer(Layer to, Element e, String name, SvgCss.Style style, View view, double opacity,
            Element mask, Element filter, String blend) {
        if (filter != null) {
            throw new UnsupportedOperationException("Filter");
        }
        if (!"normal".equals(blend)) {
            throw new UnsupportedOperationException("Mischen (" + blend + ")");
        }
        View inner = view;
        if (mask != null) {
            Rectangle2D box = bounds(e, name, style, view, false);
            SvgRecorder shapes = new SvgRecorder();
            mask(new Layer(shapes, null, 0, 0), mask, box, view, style);
            Area area = new Area();
            for (SvgRecorder.Fill f : shapes.fills) {
                int rgb = f.paint instanceof Color ? ((Color) f.paint).getRGB() & 0xFFFFFF : -1;
                if (rgb == 0) {
                    if (f.alpha < 1.0F) {
                        throw new UnsupportedOperationException("Masken");
                    }
                    area.subtract(f.shape);
                } else if (rgb == 0xFFFFFF && f.alpha >= 1.0F) {
                    area.add(f.shape);
                } else {
                    throw new UnsupportedOperationException("Masken");
                }
            }
            if (area.isEmpty()) {
                return;
            }
            inner = view.clipped(area);
        }
        Layer layer = opacity >= 1.0 ? to : new Layer(new SvgRecorder(), null, 0, 0);
        content(layer, e, name, style, inner, 1.0);
        if (layer != to) {
            merge(to, layer, opacity, "normal");
        }
    }

    // ------------------------------------------------------------------
    // Bilder
    // ------------------------------------------------------------------

    private void image(Layer to, Element e, SvgCss.Style style, View view) {
        double x = measure(e, style, "x", view.width, 0.0);
        double y = measure(e, style, "y", view.height, 0.0);
        double w = measure(e, style, "width", view.width, Double.NaN);
        double h = measure(e, style, "height", view.height, Double.NaN);
        Object picture = style.is("visibility", "hidden") ? "" : picture(e);
        if (picture instanceof SvgRenderer.Drawing) {
            SvgRenderer.Drawing drawing = (SvgRenderer.Drawing) picture;
            w = Double.isNaN(w) ? Double.isNaN(h) ? drawing.width : h * drawing.width / drawing.height : w;
            h = Double.isNaN(h) ? w * drawing.height / drawing.width : h;
            if (!(w > 0.0) || !(h > 0.0) || measured(to, x, y, w, h, view)) {
                return;
            }
            View inner = view.moved(AffineTransform.getTranslateInstance(x, y));
            inner = inner.clipped(new Area(inner.at.createTransformedShape(new Rectangle2D.Double(0, 0, w, h))));
            AffineTransform fit = fit(new double[] {0, 0, drawing.width, drawing.height}, w, h,
                    e.getAttribute("preserveAspectRatio"));
            // ihr Hintergrund fuellt das ganze Feld, auch neben ihr
            double[] field = {0.0, 0.0, w, h};
            try {
                fit.inverseTransform(field, 0, field, 0, 2);
            } catch (NoninvertibleTransformException ex) {
                return;
            }
            drawing.into(to, inner.moved(fit), new Rectangle2D.Double(field[0], field[1], field[2] - field[0],
                    field[3] - field[1]), deadline);
        } else if (picture instanceof BufferedImage) {
            BufferedImage image = (BufferedImage) picture;
            w = Double.isNaN(w) ? Double.isNaN(h) ? image.getWidth() : h * image.getWidth() / image.getHeight() : w;
            h = Double.isNaN(h) ? w * image.getHeight() / image.getWidth() : h;
            if (!(w > 0.0) || !(h > 0.0) || measured(to, x, y, w, h, view)) {
                return;
            }
            if (to.vector()) {
                throw new UnsupportedOperationException("Bilder");
            }
            place(to, e, image, style, view.moved(AffineTransform.getTranslateInstance(x, y)), w, h);
        }
    }

    /** Ein Bild aus Pixeln in das Feld w x h ab 0, 0. */
    private static void place(Layer to, Element e, BufferedImage image, SvgCss.Style style, View view, double w,
            double h) {
        Area field = new Area(view.at.createTransformedShape(new Rectangle2D.Double(0, 0, w, h)));
        if (view.clip != null) {
            field.intersect(view.clip);
        }
        Layer layer = field.isEmpty() ? null : between(to, field.getBounds2D());
        if (layer == null) {
            return;
        }
        String quality = style.get("image-rendering", "auto");
        if (quality.contains("pixel") || quality.contains("crisp") || "optimizeSpeed".equals(quality)) {
            layer.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        }
        String aspect = e.getAttribute("preserveAspectRatio");
        BufferedImage small = smaller(image, view.moved(fit(new double[] {0, 0, image.getWidth(), image.getHeight()},
                w, h, aspect)).at);
        layer.g.setTransform(onto(layer, view.moved(fit(new double[] {0, 0, small.getWidth(), small.getHeight()}, w, h,
                aspect)).at));
        layer.g.drawImage(small, 0, 0, null);
        layer.g.dispose();
        cut(layer, field);
        merge(to, layer, 1.0, "normal");
    }

    /** Das eingebettete Bild, einmal gelesen; "", wenn es fehlt, woanders liegt oder unlesbar ist (wie im Browser). */
    private Object picture(Element e) {
        Object known = images.get(e);
        if (known == null) {
            known = "";
            String href = href(e);
            if (href.regionMatches(true, 0, "data:", 0, 5)) {
                try {
                    byte[] file = FrameAddress.decode(href);
                    known = SvgSource.isSvg(file) ? SvgRenderer.read(file) : decode(file);
                } catch (IOException | RuntimeException ex) {
                    known = "";
                }
            }
            images.put(e, known);
        }
        return known;
    }

    /** Ein PNG, JPEG oder GIF - aber keines, das ausgepackt den Speicher sprengt. */
    private static BufferedImage decode(byte[] file) throws IOException {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(file))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new IOException("kein Bild");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > SvgTextures.MAX_PIXELS) {
                    throw new IOException("Bild zu gross");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    /** Halbiert das Bild, solange es mehr als doppelt so gross ist, wie es erscheint - Java2D laesst sonst Pixel aus. */
    private static BufferedImage smaller(BufferedImage image, AffineTransform at) {
        double size = Math.sqrt(Math.abs(at.getDeterminant()));
        BufferedImage now = image;
        while (size < 0.5 && size > 0.0 && now.getWidth() > 1 && now.getHeight() > 1) {
            BufferedImage half = new BufferedImage(Math.max(1, now.getWidth() / 2), Math.max(1, now.getHeight() / 2),
                    BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = half.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(now, 0, 0, half.getWidth(), half.getHeight(), null);
            g.dispose();
            now = half;
            size *= 2.0;
        }
        return now;
    }

    private static boolean measured(Layer to, double x, double y, double w, double h, View view) {
        if (to.measure) {
            to.geometry = join(to.geometry, view.at.createTransformedShape(new Rectangle2D.Double(x, y, w, h))
                    .getBounds2D());
            to.painted = join(to.painted, to.geometry);
        }
        return to.measure;
    }
}
