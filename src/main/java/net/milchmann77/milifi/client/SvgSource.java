package net.milchmann77.milifi.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Bereitet eine SVG fuer svgSalamander vor: entpackt gzip, prueft das XML (mit Zeile und Spalte im Fehler) und setzt
 * CSS aus style-Elementen in die Elemente ein - svgSalamander kennt kein CSS, Illustrator und viele andere schreiben
 * die Farben aber genau so.
 * <p>
 * CSS: Selektoren aus Typ, Klassen und id (rect, .cls-1, #a, rect.cls-1, *), auch mehrere durch Kommas; die Reihenfolge
 * wie im Browser (id vor Klasse vor Typ, sonst die spaetere Regel; style am Element vor dem Stylesheet, !important
 * davor). Kombinatoren (g rect, g > rect), Pseudoklassen und @media werden uebergangen.
 * <p>
 * Das XML laedt nichts nach: keine DTD, keine externen Entities.
 */
@SideOnly(Side.CLIENT)
final class SvgSource {

    /** So gross darf eine SVG (auch entpackt) hoechstens sein. */
    static final int MAX_BYTES = 16 << 20;

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/|<!--|-->", Pattern.DOTALL);
    private static final Pattern COMPOUND = Pattern.compile(
            "(\\*|[A-Za-z_][\\w\\-]*)?((?:[.#][\\w\\-\\u0080-\\uFFFF]+)*)");
    private static final Pattern PART = Pattern.compile("([.#])([\\w\\-\\u0080-\\uFFFF]+)");
    private static final Pattern IMPORTANT = Pattern.compile("!\\s*important\\s*$", Pattern.CASE_INSENSITIVE);

    /** Fehler werfen statt auf die Konsole schreiben; Warnungen uebergehen. */
    private static final ErrorHandler QUIET = new ErrorHandler() {
        @Override
        public void warning(SAXParseException e) {
        }

        @Override
        public void error(SAXParseException e) {
        }

        @Override
        public void fatalError(SAXParseException e) throws SAXException {
            throw e;
        }
    };

    private static DocumentBuilderFactory factory;

    private SvgSource() {
    }

    /** Die SVG, bereit fuer svgSalamander; wirft mit lesbarer Meldung, wenn es kein gueltiges XML ist. */
    static byte[] prepare(byte[] svg) throws IOException {
        byte[] xml = gunzip(svg);
        Document document = parse(xml);
        List<Element> styles = new ArrayList<>();
        NodeList all = document.getElementsByTagNameNS("*", "*");
        StringBuilder css = new StringBuilder();
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            if ("style".equals(name(element))) {
                styles.add(element);
                css.append(element.getTextContent()).append('\n');
            }
        }
        if (styles.isEmpty()) {
            return xml;
        }
        List<Rule> rules = rules(css.toString());
        for (Element style : styles) {
            style.getParentNode().removeChild(style);
        }
        if (!rules.isEmpty()) {
            apply(document, rules);
        }
        return write(document);
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        if (data.length > MAX_BYTES) {
            throw new IOException("Datei zu gross (" + data.length / 1024 + " KB)");
        }
        if (data.length < 2 || (data[0] & 0xFF) != 0x1F || (data[1] & 0xFF) != 0x8B) {
            return data;
        }
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_BYTES) {
                    throw new IOException("entpackt zu gross");
                }
            }
            return out.toByteArray();
        }
    }

    private static Document parse(byte[] xml) throws IOException {
        DocumentBuilder builder;
        synchronized (SvgSource.class) {
            if (factory == null) {
                factory = factory();
            }
            try {
                builder = factory.newDocumentBuilder();
            } catch (ParserConfigurationException e) {
                throw new IOException("kein XML-Leser: " + e.getMessage(), e);
            }
        }
        // DTDs und externe Entities: leer statt geladen
        builder.setEntityResolver((publicId, systemId) -> new InputSource(new ByteArrayInputStream(new byte[0])));
        builder.setErrorHandler(QUIET);
        try {
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (SAXParseException e) {
            throw new IOException("kein gueltiges XML in Zeile " + e.getLineNumber() + ", Spalte " + e.getColumnNumber()
                    + ": " + e.getMessage());
        } catch (SAXException e) {
            throw new IOException("kein gueltiges XML: " + e.getMessage());
        }
    }

    private static DocumentBuilderFactory factory() {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setValidating(false);
        f.setXIncludeAware(false);
        feature(f, XMLConstants.FEATURE_SECURE_PROCESSING, true);
        feature(f, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        feature(f, "http://xml.org/sax/features/external-general-entities", false);
        feature(f, "http://xml.org/sax/features/external-parameter-entities", false);
        return f;
    }

    private static void feature(DocumentBuilderFactory f, String name, boolean value) {
        try {
            f.setFeature(name, value);
        } catch (ParserConfigurationException e) {
            // anderer XML-Leser: der EntityResolver oben haelt trotzdem alles fern
        }
    }

    private static byte[] write(Document document) throws IOException {
        try {
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException e) {
            throw new IOException("SVG nach dem CSS nicht schreibbar: " + e.getMessage(), e);
        }
    }

    private static String name(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
    }

    /** Regeln aus dem CSS, nach Gewicht sortiert (spaetere gewinnen). */
    static List<Rule> rules(String text) {
        String css = COMMENT.matcher(text).replaceAll(" ");
        List<Rule> rules = new ArrayList<>();
        int i = 0;
        int n = css.length();
        while (i < n) {
            while (i < n && (Character.isWhitespace(css.charAt(i)) || css.charAt(i) == ';' || css.charAt(i) == '}')) {
                i++;
            }
            if (i >= n) {
                break;
            }
            int open = css.indexOf('{', i);
            if (css.charAt(i) == '@') {
                int semi = css.indexOf(';', i);
                if (semi >= 0 && (open < 0 || semi < open)) {
                    i = semi + 1;
                } else {
                    i = open < 0 ? n : close(css, open) + 1;
                }
                continue;
            }
            if (open < 0) {
                break;
            }
            int end = close(css, open);
            String prelude = css.substring(i, open).trim();
            List<String[]> declarations = declarations(css.substring(open + 1, Math.min(end, n)));
            i = end + 1;
            if (declarations.isEmpty()) {
                continue;
            }
            for (String selector : prelude.split(",")) {
                Rule rule = Rule.of(selector.trim(), declarations, rules.size());
                if (rule != null) {
                    rules.add(rule);
                }
            }
        }
        Collections.sort(rules, Comparator.comparingInt((Rule r) -> r.weight).thenComparingInt(r -> r.order));
        return rules;
    }

    /** Index der schliessenden Klammer zu der bei {@code open}, verschachtelt; Ende des Textes, wenn sie fehlt. */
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
    static List<String[]> declarations(String body) {
        List<String[]> list = new ArrayList<>();
        for (String part : split(body)) {
            int colon = part.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String name = part.substring(0, colon).trim().toLowerCase(Locale.ROOT);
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

    /** Teilt an Semikolons, aber nicht in Klammern oder Anfuehrungszeichen. */
    private static List<String> split(String body) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth = Math.max(0, depth - 1);
            } else if (c == ';' && depth == 0) {
                parts.add(body.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(body.substring(start));
        return parts;
    }

    private static void apply(Document document, List<Rule> rules) {
        NodeList all = document.getElementsByTagNameNS("*", "*");
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            String type = name(element);
            String id = element.getAttribute("id");
            Set<String> classes = new HashSet<>(Arrays.asList(element.getAttribute("class").trim().split("\\s+")));
            StringBuilder normal = new StringBuilder();
            StringBuilder strong = new StringBuilder();
            for (Rule rule : rules) {
                if (rule.matches(type, id, classes)) {
                    for (String[] d : rule.declarations) {
                        (d[2].isEmpty() ? normal : strong).append(d[0]).append(':').append(d[1]).append(';');
                    }
                }
            }
            if (normal.length() == 0 && strong.length() == 0) {
                continue;
            }
            // spaeter gewinnt: Stylesheet, dann style am Element, dann !important
            String inline = element.getAttribute("style").trim();
            element.setAttribute("style", normal + inline + (inline.isEmpty() || inline.endsWith(";") ? "" : ";")
                    + strong);
        }
    }

    /** Eine Regel mit einem einfachen Selektor (Typ, Klassen, id). */
    static final class Rule {
        final String type;
        final String id;
        final List<String> classes;
        final List<String[]> declarations;
        final int weight;
        final int order;

        private Rule(String type, String id, List<String> classes, List<String[]> declarations, int order) {
            this.type = type;
            this.id = id;
            this.classes = classes;
            this.declarations = declarations;
            this.weight = (id != null ? 10000 : 0) + classes.size() * 100 + (type != null ? 1 : 0);
            this.order = order;
        }

        /** {@code null} fuer Selektoren, die milifi nicht kennt (Kombinatoren, Pseudoklassen, Attribute). */
        static Rule of(String selector, List<String[]> declarations, int order) {
            if (selector.isEmpty()) {
                return null;
            }
            Matcher m = COMPOUND.matcher(selector);
            if (!m.matches()) {
                return null;
            }
            String type = m.group(1) == null || m.group(1).equals("*") ? null : m.group(1);
            String id = null;
            List<String> classes = new ArrayList<>();
            Matcher part = PART.matcher(m.group(2));
            while (part.find()) {
                if (part.group(1).equals("#")) {
                    if (id != null && !id.equals(part.group(2))) {
                        return null;
                    }
                    id = part.group(2);
                } else {
                    classes.add(part.group(2));
                }
            }
            return new Rule(type, id, classes, declarations, order);
        }

        boolean matches(String elementType, String elementId, Set<String> elementClasses) {
            return (type == null || type.equals(elementType)) && (id == null || id.equals(elementId))
                    && elementClasses.containsAll(classes);
        }
    }
}
