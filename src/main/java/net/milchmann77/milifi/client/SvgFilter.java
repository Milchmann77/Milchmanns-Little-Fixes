package net.milchmann77.milifi.client;

import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Filter auf einem Zwischenbild (ARGB, Farben schon mit der Deckkraft malgenommen): Weichzeichner, Schatten, Versatz,
 * Farbmatrix, Kurven, Verknuepfen, Mischen, Verdicken. Was es sonst noch gibt (Licht, Rauschen, Bilder), laesst das Bild,
 * wie es ist.
 */
@SideOnly(Side.CLIENT)
final class SvgFilter {

    /** Mischarten fuer {@link #blend}; hue, saturation, color und luminosity gelten als normal. */
    static final Set<String> MODES = new HashSet<String>(Arrays.asList("multiply", "screen", "overlay", "darken",
            "lighten", "color-dodge", "color-burn", "hard-light", "soft-light", "difference", "exclusion"));

    private static final int[] TO_LINEAR = new int[256];
    private static final int[] TO_SRGB = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            TO_LINEAR[i] = (int) (255.0 * (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)) + 0.5);
            TO_SRGB[i] = (int) (255.0 * (c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1.0 / 2.4) - 0.055) + 0.5);
        }
    }

    private final SvgPainter painter;
    private final Element filter;
    private final Rectangle2D box;
    private final SvgPainter.View view;
    private final SvgCss.Style user;
    private int w;
    private int h;

    SvgFilter(SvgPainter painter, Element filter, Rectangle2D box, SvgPainter.View view, SvgCss.Style user) {
        this.painter = painter;
        this.filter = filter;
        this.box = box;
        this.view = view;
        this.user = user;
    }

    /** Wie weit der Filter reicht, in den Koordinaten des Elements. */
    static Rectangle2D region(Element filter, Rectangle2D box, SvgPainter.View view, SvgCss.Style style) {
        Rectangle2D region = SvgPainter.region(filter, !"userSpaceOnUse".equals(filter.getAttribute("filterUnits")), box,
                view, style);
        return region == null ? new Rectangle2D.Double() : region;
    }

    void apply(int[] image, int width, int height) {
        w = width;
        h = height;
        SvgCss.Style own = painter.css.style(filter, painter.parents(filter));
        Map<String, int[]> results = new HashMap<String, int[]>();
        results.put("SourceGraphic", image.clone());
        int[] last = results.get("SourceGraphic");
        for (Node n = filter.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element) || !SvgCss.name((Element) n).startsWith("fe")) {
                continue;
            }
            Element e = (Element) n;
            int[] out = step(e, painter.css.style(e, own), results, last);
            String name = e.getAttribute("result");
            if (!name.isEmpty()) {
                results.put(name, out);
            }
            last = out;
        }
        System.arraycopy(last, 0, image, 0, image.length);
    }

    private int[] input(String name, Map<String, int[]> results, int[] last) {
        int[] found = results.get(name);
        if (found != null) {
            return found;
        }
        if ("SourceAlpha".equals(name)) {
            int[] out = results.get("SourceGraphic").clone();
            for (int i = 0; i < out.length; i++) {
                out[i] &= 0xFF000000;
            }
            return out;
        }
        return "BackgroundImage".equals(name) || "BackgroundAlpha".equals(name) ? new int[w * h] : last;
    }

    private int[] step(Element e, SvgCss.Style style, Map<String, int[]> results, int[] last) {
        int[] in = input(e.getAttribute("in"), results, last);
        boolean linear = !style.is("color-interpolation-filters", "sRGB");
        switch (SvgCss.name(e)) {
            case "feGaussianBlur": {
                double[] v = SvgValues.numbers(e.getAttribute("stdDeviation"));
                double sx = v.length > 0 ? v[0] : 0.0;
                return blur(in, across(sx), down(v.length > 1 ? v[1] : sx), linear);
            }
            case "feOffset":
                return moved(in, across(number(e, "dx", 0.0)), down(number(e, "dy", 0.0)));
            case "feFlood":
                int[] flood = new int[w * h];
                Arrays.fill(flood, flood(style));
                return flood;
            case "feDropShadow": {
                double[] v = SvgValues.numbers(e.getAttribute("stdDeviation"));
                double sx = v.length > 0 ? v[0] : 2.0;
                int[] shadow = moved(blur(in, across(sx), down(v.length > 1 ? v[1] : sx), false),
                        across(number(e, "dx", 2.0)), down(number(e, "dy", 2.0)));
                int color = flood(style);
                for (int i = 0; i < shadow.length; i++) {
                    shadow[i] = over(in[i], times(color, shadow[i] >>> 24));
                }
                return shadow;
            }
            case "feMerge":
                int[] merged = new int[w * h];
                for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
                    if (n instanceof Element && "feMergeNode".equals(SvgCss.name((Element) n))) {
                        int[] layer = input(((Element) n).getAttribute("in"), results, last);
                        for (int i = 0; i < merged.length; i++) {
                            merged[i] = over(layer[i], merged[i]);
                        }
                    }
                }
                return merged;
            case "feBlend": {
                int[] out = in.clone();
                String mode = e.getAttribute("mode").isEmpty() ? "normal" : e.getAttribute("mode");
                int[] below = input(e.getAttribute("in2"), results, last);
                blend(out, below, mode);
                for (int i = 0; i < out.length; i++) {
                    out[i] = over(out[i], below[i]);
                }
                return out;
            }
            case "feComposite":
                return composite(in, input(e.getAttribute("in2"), results, last), e);
            case "feColorMatrix":
                return matrix(in, matrix(e), linear);
            case "feComponentTransfer":
                return curves(in, e, linear);
            case "feMorphology": {
                double[] v = SvgValues.numbers(e.getAttribute("radius"));
                double rx = v.length > 0 ? v[0] : 0.0;
                return thick(in, (int) Math.round(across(rx)), (int) Math.round(down(v.length > 1 ? v[1] : rx)),
                        "dilate".equals(e.getAttribute("operator")));
            }
            default:
                return in;
        }
    }

    private static double number(Element e, String name, double otherwise) {
        return SvgValues.ratio(e.getAttribute(name), otherwise);
    }

    /** Laengen des Filters in Pixeln. */
    private double across(double v) {
        double unit = "objectBoundingBox".equals(filter.getAttribute("primitiveUnits")) && box != null ? box.getWidth()
                : 1.0;
        return v * unit * Math.hypot(view.at.getScaleX(), view.at.getShearY());
    }

    private double down(double v) {
        double unit = "objectBoundingBox".equals(filter.getAttribute("primitiveUnits")) && box != null ? box.getHeight()
                : 1.0;
        return v * unit * Math.hypot(view.at.getScaleY(), view.at.getShearX());
    }

    private int flood(SvgCss.Style style) {
        Integer color = style.color("flood-color");
        int argb = color == null ? 0xFF000000 : color.intValue();
        return times(argb | 0xFF000000, (int) ((argb >>> 24) * style.opacity("flood-opacity") + 0.5));
    }

    // ------------------------------------------------------------------
    // Rechnen
    // ------------------------------------------------------------------

    private static int times(int c, int by) {
        return ((c >>> 24) * by + 127) / 255 << 24 | ((c >> 16 & 255) * by + 127) / 255 << 16
                | ((c >> 8 & 255) * by + 127) / 255 << 8 | ((c & 255) * by + 127) / 255;
    }

    private static int plus(int a, int b) {
        return Math.min(255, (a >>> 24) + (b >>> 24)) << 24 | Math.min(255, (a >> 16 & 255) + (b >> 16 & 255)) << 16
                | Math.min(255, (a >> 8 & 255) + (b >> 8 & 255)) << 8 | Math.min(255, (a & 255) + (b & 255));
    }

    private static int over(int top, int below) {
        int a = top >>> 24;
        return a == 255 ? top : a == 0 && top == 0 ? below : plus(top, times(below, 255 - a));
    }

    private static int pack(double a, double r, double g, double b) {
        double alpha = SvgValues.clamp(a);
        return (int) (alpha * 255.0 + 0.5) << 24 | (int) (SvgValues.clamp(r) * alpha * 255.0 + 0.5) << 16
                | (int) (SvgValues.clamp(g) * alpha * 255.0 + 0.5) << 8
                | (int) (SvgValues.clamp(b) * alpha * 255.0 + 0.5);
    }

    /** Jede Farbe ohne ihre Deckkraft durch die Tabelle. */
    private static int[] mapped(int[] in, int[] table) {
        int[] out = new int[in.length];
        for (int i = 0; i < in.length; i++) {
            int c = in[i];
            int a = c >>> 24;
            if (a > 0) {
                int half = a / 2;
                out[i] = a << 24 | (table[Math.min(255, ((c >> 16 & 255) * 255 + half) / a)] * a + 127) / 255 << 16
                        | (table[Math.min(255, ((c >> 8 & 255) * 255 + half) / a)] * a + 127) / 255 << 8
                        | (table[Math.min(255, ((c & 255) * 255 + half) / a)] * a + 127) / 255;
            }
        }
        return out;
    }

    private int[] moved(int[] in, double dx, double dy) {
        int mx = (int) Math.round(dx);
        int my = (int) Math.round(dy);
        int[] out = new int[in.length];
        for (int y = Math.max(0, my); y < Math.min(h, h + my); y++) {
            int from = Math.max(0, mx);
            int count = Math.min(w, w + mx) - from;
            if (count > 0) {
                System.arraycopy(in, (y - my) * w + from - mx, out, y * w + from, count);
            }
        }
        return out;
    }

    /** Dreimal mit einem Kasten gemittelt - so machen es auch die Browser. */
    private int[] blur(int[] in, double sx, double sy, boolean linear) {
        int[] now = linear && colored(in) ? mapped(in, TO_LINEAR) : in.clone();
        boolean back = linear && colored(in);
        int[] other = new int[in.length];
        for (int axis = 0; axis < 2; axis++) {
            double s = axis == 0 ? sx : sy;
            int d = (int) Math.floor(s * 3.0 * Math.sqrt(2.0 * Math.PI) / 4.0 + 0.5);
            if (d < 2) {
                continue;
            }
            int lines = axis == 0 ? h : w;
            int length = axis == 0 ? w : h;
            int step = axis == 0 ? 1 : w;
            int next = axis == 0 ? w : 1;
            for (int pass = 0; pass < 3; pass++) {
                // ungerade: dreimal mittig; gerade: einmal nach links, einmal nach rechts, einmal eins breiter
                int size = d % 2 == 0 && pass == 2 ? d + 1 : d;
                int left = d % 2 == 0 ? pass == 1 ? d / 2 - 1 : d / 2 : d / 2;
                for (int l = 0; l < lines; l++) {
                    box(now, other, l * next, step, length, size, left);
                }
                int[] swap = now;
                now = other;
                other = swap;
            }
        }
        return back ? mapped(now, TO_SRGB) : now;
    }

    /** Ist etwas darin weder schwarz noch weiss? Sonst ist es egal, in welchem Farbraum gemittelt wird. */
    private static boolean colored(int[] in) {
        for (int c : in) {
            int a = c >>> 24;
            int r = c >> 16 & 255;
            if (r != (c >> 8 & 255) || r != (c & 255) || r != 0 && r != a) {
                return true;
            }
        }
        return false;
    }

    private static void box(int[] in, int[] out, int at, int step, int length, int size, int left) {
        long a = 0;
        long r = 0;
        long g = 0;
        long b = 0;
        int right = size - left - 1;
        for (int i = 0; i <= right && i < length; i++) {
            int c = in[at + i * step];
            a += c >>> 24;
            r += c >> 16 & 255;
            g += c >> 8 & 255;
            b += c & 255;
        }
        int half = size / 2;
        for (int i = 0; i < length; i++) {
            out[at + i * step] = (int) ((a + half) / size) << 24 | (int) ((r + half) / size) << 16
                    | (int) ((g + half) / size) << 8 | (int) ((b + half) / size);
            if (i + right + 1 < length) {
                int c = in[at + (i + right + 1) * step];
                a += c >>> 24;
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
            if (i - left >= 0) {
                int c = in[at + (i - left) * step];
                a -= c >>> 24;
                r -= c >> 16 & 255;
                g -= c >> 8 & 255;
                b -= c & 255;
            }
        }
    }

    private int[] thick(int[] in, int rx, int ry, boolean more) {
        if (rx <= 0 && ry <= 0) {
            return in;
        }
        int[] now = in;
        for (int axis = 0; axis < 2; axis++) {
            int radius = Math.min(200, axis == 0 ? rx : ry);
            int[] out = new int[in.length];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int best = now[y * w + x];
                    for (int k = -radius; k <= radius; k++) {
                        int px = axis == 0 ? x + k : x;
                        int py = axis == 0 ? y : y + k;
                        int c = px < 0 || py < 0 || px >= w || py >= h ? 0 : now[py * w + px];
                        int joined = 0;
                        for (int s = 0; s < 32; s += 8) {
                            int p = best >>> s & 255;
                            int q = c >>> s & 255;
                            joined |= (more ? Math.max(p, q) : Math.min(p, q)) << s;
                        }
                        best = joined;
                    }
                    out[y * w + x] = best;
                }
            }
            now = out;
        }
        return now;
    }

    private static int[] composite(int[] in, int[] in2, Element e) {
        String how = e.getAttribute("operator");
        double k1 = number(e, "k1", 0.0);
        double k2 = number(e, "k2", 0.0);
        double k3 = number(e, "k3", 0.0);
        double k4 = number(e, "k4", 0.0);
        int[] out = new int[in.length];
        for (int i = 0; i < out.length; i++) {
            int a = in[i];
            int b = in2[i];
            switch (how) {
                case "in":
                    out[i] = times(a, b >>> 24);
                    break;
                case "out":
                    out[i] = times(a, 255 - (b >>> 24));
                    break;
                case "atop":
                    out[i] = plus(times(a, b >>> 24), times(b, 255 - (a >>> 24)));
                    break;
                case "xor":
                    out[i] = plus(times(a, 255 - (b >>> 24)), times(b, 255 - (a >>> 24)));
                    break;
                case "arithmetic":
                    int alpha = 0;
                    int c = 0;
                    for (int s = 24; s >= 0; s -= 8) {
                        double p = (a >>> s & 255) / 255.0;
                        double q = (b >>> s & 255) / 255.0;
                        int v = (int) (SvgValues.clamp(k1 * p * q + k2 * p + k3 * q + k4) * 255.0 + 0.5);
                        alpha = s == 24 ? v : alpha;
                        c |= Math.min(alpha, v) << s;
                    }
                    out[i] = c;
                    break;
                default:
                    out[i] = over(a, b);
                    break;
            }
        }
        return out;
    }

    private static double[] matrix(Element e) {
        double[] v = SvgValues.numbers(e.getAttribute("values"));
        double[] one = {1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0};
        switch (e.getAttribute("type")) {
            case "saturate": {
                double s = v.length > 0 ? v[0] : 1.0;
                return new double[] {0.213 + 0.787 * s, 0.715 - 0.715 * s, 0.072 - 0.072 * s, 0, 0, 0.213 - 0.213 * s,
                        0.715 + 0.285 * s, 0.072 - 0.072 * s, 0, 0, 0.213 - 0.213 * s, 0.715 - 0.715 * s,
                        0.072 + 0.928 * s, 0, 0, 0, 0, 0, 1, 0};
            }
            case "hueRotate": {
                double c = Math.cos(Math.toRadians(v.length > 0 ? v[0] : 0.0));
                double s = Math.sin(Math.toRadians(v.length > 0 ? v[0] : 0.0));
                return new double[] {0.213 + c * 0.787 - s * 0.213, 0.715 - c * 0.715 - s * 0.715,
                        0.072 - c * 0.072 + s * 0.928, 0, 0, 0.213 - c * 0.213 + s * 0.143, 0.715 + c * 0.285 + s * 0.140,
                        0.072 - c * 0.072 - s * 0.283, 0, 0, 0.213 - c * 0.213 - s * 0.787,
                        0.715 - c * 0.715 + s * 0.715, 0.072 + c * 0.928 + s * 0.072, 0, 0, 0, 0, 0, 1, 0};
            }
            case "luminanceToAlpha":
                return new double[] {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.2125, 0.7154, 0.0721, 0, 0};
            default:
                return v.length == 20 ? v : one;
        }
    }

    private static int[] matrix(int[] in, double[] m, boolean linear) {
        int[] from = linear ? mapped(in, TO_LINEAR) : in;
        int[] out = new int[in.length];
        for (int i = 0; i < in.length; i++) {
            int c = from[i];
            double a = (c >>> 24) / 255.0;
            double r = a > 0.0 ? (c >> 16 & 255) / 255.0 / a : 0.0;
            double g = a > 0.0 ? (c >> 8 & 255) / 255.0 / a : 0.0;
            double b = a > 0.0 ? (c & 255) / 255.0 / a : 0.0;
            out[i] = pack(m[15] * r + m[16] * g + m[17] * b + m[18] * a + m[19],
                    m[0] * r + m[1] * g + m[2] * b + m[3] * a + m[4], m[5] * r + m[6] * g + m[7] * b + m[8] * a + m[9],
                    m[10] * r + m[11] * g + m[12] * b + m[13] * a + m[14]);
        }
        return linear ? mapped(out, TO_SRGB) : out;
    }

    private static int[] curves(int[] in, Element e, boolean linear) {
        double[][] table = new double[4][256];
        for (int k = 0; k < 4; k++) {
            for (int i = 0; i < 256; i++) {
                table[k][i] = i / 255.0;
            }
        }
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            int k = n instanceof Element ? "feFuncRfeFuncGfeFuncBfeFuncA".indexOf(SvgCss.name((Element) n)) : -1;
            if (k >= 0) {
                curve(table[k / 7], (Element) n);
            }
        }
        int[] from = linear ? mapped(in, TO_LINEAR) : in;
        int[] out = new int[in.length];
        for (int i = 0; i < in.length; i++) {
            int c = from[i];
            int a = c >>> 24;
            int half = a / 2;
            out[i] = pack(table[3][a], table[0][a == 0 ? 0 : Math.min(255, ((c >> 16 & 255) * 255 + half) / a)],
                    table[1][a == 0 ? 0 : Math.min(255, ((c >> 8 & 255) * 255 + half) / a)],
                    table[2][a == 0 ? 0 : Math.min(255, ((c & 255) * 255 + half) / a)]);
        }
        return linear ? mapped(out, TO_SRGB) : out;
    }

    private static void curve(double[] table, Element e) {
        double[] v = SvgValues.numbers(e.getAttribute("tableValues"));
        String type = e.getAttribute("type");
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            if ("linear".equals(type)) {
                table[i] = number(e, "slope", 1.0) * c + number(e, "intercept", 0.0);
            } else if ("gamma".equals(type)) {
                table[i] = number(e, "amplitude", 1.0) * Math.pow(c, number(e, "exponent", 1.0))
                        + number(e, "offset", 0.0);
            } else if ("table".equals(type) && v.length > 1) {
                int k = Math.min(v.length - 2, (int) (c * (v.length - 1)));
                table[i] = v[k] + (c * (v.length - 1) - k) * (v[k + 1] - v[k]);
            } else if ("discrete".equals(type) && v.length > 0) {
                table[i] = v[Math.min(v.length - 1, (int) (c * v.length))];
            }
            table[i] = SvgValues.clamp(table[i]);
        }
    }

    // ------------------------------------------------------------------
    // Mischen
    // ------------------------------------------------------------------

    /** Aendert die Farben von top so, dass sie, normal ueber below gelegt, wie in mode gemischt aussehen. */
    static void blend(int[] top, int[] below, String mode) {
        String how = mode.toLowerCase(Locale.ROOT);
        if (!MODES.contains(how)) {
            return;
        }
        for (int i = 0; i < top.length; i++) {
            int s = top[i];
            int d = below[i];
            double sa = (s >>> 24) / 255.0;
            double da = (d >>> 24) / 255.0;
            if (sa == 0.0 || da == 0.0) {
                continue;
            }
            int out = s & 0xFF000000;
            for (int k = 16; k >= 0; k -= 8) {
                double cs = (s >> k & 255) / 255.0 / sa;
                double cd = (d >> k & 255) / 255.0 / da;
                double mixed = (1.0 - da) * cs + da * mix(how, Math.min(1.0, cs), Math.min(1.0, cd));
                out |= (int) (SvgValues.clamp(mixed) * sa * 255.0 + 0.5) << k;
            }
            top[i] = out;
        }
    }

    private static double mix(String how, double s, double d) {
        switch (how) {
            case "multiply":
                return s * d;
            case "screen":
                return s + d - s * d;
            case "darken":
                return Math.min(s, d);
            case "lighten":
                return Math.max(s, d);
            case "overlay":
                return mix("hard-light", d, s);
            case "hard-light":
                return s <= 0.5 ? 2.0 * s * d : 1.0 - 2.0 * (1.0 - s) * (1.0 - d);
            case "color-dodge":
                return d == 0.0 ? 0.0 : s >= 1.0 ? 1.0 : Math.min(1.0, d / (1.0 - s));
            case "color-burn":
                return d >= 1.0 ? 1.0 : s <= 0.0 ? 0.0 : 1.0 - Math.min(1.0, (1.0 - d) / s);
            case "soft-light":
                double e = d <= 0.25 ? ((16.0 * d - 12.0) * d + 4.0) * d : Math.sqrt(d);
                return s <= 0.5 ? d - (1.0 - 2.0 * s) * d * (1.0 - d) : d + (2.0 * s - 1.0) * (e - d);
            case "difference":
                return Math.abs(s - d);
            case "exclusion":
                return s + d - 2.0 * s * d;
            default:
                return s;
        }
    }
}
