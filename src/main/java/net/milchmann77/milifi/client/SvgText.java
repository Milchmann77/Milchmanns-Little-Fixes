package net.milchmann77.milifi.client;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Setzt den Text eines text-Elements: tspan mit eigenen Orten und Stilen, Ausrichtung (text-anchor), Drehung einzelner
 * Buchstaben, Text entlang eines Pfads (textPath). Schriften sind die des Computers; fehlt eine, gilt die naechste in
 * font-family, zuletzt eine mit Serifen wie im Browser. Heraus kommen Umrisse.
 */
@SideOnly(Side.CLIENT)
final class SvgText {

    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    /** So gross werden die Umrisse geholt und dann verkleinert - sonst runden manche Schriften sie auf Pixel. */
    private static final float SIZE = 100.0F;
    private static final Map<String, Font> FONTS = new HashMap<String, Font>();

    /** Ein Stueck Text mit einem Stil. */
    static final class Run {
        final Shape outline;
        final SvgCss.Style style;
        /** Umfang des ganzen Textes, fuer Verlaeufe. */
        Rectangle2D box;

        Run(Shape outline, SvgCss.Style style) {
            this.outline = outline;
            this.style = style;
        }
    }

    private static final class Letter {
        final String text;
        final SvgCss.Style style;
        final Element path;
        double x = Double.NaN;
        double y = Double.NaN;
        double dx = Double.NaN;
        double dy = Double.NaN;
        double turn = Double.NaN;

        Letter(String text, SvgCss.Style style, Element path) {
            this.text = text;
            this.style = style;
            this.path = path;
        }

        boolean moved() {
            return !Double.isNaN(x) || !Double.isNaN(y) || !Double.isNaN(dx) || !Double.isNaN(dy)
                    || !Double.isNaN(turn);
        }
    }

    private final SvgPainter painter;
    private final SvgPainter.View view;
    private final List<Letter> letters = new ArrayList<Letter>();
    private boolean space = true;

    SvgText(SvgPainter painter, SvgPainter.View view) {
        this.painter = painter;
        this.view = view;
    }

    List<Run> layout(Element text, SvgCss.Style style) {
        collect(text, style, null, keeps(text, style, false));
        // ein Leerzeichen am Ende zaehlt nicht
        if (!letters.isEmpty() && " ".equals(letters.get(letters.size() - 1).text) && !keeps(text, style, false)) {
            letters.remove(letters.size() - 1);
        }
        List<Run> runs = new ArrayList<Run>();
        double[] pen = {0.0, 0.0};
        for (int i = 0; i < letters.size();) {
            int end = i + 1;
            Letter first = letters.get(i);
            while (end < letters.size() && Double.isNaN(letters.get(end).x) && Double.isNaN(letters.get(end).y)
                    && letters.get(end).path == first.path) {
                end++;
            }
            if (first.path != null) {
                along(first.path, i, end, runs);
            } else {
                chunk(i, end, pen, runs);
            }
            i = end;
        }
        Rectangle2D box = null;
        for (Run run : runs) {
            Rectangle2D b = run.outline.getBounds2D();
            box = b.isEmpty() ? box : SvgPainter.join(box, b);
        }
        for (Run run : runs) {
            run.box = box == null ? new Rectangle2D.Double() : box;
        }
        return runs;
    }

    // ------------------------------------------------------------------
    // Buchstaben sammeln
    // ------------------------------------------------------------------

    private static boolean keeps(Element e, SvgCss.Style style, boolean above) {
        String white = style.get("white-space");
        String xml = e.getAttribute("xml:space");
        return white != null ? white.startsWith("pre") : xml.isEmpty() ? above : "preserve".equals(xml);
    }

    private void collect(Element e, SvgCss.Style style, Element path, boolean keep) {
        int from = letters.size();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                add(n.getNodeValue(), style, path, keep);
            } else if (n instanceof Element) {
                Element child = (Element) n;
                String name = SvgCss.name(child);
                SvgCss.Style own = painter.css.style(child, style);
                if (own.is("display", "none")) {
                    continue;
                }
                if ("tspan".equals(name) || "a".equals(name)) {
                    collect(child, own, path, keeps(child, own, keep));
                } else if ("textPath".equals(name) && painter.target(child) != null) {
                    space = true;
                    collect(child, own, child, keeps(child, own, keep));
                }
            }
        }
        if ("textPath".equals(SvgCss.name(e))) {
            return;
        }
        for (String name : new String[] {"x", "y", "dx", "dy", "rotate"}) {
            String value = e.getAttribute(name).trim();
            if (value.isEmpty()) {
                continue;
            }
            String[] parts = value.split("[\\s,]+");
            boolean turn = "rotate".equals(name);
            for (int i = 0; from + i < letters.size() && (i < parts.length || turn); i++) {
                double v = SvgValues.length(parts[Math.min(i, parts.length - 1)], name.endsWith("x") ? view.width
                        : view.height, style.fontSize(), Double.NaN);
                place(letters.get(from + i), name, v);
            }
        }
    }

    private static void place(Letter letter, String name, double v) {
        switch (name) {
            case "x":
                letter.x = Double.isNaN(letter.x) ? v : letter.x;
                break;
            case "y":
                letter.y = Double.isNaN(letter.y) ? v : letter.y;
                break;
            case "dx":
                letter.dx = Double.isNaN(letter.dx) ? v : letter.dx;
                break;
            case "dy":
                letter.dy = Double.isNaN(letter.dy) ? v : letter.dy;
                break;
            default:
                letter.turn = Double.isNaN(letter.turn) ? v : letter.turn;
                break;
        }
    }

    private void add(String text, SvgCss.Style style, Element path, boolean keep) {
        String change = style.get("text-transform", "none");
        String s = "uppercase".equals(change) ? text.toUpperCase(Locale.ROOT) : "lowercase".equals(change)
                ? text.toLowerCase(Locale.ROOT) : text;
        for (int i = 0; i < s.length();) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            boolean blank = c == ' ' || c == '\t' || c == '\n' || c == '\r';
            if (blank) {
                if (space && !keep) {
                    continue;
                }
                c = ' ';
            }
            space = blank;
            int type = Character.getType(c);
            if (!letters.isEmpty() && !blank && (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                    || c == 0x200D || c >= 0xFE00 && c <= 0xFE0F)
                    && letters.get(letters.size() - 1).style == style) {
                // gehoert zum Buchstaben davor
                Letter before = letters.remove(letters.size() - 1);
                letters.add(new Letter(before.text + new String(Character.toChars(c)), style, path));
                continue;
            }
            letters.add(new Letter(new String(Character.toChars(c)), style, path));
        }
    }

    // ------------------------------------------------------------------
    // Setzen
    // ------------------------------------------------------------------

    /** Von einem festen Ort bis zum naechsten; danach steht pen am Ende. */
    private void chunk(int from, int to, double[] pen, List<Run> runs) {
        Letter first = letters.get(from);
        pen[0] = Double.isNaN(first.x) ? pen[0] : first.x;
        pen[1] = Double.isNaN(first.y) ? pen[1] : first.y;
        double start = pen[0];
        List<Run> own = new ArrayList<Run>();
        for (int i = from; i < to;) {
            Letter l = letters.get(i);
            pen[0] += Double.isNaN(l.dx) ? 0.0 : l.dx;
            pen[1] += Double.isNaN(l.dy) ? 0.0 : l.dy;
            double apart = l.style.length("letter-spacing", 0.0, 0.0);
            double words = l.style.length("word-spacing", 0.0, 0.0);
            int end = i + 1;
            StringBuilder s = new StringBuilder(l.text);
            while (end < to && apart == 0.0 && words == 0.0 && Double.isNaN(l.turn) && !letters.get(end).moved()
                    && letters.get(end).style == l.style) {
                s.append(letters.get(end++).text);
            }
            Glyphs glyphs = glyphs(s.toString(), l.style);
            AffineTransform t = AffineTransform.getTranslateInstance(pen[0], pen[1] + baseline(l.style));
            if (!Double.isNaN(l.turn)) {
                t.rotate(Math.toRadians(l.turn));
            }
            own.add(new Run(glyphs.at(t), l.style));
            pen[0] += glyphs.width + apart + (" ".equals(l.text) ? words : 0.0);
            i = end;
        }
        String anchor = first.style.get("text-anchor", "start");
        double shift = "middle".equals(anchor) ? (start - pen[0]) / 2.0 : "end".equals(anchor) ? start - pen[0] : 0.0;
        for (Run run : own) {
            runs.add(shift == 0.0 ? run : new Run(AffineTransform.getTranslateInstance(shift, 0.0)
                    .createTransformedShape(run.outline), run.style));
        }
        pen[0] += shift;
    }

    /** Buchstaben entlang eines Pfads, jeder in der Mitte seiner Breite darauf. */
    private void along(Element textPath, int from, int to, List<Run> runs) {
        Element target = painter.target(textPath);
        String d = target.getAttribute("d");
        Shape shape = SvgPath.parse(d, Path2D.WIND_NON_ZERO).shape;
        AffineTransform t = SvgValues.transform(target.getAttribute("transform"));
        shape = t == null ? shape : t.createTransformedShape(shape);
        List<double[]> points = new ArrayList<double[]>();
        double length = 0.0;
        double[] c = new double[6];
        Rectangle2D box = shape.getBounds2D();
        double flat = Math.max(1.0E-6, Math.max(box.getWidth(), box.getHeight()) / 5000.0);
        for (PathIterator it = shape.getPathIterator(null, flat); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_CLOSE) {
                continue;
            }
            double[] last = points.isEmpty() ? null : points.get(points.size() - 1);
            if (type == PathIterator.SEG_LINETO && last != null) {
                length += Math.hypot(c[0] - last[0], c[1] - last[1]);
            }
            points.add(new double[] {c[0], c[1], length});
        }
        double[] advance = new double[to - from];
        double all = 0.0;
        for (int i = from; i < to; i++) {
            Letter l = letters.get(i);
            advance[i - from] = glyphs(l.text, l.style).width + l.style.length("letter-spacing", 0.0, 0.0);
            all += advance[i - from] + (Double.isNaN(l.dx) ? 0.0 : l.dx);
        }
        SvgCss.Style style = letters.get(from).style;
        String anchor = style.get("text-anchor", "start");
        double at = SvgValues.length(textPath.getAttribute("startOffset"), length, style.fontSize(), 0.0)
                - ("middle".equals(anchor) ? all / 2.0 : "end".equals(anchor) ? all : 0.0);
        int p = 1;
        double down = 0.0;
        for (int i = from; i < to; i++) {
            Letter l = letters.get(i);
            at += Double.isNaN(l.dx) ? 0.0 : l.dx;
            down += Double.isNaN(l.dy) ? 0.0 : l.dy;
            double mid = at + advance[i - from] / 2.0;
            at += advance[i - from];
            if (mid < 0.0 || mid > length || points.size() < 2) {
                continue;
            }
            while (p < points.size() - 1 && points.get(p)[2] < mid) {
                p++;
            }
            double[] a = points.get(p - 1);
            double[] b = points.get(p);
            double part = b[2] > a[2] ? (mid - a[2]) / (b[2] - a[2]) : 0.0;
            AffineTransform place = AffineTransform.getTranslateInstance(a[0] + (b[0] - a[0]) * part, a[1]
                    + (b[1] - a[1]) * part);
            place.rotate(Math.atan2(b[1] - a[1], b[0] - a[0]));
            place.translate(-advance[i - from] / 2.0, down + baseline(l.style));
            runs.add(new Run(glyphs(l.text, l.style).at(place), l.style));
        }
    }

    private static final class Glyphs {
        final Shape outline;
        final double width;
        final double scale;

        Glyphs(Shape outline, double width, double scale) {
            this.outline = outline;
            this.width = width;
            this.scale = scale;
        }

        Shape at(AffineTransform t) {
            AffineTransform s = new AffineTransform(t);
            s.scale(scale, scale);
            return s.createTransformedShape(outline);
        }
    }

    private static Glyphs glyphs(String text, SvgCss.Style style) {
        Font font = font(style, text);
        double scale = style.fontSize() / SIZE;
        char[] chars = text.toCharArray();
        GlyphVector v = font.layoutGlyphVector(CONTEXT, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT);
        return new Glyphs(v.getOutline(), v.getGlyphPosition(v.getNumGlyphs()).getX() * scale, scale);
    }

    /** Um so viel liegt die Grundlinie tiefer als die Stelle, an der der Text stehen soll. */
    private static double baseline(SvgCss.Style style) {
        String line = style.get("alignment-baseline", style.get("dominant-baseline", "auto"));
        double size = style.fontSize();
        double shift = 0.0;
        String up = style.get("baseline-shift");
        if (up != null) {
            shift = "sub".equals(up) ? size * 0.25 : "super".equals(up) ? -size * 0.4
                    : -SvgValues.length(up, size, size, 0.0);
        }
        if ("auto".equals(line) || "alphabetic".equals(line) || "baseline".equals(line)) {
            return shift;
        }
        LineMetrics m = font(style, "x").getLineMetrics("x", CONTEXT);
        double ascent = m.getAscent() * size / SIZE;
        double descent = m.getDescent() * size / SIZE;
        switch (line) {
            case "central":
                return shift + (ascent - descent) / 2.0;
            case "middle":
                return shift + size * 0.27;
            case "hanging":
                return shift + ascent * 0.8;
            case "text-before-edge":
            case "before-edge":
            case "text-top":
                return shift + ascent;
            case "text-after-edge":
            case "after-edge":
            case "text-bottom":
            case "ideographic":
                return shift - descent;
            default:
                return shift;
        }
    }

    // ------------------------------------------------------------------
    // Schriften
    // ------------------------------------------------------------------

    private static Font font(SvgCss.Style style, String text) {
        String families = style.get("font-family");
        String weight = style.get("font-weight");
        String slant = style.get("font-style");
        String all = style.get("font");
        if (all != null) {
            String lower = all.toLowerCase(Locale.ROOT);
            weight = weight != null ? weight : lower.matches(".*\\b(bold|bolder|[6-9]00)\\b.*") ? "bold" : null;
            slant = slant != null ? slant : lower.matches(".*\\b(italic|oblique)\\b.*") ? "italic" : null;
            if (families == null) {
                String[] parts = all.split("[\\d.]+(px|pt|em|rem|%|mm|cm|in|pc)(\\s*/\\s*\\S+)?\\s+", 2);
                families = parts.length > 1 ? parts[1] : null;
            }
        }
        boolean bold = weight != null && ("bold".equals(weight) || "bolder".equals(weight) || weight.matches("[6-9]\\d\\d"));
        boolean italic = slant != null && !"normal".equals(slant);
        String key = families + "|" + bold + "|" + italic;
        synchronized (FONTS) {
            Font font = FONTS.get(key);
            if (font == null) {
                font = find(families == null ? "serif" : families, (bold ? Font.BOLD : 0) | (italic ? Font.ITALIC : 0));
                FONTS.put(key, font);
            }
            if (font.canDisplayUpTo(text) >= 0) {
                // Dialog und Co. nehmen fuer jedes Zeichen eine Schrift, die es kennt
                Font wide = new Font(Font.SANS_SERIF, font.getStyle(), 1).deriveFont(SIZE);
                if (wide.canDisplayUpTo(text) < 0) {
                    return wide;
                }
            }
            return font;
        }
    }

    private static Font find(String families, int style) {
        for (String part : families.split(",")) {
            String name = part.trim().replace("'", "").replace("\"", "").trim();
            String lower = name.toLowerCase(Locale.ROOT);
            String known = lower.isEmpty() ? null : "sans-serif".equals(lower) || "sans".equals(lower)
                    || "system-ui".equals(lower) || "ui-sans-serif".equals(lower) || "-apple-system".equals(lower)
                    ? Font.SANS_SERIF : "serif".equals(lower) ? Font.SERIF
                    : "monospace".equals(lower) || "ui-monospace".equals(lower) ? Font.MONOSPACED : name;
            if (known == null) {
                continue;
            }
            Font font = new Font(known, style, 1);
            // eine unbekannte Schrift wird bei Java zu Dialog
            if (!known.equals(name) || "dialog".equals(lower)
                    || !"Dialog".equalsIgnoreCase(font.getFamily(Locale.ENGLISH))) {
                return font.deriveFont(SIZE);
            }
        }
        return new Font(Font.SERIF, style, 1).deriveFont(SIZE);
    }
}
