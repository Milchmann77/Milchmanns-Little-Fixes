package net.milchmann77.milifi.client;

import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Zahlen, Laengen, Farben und Transformationen, wie sie in SVG und CSS stehen. */
@SideOnly(Side.CLIENT)
final class SvgValues {

    private static final String NUMBER = "[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?";
    private static final Pattern NUMBERS = Pattern.compile(NUMBER);
    private static final Pattern LENGTH = Pattern.compile("(" + NUMBER + ")\\s*([a-z%]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FUNCTION = Pattern.compile("([a-zA-Z\\-]+)\\s*\\(([^()]*)\\)");
    /** Weiter weg liegt nichts Sinnvolles mehr, und mit unendlich laesst sich nicht rechnen. */
    private static final double LIMIT = 1.0E9;

    private static final Map<String, Integer> NAMES = new HashMap<String, Integer>();
    static {
        String[] all = ("aliceblue f0f8ff antiquewhite faebd7 aqua 00ffff aquamarine 7fffd4 azure f0ffff beige f5f5dc "
                + "bisque ffe4c4 black 000000 blanchedalmond ffebcd blue 0000ff blueviolet 8a2be2 brown a52a2a "
                + "burlywood deb887 cadetblue 5f9ea0 chartreuse 7fff00 chocolate d2691e coral ff7f50 "
                + "cornflowerblue 6495ed cornsilk fff8dc crimson dc143c cyan 00ffff darkblue 00008b darkcyan 008b8b "
                + "darkgoldenrod b8860b darkgray a9a9a9 darkgreen 006400 darkgrey a9a9a9 darkkhaki bdb76b "
                + "darkmagenta 8b008b darkolivegreen 556b2f darkorange ff8c00 darkorchid 9932cc darkred 8b0000 "
                + "darksalmon e9967a darkseagreen 8fbc8f darkslateblue 483d8b darkslategray 2f4f4f "
                + "darkslategrey 2f4f4f darkturquoise 00ced1 darkviolet 9400d3 deeppink ff1493 deepskyblue 00bfff "
                + "dimgray 696969 dimgrey 696969 dodgerblue 1e90ff firebrick b22222 floralwhite fffaf0 "
                + "forestgreen 228b22 fuchsia ff00ff gainsboro dcdcdc ghostwhite f8f8ff gold ffd700 goldenrod daa520 "
                + "gray 808080 green 008000 greenyellow adff2f grey 808080 honeydew f0fff0 hotpink ff69b4 "
                + "indianred cd5c5c indigo 4b0082 ivory fffff0 khaki f0e68c lavender e6e6fa lavenderblush fff0f5 "
                + "lawngreen 7cfc00 lemonchiffon fffacd lightblue add8e6 lightcoral f08080 lightcyan e0ffff "
                + "lightgoldenrodyellow fafad2 lightgray d3d3d3 lightgreen 90ee90 lightgrey d3d3d3 lightpink ffb6c1 "
                + "lightsalmon ffa07a lightseagreen 20b2aa lightskyblue 87cefa lightslategray 778899 "
                + "lightslategrey 778899 lightsteelblue b0c4de lightyellow ffffe0 lime 00ff00 limegreen 32cd32 "
                + "linen faf0e6 magenta ff00ff maroon 800000 mediumaquamarine 66cdaa mediumblue 0000cd "
                + "mediumorchid ba55d3 mediumpurple 9370db mediumseagreen 3cb371 mediumslateblue 7b68ee "
                + "mediumspringgreen 00fa9a mediumturquoise 48d1cc mediumvioletred c71585 midnightblue 191970 "
                + "mintcream f5fffa mistyrose ffe4e1 moccasin ffe4b5 navajowhite ffdead navy 000080 oldlace fdf5e6 "
                + "olive 808000 olivedrab 6b8e23 orange ffa500 orangered ff4500 orchid da70d6 palegoldenrod eee8aa "
                + "palegreen 98fb98 paleturquoise afeeee palevioletred db7093 papayawhip ffefd5 peachpuff ffdab9 "
                + "peru cd853f pink ffc0cb plum dda0dd powderblue b0e0e6 purple 800080 rebeccapurple 663399 "
                + "red ff0000 rosybrown bc8f8f royalblue 4169e1 saddlebrown 8b4513 salmon fa8072 sandybrown f4a460 "
                + "seagreen 2e8b57 seashell fff5ee sienna a0522d silver c0c0c0 skyblue 87ceeb slateblue 6a5acd "
                + "slategray 708090 slategrey 708090 snow fffafa springgreen 00ff7f steelblue 4682b4 tan d2b48c "
                + "teal 008080 thistle d8bfd8 tomato ff6347 turquoise 40e0d0 violet ee82ee wheat f5deb3 white ffffff "
                + "whitesmoke f5f5f5 yellow ffff00 yellowgreen 9acd32").split(" ");
        for (int i = 0; i < all.length; i += 2) {
            NAMES.put(all[i], Integer.valueOf(0xFF000000 | Integer.parseInt(all[i + 1], 16)));
        }
    }

    private SvgValues() {
    }

    // ------------------------------------------------------------------
    // Zahlen und Laengen
    // ------------------------------------------------------------------

    static double number(String text) {
        return Math.max(-LIMIT, Math.min(LIMIT, Double.parseDouble(text)));
    }

    /** Alle Zahlen im Text, egal wie getrennt. */
    static double[] numbers(String text) {
        List<Double> found = new ArrayList<Double>();
        Matcher m = NUMBERS.matcher(text == null ? "" : text);
        while (m.find()) {
            found.add(Double.valueOf(number(m.group())));
        }
        double[] out = new double[found.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = found.get(i).doubleValue();
        }
        return out;
    }

    /** Eine Zahl oder ein Prozentwert als Anteil (0.5 = 50%). */
    static double ratio(String text, double otherwise) {
        Matcher m = LENGTH.matcher(text == null ? "" : text.trim());
        return !m.matches() ? otherwise : number(m.group(1)) / ("%".equals(m.group(2)) ? 100.0 : 1.0);
    }

    /**
     * Eine Laenge in Pixeln (96 dpi wie im Browser); Prozent von whole, em von fontSize. otherwise, wenn dort keine
     * steht.
     */
    static double length(String text, double whole, double fontSize, double otherwise) {
        Matcher m = LENGTH.matcher(text == null ? "" : text.trim());
        if (!m.matches()) {
            return otherwise;
        }
        double value = number(m.group(1));
        switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "":
            case "px":
                return value;
            case "%":
                return value * whole / 100.0;
            case "em":
                return value * fontSize;
            case "rem":
                return value * 16.0;
            case "ex":
            case "ch":
                return value * fontSize / 2.0;
            case "in":
                return value * 96.0;
            case "cm":
                return value * 96.0 / 2.54;
            case "mm":
                return value * 96.0 / 25.4;
            case "q":
                return value * 96.0 / 101.6;
            case "pt":
                return value * 96.0 / 72.0;
            case "pc":
                return value * 16.0;
            default:
                return otherwise;
        }
    }

    // ------------------------------------------------------------------
    // Farben
    // ------------------------------------------------------------------

    /** Die Farbe als ARGB; null, wenn es keine ist. currentColor kennt nur {@link SvgCss.Style}. */
    static Integer color(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            return hex(s.substring(1));
        }
        if ("transparent".equals(s)) {
            return Integer.valueOf(0);
        }
        int open = s.indexOf('(');
        if (open < 0 || !s.endsWith(")")) {
            return NAMES.get(s);
        }
        String name = s.substring(0, open).trim();
        String body = s.substring(open + 1, s.length() - 1);
        if ("light-dark".equals(name)) {
            int depth = 0;
            for (int i = 0; i < body.length(); i++) {
                char c = body.charAt(i);
                depth += c == '(' ? 1 : c == ')' ? -1 : 0;
                if (c == ',' && depth == 0) {
                    return color(body.substring(0, i));
                }
            }
            return null;
        }
        String[] parts = body.trim().split("[\\s,/]+");
        if (parts.length < 3) {
            return null;
        }
        double alpha = parts.length > 3 ? clamp(ratio(parts[3], 1.0)) : 1.0;
        double r;
        double g;
        double b;
        if (name.startsWith("rgb")) {
            r = channel(parts[0]);
            g = channel(parts[1]);
            b = channel(parts[2]);
        } else if (name.startsWith("hsl")) {
            double h = angle(parts[0]) / 60.0;
            double saturation = clamp(ratio(parts[1], 0.0));
            double light = clamp(ratio(parts[2], 0.0));
            double span = saturation * Math.min(light, 1.0 - light);
            r = hue(h, light, span, 0);
            g = hue(h, light, span, 8);
            b = hue(h, light, span, 4);
        } else {
            return null;
        }
        return Integer.valueOf((int) (alpha * 255.0 + 0.5) << 24 | (int) (r * 255.0 + 0.5) << 16
                | (int) (g * 255.0 + 0.5) << 8 | (int) (b * 255.0 + 0.5));
    }

    private static double hue(double h, double light, double span, int n) {
        double k = ((n + h * 2.0) % 12.0 + 12.0) % 12.0;
        return light - span * Math.max(-1.0, Math.min(Math.min(k - 3.0, 9.0 - k), 1.0));
    }

    private static double channel(String s) {
        return clamp(s.endsWith("%") ? ratio(s, 0.0) : ratio(s, 0.0) / 255.0);
    }

    private static Integer hex(String s) {
        try {
            long v = Long.parseLong(s, 16);
            switch (s.length()) {
                case 3:
                case 4:
                    StringBuilder twice = new StringBuilder();
                    for (int i = 0; i < s.length(); i++) {
                        twice.append(s.charAt(i)).append(s.charAt(i));
                    }
                    return hex(twice.toString());
                case 6:
                    return Integer.valueOf((int) (0xFF000000L | v));
                case 8:
                    return Integer.valueOf((int) ((v & 255) << 24 | v >> 8));
                default:
                    return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    // ------------------------------------------------------------------
    // Transformationen
    // ------------------------------------------------------------------

    /** Winkel in Grad. */
    private static double angle(String text) {
        Matcher m = LENGTH.matcher(text.trim());
        if (!m.matches()) {
            return 0.0;
        }
        double value = number(m.group(1));
        switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "rad":
                return Math.toDegrees(value);
            case "grad":
                return value * 0.9;
            case "turn":
                return value * 360.0;
            default:
                return value;
        }
    }

    /** Die Liste aus transform (als Attribut oder CSS); null, wenn sie fehlt oder etwas Unbekanntes darin steht. */
    static AffineTransform transform(String text) {
        if (text == null || text.trim().isEmpty() || "none".equals(text.trim())) {
            return null;
        }
        AffineTransform all = new AffineTransform();
        Matcher m = FUNCTION.matcher(text);
        boolean any = false;
        while (m.find()) {
            String[] parts = m.group(2).trim().split("[\\s,]+");
            if (parts.length == 1 && parts[0].indexOf('-') > 0 || parts.length == 1 && parts[0].indexOf('+') > 0) {
                parts = split(parts[0]);
            }
            double[] v = new double[parts.length];
            for (int i = 0; i < v.length; i++) {
                v[i] = length(parts[i], 0.0, 16.0, Double.NaN);
            }
            double first = v[0];
            double second = v.length > 1 ? v[1] : 0.0;
            any = true;
            switch (m.group(1).toLowerCase(Locale.ROOT)) {
                case "matrix":
                    if (v.length < 6) {
                        return null;
                    }
                    all.concatenate(new AffineTransform(v[0], v[1], v[2], v[3], v[4], v[5]));
                    break;
                case "translate":
                    all.translate(first, second);
                    break;
                case "translatex":
                    all.translate(first, 0.0);
                    break;
                case "translatey":
                    all.translate(0.0, first);
                    break;
                case "scale":
                    all.scale(first, v.length > 1 ? second : first);
                    break;
                case "scalex":
                    all.scale(first, 1.0);
                    break;
                case "scaley":
                    all.scale(1.0, first);
                    break;
                case "rotate":
                    if (v.length > 2) {
                        all.rotate(Math.toRadians(angle(parts[0])), v[1], v[2]);
                    } else {
                        all.rotate(Math.toRadians(angle(parts[0])));
                    }
                    break;
                case "skewx":
                    all.shear(Math.tan(Math.toRadians(angle(parts[0]))), 0.0);
                    break;
                case "skewy":
                    all.shear(0.0, Math.tan(Math.toRadians(angle(parts[0]))));
                    break;
                default:
                    return null;
            }
        }
        return any && !Double.isNaN(all.getDeterminant()) ? all : null;
    }

    /** "10-5": zwei Zahlen ohne Trennzeichen. */
    private static String[] split(String text) {
        List<String> parts = new ArrayList<String>();
        Matcher m = NUMBERS.matcher(text);
        while (m.find()) {
            parts.add(m.group());
        }
        return parts.isEmpty() ? new String[] {text} : parts.toArray(new String[0]);
    }
}
