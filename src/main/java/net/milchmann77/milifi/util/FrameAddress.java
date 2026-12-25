package net.milchmann77.milifi.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Adressen in Bilderrahmen (LittleFrames), in denen das Bild selbst steckt, statt dass sie sagen, wo es liegt:
 * <pre>
 *   data:image/png;base64,iVBORw0...      data-Adresse, wie sie jeder Base64-Umwandler ausgibt
 *   data:image/svg+xml,%3Csvg ...         dasselbe ohne Base64, auch mit rohem Text hinter dem Komma
 *   iVBORw0...                            nur das Base64 (PNG, JPEG, GIF, SVG), erkannt an seinem Anfang
 *   &lt;svg xmlns=...                       eine SVG als Text, zum Beispiel aus einem Lua-Programm
 * </pre>
 * Keine davon ist eine Adresse, die LittleFrames sonst laden koennte. Gebraucht wird das auf beiden Seiten; gezeichnet
 * wird in client/FramePictures.
 */
public final class FrameAddress {

    /**
     * So lang darf eine Adresse im Fenster eines Rahmens hoechstens werden. Der Rahmen speichert sie als einen Text im
     * NBT, und dort sind 65535 Bytes das Ende - mit einem laengeren liesse sich der Chunk nicht mehr speichern.
     */
    public static final int MAX_LENGTH = 60000;
    private static final int MAX_NBT_BYTES = 65535;

    /** So faengt Base64 von PNG, JPEG, GIF, svg-Element, XML, XML mit Kommentar oder DOCTYPE, gzip und BOM an. */
    private static final String[] STARTS = {"iVBORw0KGgo", "/9j/", "R0lGOD", "PHN2Z", "PD94bWw", "PCEtL", "PCFET0NUWVBF",
            "H4sI", "77u/P"};
    /** Kuerzer ist kein Bild. */
    private static final int SHORTEST = 24;

    private FrameAddress() {
    }

    /** Steckt das Bild in der Adresse? Sieht nur den Anfang an - gefragt wird fuer jeden Rahmen in jedem Bild. */
    public static boolean embedded(String address) {
        if (address == null || address.length() < SHORTEST || !Milchmann77ConfigHandler.frameSvg) {
            return false;
        }
        int start = start(address);
        char first = start < address.length() ? address.charAt(start) : 0;
        if (first == 'd' || first == 'D') {
            return address.regionMatches(true, start, "data:", 0, 5);
        }
        if (first == '<') {
            return address.startsWith("<svg", start) || address.startsWith("<?xml", start)
                    || address.startsWith("<!--", start) || address.startsWith("<!DOCTYPE svg", start);
        }
        for (String s : STARTS) {
            if (address.startsWith(s, start)) {
                return address.lastIndexOf(':', start + SHORTEST) < 0;
            }
        }
        return false;
    }

    /** Nur das: ist das Base64 (mit oder ohne data-Kopf)? */
    private static boolean base64(String address) {
        int start = start(address);
        char first = address.charAt(start);
        if (first == '<') {
            return false;
        }
        if (address.regionMatches(true, start, "data:", 0, 5)) {
            int comma = address.indexOf(',', start);
            return comma > 0 && address.substring(start, comma).toLowerCase(Locale.ROOT).contains(";base64");
        }
        return true;
    }

    /**
     * Fuer LittleFrames.canUse: Warnt das Fenster vor einer Adresse, die nicht auf der Liste erlaubter Seiten steht?
     * Vor einem Bild, das niemand laedt, nicht; ist die Liste eingeschaltet, gilt sie aber auch dafuer.
     */
    public static boolean warn(boolean warn, String address) {
        return warn && !embedded(address);
    }

    /** Fuer LittleFrames.getUrl: Diese Adresse bleibt, wie sie ist - $(name) kommt in Base64 nicht vor. */
    public static boolean fixed(String address) {
        return embedded(address) && base64(address);
    }

    /** Passt der Text in ein NBT-Feld? */
    public static boolean fits(String text) {
        if (text.length() <= MAX_NBT_BYTES / 3) {
            return true;
        }
        int bytes = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            bytes += c >= 1 && c <= 0x7F ? 1 : c <= 0x7FF ? 2 : 3;
        }
        return bytes <= MAX_NBT_BYTES;
    }

    /** Fuer Meldungen und Thread-Namen: der Anfang, wenn die Adresse lang ist. */
    public static String brief(String address) {
        return address == null || address.length() <= 200 ? address
                : address.substring(0, 60) + "... (" + address.length() + " Zeichen)";
    }

    // ------------------------------------------------------------------
    // Auspacken
    // ------------------------------------------------------------------

    /** Die Bilddatei aus einer Adresse, fuer die {@link #embedded} gilt. */
    public static byte[] decode(String address) throws IOException {
        String text = address.trim();
        if (text.startsWith("<")) {
            return undeclared(utf8(text));
        }
        if (!text.regionMatches(true, 0, "data:", 0, 5)) {
            return base64Bytes(text);
        }
        int comma = text.indexOf(',');
        if (comma < 0) {
            throw new IOException("In der data-Adresse fehlt das Komma vor den Daten");
        }
        String body = text.substring(comma + 1);
        if (base64(text)) {
            return base64Bytes(body.indexOf('%') < 0 ? body : new String(percent(body), StandardCharsets.UTF_8));
        }
        return undeclared(percent(body.trim()));
    }

    private static byte[] base64Bytes(String text) throws IOException {
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '-' || c == '_') {
                clean.append(c == '-' ? '+' : '/');     // die Fassung fuer Internetadressen
            } else if (c != '=' && !Character.isWhitespace(c)) {
                clean.append(c);
            }
        }
        try {
            return Base64.getDecoder().decode(clean.toString());
        } catch (IllegalArgumentException e) {
            throw new IOException("Kein gueltiges Base64: " + e.getMessage());
        }
    }

    /** %3C wird &lt;; ein % ohne zwei Hex-Ziffern (width="100%") bleibt stehen. */
    private static byte[] percent(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length());
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int high = c == '%' && i + 2 < text.length() ? Character.digit(text.charAt(i + 1), 16) : -1;
            int low = high >= 0 ? Character.digit(text.charAt(i + 2), 16) : -1;
            if (low < 0) {
                run.append(c);
                continue;
            }
            flush(out, run);
            out.write(high << 4 | low);
            i += 2;
        }
        flush(out, run);
        return out.toByteArray();
    }

    private static void flush(ByteArrayOutputStream out, StringBuilder run) {
        byte[] bytes = utf8(run.toString());
        out.write(bytes, 0, bytes.length);
        run.setLength(0);
    }

    /**
     * Ohne die XML-Zeile am Anfang: Die Kodierung darin meint die Datei, aus der der Text einmal kam - hier ist es
     * immer UTF-8.
     */
    private static byte[] undeclared(byte[] file) {
        if (file.length < 5 || file[0] != '<' || file[1] != '?' || file[2] != 'x' || file[3] != 'm' || file[4] != 'l') {
            return file;
        }
        for (int i = 5; i + 1 < file.length; i++) {
            if (file[i] == '?' && file[i + 1] == '>') {
                return Arrays.copyOfRange(file, i + 2, file.length);
            }
        }
        return file;
    }

    /**
     * Texte aus ComputerCraft sind Bytes, eines je Zeichen: Steht darin schon UTF-8, sind das die Bytes - sonst wuerde
     * aus jedem Umlaut zweimal UTF-8.
     */
    private static byte[] utf8(String text) {
        boolean bytes = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c > 0xFF) {
                return text.getBytes(StandardCharsets.UTF_8);
            }
            bytes |= c > 0x7F;
        }
        if (bytes) {
            byte[] raw = text.getBytes(StandardCharsets.ISO_8859_1);
            try {
                CharBuffer read = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw));
                if (read.length() < text.length()) {
                    return raw;
                }
            } catch (CharacterCodingException e) {
                // gewoehnlicher Text mit Umlauten
            }
        }
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static int start(String address) {
        int i = 0;
        while (i < address.length() && address.charAt(i) <= ' ') {
            i++;
        }
        return i;
    }
}
