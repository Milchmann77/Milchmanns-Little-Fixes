package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Welche Eigenschaften ein Element der SVG hat: aus seinen Attributen, den style-Elementen und seinem style, in der
 * Reihenfolge des Browsers (Attribut, Regeln nach Gewicht, style am Element, !important), und was es von seinen Eltern
 * erbt.
 * <p>
 * Selektoren: Typ, Klassen, id, Attribute, :root, :first-child, :last-child, :nth-child, :not, mit Leerzeichen, &gt;,
 * + und ~ verbunden. @media gilt fuer den Bildschirm in heller Darstellung. var() mit eigenen Eigenschaften (--name).
 */
@SideOnly(Side.CLIENT)
final class SvgCss {

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/|<!--|-->", Pattern.DOTALL);
    private static final Pattern IMPORTANT = Pattern.compile("!\\s*important\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PART = Pattern.compile("([.#]?)((?:[\\w\\-\\u0080-\\uFFFF]|\\\\.)+)|(\\*)"
            + "|\\[\\s*([\\w:\\-]+)\\s*(?:([~|^$*]?=)\\s*(\"[^\"]*\"|'[^']*'|[^\\]\\s]+)\\s*)?\\]"
            + "|(::?[\\w\\-]+)(?:\\(([^()]*(?:\\([^()]*\\)[^()]*)*)\\))?");
    private static final Pattern VAR = Pattern.compile("var\\(\\s*(--[\\w\\-]+)\\s*(?:,((?:[^()]|\\([^()]*\\))*))?\\)");

    private static final Set<String> INHERITED = new HashSet<String>(Arrays.asList("fill", "fill-opacity", "fill-rule",
            "stroke", "stroke-width", "stroke-opacity", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit",
            "stroke-dasharray", "stroke-dashoffset", "color", "font", "font-family", "font-size", "font-weight",
            "font-style", "text-anchor", "visibility", "clip-rule", "marker", "marker-start", "marker-mid", "marker-end",
            "letter-spacing", "word-spacing", "paint-order", "white-space", "dominant-baseline",
            "color-interpolation-filters", "text-transform"));
    /** Attribute, die keine Eigenschaften sind, auch wenn sie so aussehen koennten. */
    private static final Set<String> GEOMETRY = new HashSet<String>(Arrays.asList("id", "class", "style", "d", "points",
            "x", "y", "width", "height", "cx", "cy", "r", "rx", "ry", "x1", "y1", "x2", "y2", "viewbox", "offset"));

    private final List<Rule> rules = new ArrayList<Rule>();
    private final Map<Element, Map<String, String>> declared = new IdentityHashMap<Element, Map<String, String>>();

    SvgCss(Document document) {
        StringBuilder css = new StringBuilder();
        NodeList all = document.getElementsByTagNameNS("*", "style");
        for (int i = 0; i < all.getLength(); i++) {
            css.append(all.item(i).getTextContent()).append('\n');
        }
        if (css.length() > 0) {
            rules(COMMENT.matcher(css).replaceAll(" "));
            Collections.sort(rules, Comparator.comparingInt((Rule r) -> r.weight));
        }
    }

    // ------------------------------------------------------------------
    // Regeln
    // ------------------------------------------------------------------

    private void rules(String css) {
        int i = 0;
        int n = css.length();
        while (i < n) {
            char first = css.charAt(i);
            if (Character.isWhitespace(first) || first == ';' || first == '}') {
                i++;
                continue;
            }
            int open = css.indexOf('{', i);
            if (first == '@') {
                int semi = css.indexOf(';', i);
                if (semi >= 0 && (open < 0 || semi < open)) {
                    i = semi + 1;
                    continue;
                }
                int end = open < 0 ? n : close(css, open);
                if (open > 0 && applies(css.substring(i, open).trim().toLowerCase(Locale.ROOT))) {
                    rules(css.substring(open + 1, end));
                }
                i = end + 1;
                continue;
            }
            if (open < 0) {
                return;
            }
            int end = close(css, open);
            List<String[]> declarations = declarations(css.substring(open + 1, end));
            for (String selector : splitTop(css.substring(i, open), ',')) {
                Rule rule = declarations.isEmpty() ? null : Rule.of(selector.trim(), declarations);
                if (rule != null) {
                    rules.add(rule);
                }
            }
            i = end + 1;
        }
    }

    /** Gelten die Regeln in diesem Block (@media ..., @supports ..., @layer ...)? */
    private static boolean applies(String head) {
        if (head.startsWith("@supports") || head.startsWith("@layer")) {
            return true;
        }
        if (!head.startsWith("@media")) {
            return false;
        }
        for (String query : head.substring(6).split(",")) {
            boolean not = query.trim().startsWith("not ");
            boolean yes = !query.contains("print") && !query.contains("dark") && !query.contains("-width")
                    && !query.contains("-height") && !query.contains("reduce)") && !query.contains("forced-colors")
                    && !query.contains("more)");
            if (yes != not) {
                return true;
            }
        }
        return false;
    }

    /** Index der schliessenden Klammer zu der bei open, verschachtelt; Ende des Textes, wenn sie fehlt. */
    private static int close(String css, int open) {
        int depth = 0;
        for (int i = open; i < css.length(); i++) {
            char c = css.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i;
            }
        }
        return css.length();
    }

    /** Name, Wert und "!" fuer !important. */
    private static List<String[]> declarations(String body) {
        List<String[]> list = new ArrayList<String[]>();
        for (String part : splitTop(body, ';')) {
            int colon = part.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String name = part.substring(0, colon).trim();
            name = name.startsWith("--") ? name : name.toLowerCase(Locale.ROOT);
            String value = part.substring(colon + 1).trim();
            Matcher important = IMPORTANT.matcher(value);
            boolean strong = important.find();
            if (strong) {
                value = value.substring(0, important.start()).trim();
            }
            if (!name.isEmpty() && !value.isEmpty()) {
                list.add(new String[] {name, value, strong ? "!" : ""});
            }
        }
        return list;
    }

    /** Teilt am Zeichen, aber nicht in Klammern oder Anfuehrungszeichen. */
    private static List<String> splitTop(String body, char at) {
        List<String> parts = new ArrayList<String>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (quote != 0) {
                quote = c == quote ? 0 : quote;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(' || c == '[') {
                depth++;
            } else if (c == ')' || c == ']') {
                depth = Math.max(0, depth - 1);
            } else if (c == at && depth == 0) {
                parts.add(body.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(body.substring(start));
        return parts;
    }

    /** Eine Regel: Bausteine von rechts nach links, dazwischen, wie sie verbunden sind. */
    private static final class Rule {
        final List<List<String[]>> compounds;
        final String links;
        final List<String[]> declarations;
        final int weight;

        private Rule(List<List<String[]>> compounds, String links, List<String[]> declarations, int weight) {
            this.compounds = compounds;
            this.links = links;
            this.declarations = declarations;
            this.weight = weight;
        }

        /** null, wenn etwas Unbekanntes darin steht - dann passt die Regel auf nichts. */
        static Rule of(String selector, List<String[]> declarations) {
            List<List<String[]>> compounds = new ArrayList<List<String[]>>();
            StringBuilder links = new StringBuilder();
            int weight = 0;
            int i = 0;
            int n = selector.length();
            while (i < n) {
                List<String[]> parts = new ArrayList<String[]>();
                Matcher m = PART.matcher(selector);
                while (i < n && m.find(i) && m.start() == i) {
                    String[] part = part(m);
                    if (part == null) {
                        return null;
                    }
                    parts.add(part);
                    weight += "#".equals(part[0]) ? 1000000 : "".equals(part[0]) ? 1 : "*".equals(part[0]) ? 0 : 1000;
                    i = m.end();
                }
                if (parts.isEmpty()) {
                    return null;
                }
                compounds.add(0, parts);
                int gap = i;
                char link = ' ';
                while (i < n && (Character.isWhitespace(selector.charAt(i)) || ">+~".indexOf(selector.charAt(i)) >= 0)) {
                    link = Character.isWhitespace(selector.charAt(i)) ? link : selector.charAt(i);
                    i++;
                }
                if (i < n) {
                    if (gap == i) {
                        return null;
                    }
                    links.insert(0, link);
                }
            }
            return compounds.isEmpty() ? null : new Rule(compounds, links.toString(), declarations, weight);
        }

        private static String[] part(Matcher m) {
            if (m.group(3) != null) {
                return new String[] {"*"};
            }
            if (m.group(2) != null) {
                return new String[] {m.group(1), m.group(2).replace("\\", "")};
            }
            if (m.group(4) != null) {
                String value = m.group(6);
                if (value != null && value.length() > 1 && (value.charAt(0) == '"' || value.charAt(0) == '\'')) {
                    value = value.substring(1, value.length() - 1);
                }
                return new String[] {"[", m.group(4), m.group(5), value};
            }
            String name = m.group(7).toLowerCase(Locale.ROOT);
            if (":root".equals(name) || ":first-child".equals(name) || ":last-child".equals(name)
                    || ":nth-child".equals(name) || ":not".equals(name)) {
                return new String[] {":", name, m.group(8)};
            }
            return null;
        }

        boolean matches(Element element) {
            return matches(element, 0);
        }

        private boolean matches(Element element, int index) {
            for (String[] part : compounds.get(index)) {
                if (!matches(element, part)) {
                    return false;
                }
            }
            if (index == compounds.size() - 1) {
                return true;
            }
            char link = links.charAt(index);
            boolean sideways = link == '+' || link == '~';
            for (Element e = sideways ? before(element) : above(element); e != null; e = sideways ? before(e)
                    : above(e)) {
                if (matches(e, index + 1)) {
                    return true;
                }
                if (link == '>' || link == '+') {
                    return false;
                }
            }
            return false;
        }

        private static boolean matches(Element element, String[] part) {
            switch (part[0]) {
                case "*":
                    return true;
                case "":
                    return part[1].equals(name(element));
                case "#":
                    return part[1].equals(element.getAttribute("id"));
                case ".":
                    return (" " + element.getAttribute("class").replaceAll("\\s+", " ") + " ").contains(" " + part[1]
                            + " ");
                case "[":
                    String value = element.getAttribute(part[1]);
                    if (!element.hasAttribute(part[1])) {
                        return false;
                    }
                    if (part[2] == null) {
                        return true;
                    }
                    switch (part[2]) {
                        case "=":
                            return value.equals(part[3]);
                        case "^=":
                            return value.startsWith(part[3]);
                        case "$=":
                            return value.endsWith(part[3]);
                        case "*=":
                            return value.contains(part[3]);
                        case "~=":
                            return (" " + value + " ").contains(" " + part[3] + " ");
                        default:
                            return value.equals(part[3]) || value.startsWith(part[3] + "-");
                    }
                default:
                    return pseudo(element, part[1], part[2]);
            }
        }

        private static boolean pseudo(Element element, String name, String argument) {
            if (":root".equals(name)) {
                return above(element) == null;
            }
            if (":not".equals(name)) {
                Rule inner = argument == null ? null : of(argument.trim(), Collections.<String[]>emptyList());
                return inner != null && !inner.matches(element);
            }
            if (":last-child".equals(name)) {
                Node next = element.getNextSibling();
                while (next != null && !(next instanceof Element)) {
                    next = next.getNextSibling();
                }
                return next == null;
            }
            int place = 1;
            for (Element e = before(element); e != null; e = before(e)) {
                place++;
            }
            String which = argument == null ? "1" : argument.trim().toLowerCase(Locale.ROOT);
            if (":first-child".equals(name)) {
                return place == 1;
            }
            which = "odd".equals(which) ? "2n+1" : "even".equals(which) ? "2n" : which.replaceAll("\\s+", "");
            int n = which.indexOf('n');
            try {
                if (n < 0) {
                    return place == Integer.parseInt(which);
                }
                String a = which.substring(0, n);
                int step = a.isEmpty() || "+".equals(a) ? 1 : "-".equals(a) ? -1 : Integer.parseInt(a);
                int rest = place - (n + 1 < which.length() ? Integer.parseInt(which.substring(n + 1).replace("+", "")) : 0);
                return step == 0 ? rest == 0 : rest % step == 0 && rest / step >= 0;
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }

    static String name(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
    }

    private static Element above(Element e) {
        Node parent = e.getParentNode();
        return parent instanceof Element ? (Element) parent : null;
    }

    private static Element before(Element e) {
        Node node = e.getPreviousSibling();
        while (node != null && !(node instanceof Element)) {
            node = node.getPreviousSibling();
        }
        return (Element) node;
    }

    // ------------------------------------------------------------------
    // Eigenschaften
    // ------------------------------------------------------------------

    private Map<String, String> declared(Element element) {
        Map<String, String> known = declared.get(element);
        if (known != null) {
            return known;
        }
        Map<String, String> out = new HashMap<String, String>();
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr a = (Attr) attributes.item(i);
            String name = a.getName().toLowerCase(Locale.ROOT);
            if (name.indexOf(':') < 0 && !GEOMETRY.contains(name) && !a.getValue().trim().isEmpty()) {
                put(out, name, a.getValue().trim());
            }
        }
        List<String[]> strong = new ArrayList<String[]>();
        for (Rule rule : rules) {
            if (rule.matches(element)) {
                apply(out, rule.declarations, strong);
            }
        }
        String style = element.getAttribute("style");
        if (!style.isEmpty()) {
            apply(out, declarations(COMMENT.matcher(style).replaceAll(" ")), strong);
        }
        for (String[] d : strong) {
            put(out, d[0], d[1]);
        }
        declared.put(element, out);
        return out;
    }

    private static void apply(Map<String, String> out, List<String[]> declarations, List<String[]> strong) {
        for (String[] d : declarations) {
            if (d[2].isEmpty()) {
                put(out, d[0], d[1]);
            } else {
                strong.add(d);
            }
        }
    }

    /** Farben, die keine sind, gelten als nicht angegeben - wie im Browser zaehlt dann, was vorher galt. */
    private static void put(Map<String, String> out, String name, String value) {
        if ("fill".equals(name) || "stroke".equals(name) || "color".equals(name) || "stop-color".equals(name)) {
            String v = value.toLowerCase(Locale.ROOT);
            if (!v.startsWith("url(") && !v.contains("var(") && !"none".equals(v) && !"inherit".equals(v)
                    && !"currentcolor".equals(v) && !v.startsWith("context-") && !"initial".equals(v)
                    && !"unset".equals(v) && SvgValues.color(v) == null) {
                return;
            }
        }
        out.put(name, value);
    }

    Style style(Element element, Style parent) {
        return new Style(declared(element), parent);
    }

    /** Die Eigenschaften eines Elements an der Stelle, an der es gezeichnet wird (bei use: dort, nicht in defs). */
    static final class Style {
        private final Map<String, String> own;
        final Style parent;
        private double fontSize = Double.NaN;

        private Style(Map<String, String> own, Style parent) {
            this.own = own;
            this.parent = parent;
        }

        /** Der Wert, auch ein geerbter; null, wenn nichts angegeben ist. */
        String get(String name) {
            boolean inherits = INHERITED.contains(name) || name.startsWith("--");
            String value = own.get(name);
            if (value != null && value.contains("var(")) {
                value = resolve(value, 0);
            }
            if (value != null) {
                String lower = value.toLowerCase(Locale.ROOT);
                if ("inherit".equals(lower) || "unset".equals(lower) && inherits) {
                    return parent == null ? null : parent.get(name);
                }
                return "initial".equals(lower) || "unset".equals(lower) ? null : value;
            }
            return inherits && parent != null ? parent.get(name) : null;
        }

        private String resolve(String value, int depth) {
            Matcher m = VAR.matcher(value);
            if (depth > 8 || !m.find()) {
                return value;
            }
            String found = get(m.group(1));
            String text = found != null ? found : m.group(2);
            return text == null ? null : resolve(value.substring(0, m.start()) + text.trim()
                    + value.substring(m.end()), depth + 1);
        }

        /** Nur, was am Element selbst steht (bei Massen: im CSS, nicht als Attribut). */
        String own(String name) {
            return own.get(name);
        }

        String get(String name, String otherwise) {
            String value = get(name);
            return value == null ? otherwise : value;
        }

        boolean is(String name, String value) {
            return value.equalsIgnoreCase(get(name));
        }

        double number(String name, double otherwise) {
            return SvgValues.ratio(get(name), otherwise);
        }

        double opacity(String name) {
            return SvgValues.clamp(SvgValues.ratio(get(name), 1.0));
        }

        double length(String name, double whole, double otherwise) {
            return SvgValues.length(get(name), whole, fontSize(), otherwise);
        }

        /** Farbe mit currentColor; null = keine. */
        Integer color(String name) {
            String value = get(name);
            if (value == null) {
                return null;
            }
            return "currentcolor".equalsIgnoreCase(value) ? currentColor() : SvgValues.color(value);
        }

        Integer currentColor() {
            for (Style s = this; s != null; s = s.parent) {
                String value = s.own.get("color");
                if (value != null && !"currentcolor".equalsIgnoreCase(value) && !"inherit".equalsIgnoreCase(value)) {
                    Integer color = SvgValues.color(String.valueOf(s.get("color")));
                    if (color != null) {
                        return color;
                    }
                }
            }
            return Integer.valueOf(0xFF000000);
        }

        double fontSize() {
            if (Double.isNaN(fontSize)) {
                double above = parent == null ? 16.0 : parent.fontSize();
                String value = own.get("font-size");
                fontSize = value == null ? above : size(value.contains("var(") ? get("font-size") : value, above);
                String font = own.get("font");
                if (value == null && font != null) {
                    for (String part : font.split("\\s+")) {
                        String s = part.indexOf('/') > 0 ? part.substring(0, part.indexOf('/')) : part;
                        double size = !s.isEmpty() && (Character.isDigit(s.charAt(0)) || s.charAt(0) == '.')
                                && !s.matches("\\d+") ? size(s, above) : Double.NaN;
                        if (!Double.isNaN(size)) {
                            fontSize = size;
                        }
                    }
                }
            }
            return fontSize;
        }

        private static double size(String value, double above) {
            switch (value == null ? "" : value.toLowerCase(Locale.ROOT)) {
                case "xx-small":
                    return 9.0;
                case "x-small":
                    return 10.0;
                case "small":
                    return 13.0;
                case "medium":
                case "initial":
                    return 16.0;
                case "large":
                    return 18.0;
                case "x-large":
                    return 24.0;
                case "xx-large":
                    return 32.0;
                case "smaller":
                    return above / 1.2;
                case "larger":
                    return above * 1.2;
                default:
                    return SvgValues.length(value, above, above, above);
            }
        }
    }
}
