package net.milchmann77.milifi.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Liest SVG-Dateien: entpackt gzip (.svgz) und prueft das XML, mit Zeile und Spalte im Fehler. Das XML laedt nichts nach:
 * keine DTD, keine externen Entities.
 */
@SideOnly(Side.CLIENT)
final class SvgSource {

    /** So gross darf eine SVG (auch entpackt) hoechstens sein. */
    static final int MAX_BYTES = 16 << 20;

    /** So weit wird nach dem ersten Element gesucht (Illustrator schreibt lange Kommentare davor). */
    private static final int HEAD = 1 << 16;
    /** Name des Elements ohne Kuerzel des Namensraums. */
    private static final Pattern ELEMENT = Pattern.compile("<(?:[\\w.\\-]+:)?([\\w.\\-]+)(?=[\\s/>])");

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

    /** Die SVG als Baum; wirft mit lesbarer Meldung, wenn es kein gueltiges XML ist. */
    static Document read(byte[] svg) throws IOException {
        return parse(gunzip(svg));
    }

    /**
     * Ist das eine SVG, auch gepackt? Entscheidend ist das erste Element: HTML-Seiten und anderes XML sind keine. Fuer
     * alles, was schon am ersten Byte als etwas anderes zu erkennen ist, kostet die Frage nichts.
     */
    static boolean isSvg(byte[] data) {
        if (data.length < 5) {
            return false;
        }
        int first = data[0] & 0xFF;
        int second = data[1] & 0xFF;
        byte[] head = data;
        if (first == 0x1F && second == 0x8B) {
            head = new byte[HEAD];
            int have = 0;
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
                int read;
                while (have < HEAD && (read = in.read(head, have, HEAD - have)) > 0) {
                    have += read;
                }
            } catch (IOException e) {
                return false;
            }
            head = Arrays.copyOf(head, have);
        } else if (first != '<' && first > ' ' && first != 0xEF && !(first == 0xFE && second == 0xFF)
                && !(first == 0xFF && second == 0xFE)) {
            return false;
        }
        boolean wide = head.length > 1 && (head[0] == (byte) 0xFE && head[1] == (byte) 0xFF
                || head[0] == (byte) 0xFF && head[1] == (byte) 0xFE);
        String text = new String(head, 0, Math.min(head.length, HEAD), wide ? StandardCharsets.UTF_16
                : StandardCharsets.ISO_8859_1);
        int i = text.startsWith("\u00EF\u00BB\u00BF") ? 3 : 0;
        while (true) {
            while (i < text.length() && text.charAt(i) <= ' ') {
                i++;
            }
            int end;
            if (text.startsWith("<?", i)) {
                end = text.indexOf("?>", i) + 1;
            } else if (text.startsWith("<!--", i)) {
                end = text.indexOf("-->", i) + 2;
            } else if (text.startsWith("<!", i)) {
                end = text.indexOf('>', i);
                int inner = text.indexOf('[', i);
                if (inner >= 0 && inner < end) {
                    end = text.indexOf('>', Math.max(inner, text.indexOf(']', inner)));
                }
            } else {
                break;
            }
            if (end <= i) {
                return false;
            }
            i = end + 1;
        }
        Matcher element = ELEMENT.matcher(text).region(i, text.length());
        return element.lookingAt() && "svg".equals(element.group(1));
    }

    /** Beginnt mit dem Kennzeichen von gzip (.svgz). */
    static boolean isPacked(byte[] data) {
        return data.length > 2 && (data[0] & 0xFF) == 0x1F && (data[1] & 0xFF) == 0x8B;
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        if (data.length > MAX_BYTES) {
            throw new IOException("Datei zu gross (" + data.length / 1024 + " KB)");
        }
        if (!isPacked(data)) {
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
}
