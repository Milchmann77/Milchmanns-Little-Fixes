package net.milchmann77.milifi.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import org.apache.logging.log4j.Logger;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.audio.MusicFormat;

/**
 * Eigene Musikstuecke zum Herunterladen statt in der Jar: Die Liste steht in
 * der Config (biomeMusicDownloads), je Zeile MUSIK=NAME=LINK, etwa
 *
 *   forest=forest1=https://www.dropbox.com/scl/fi/.../forest1.ogg?rlkey=...&dl=0
 *
 * MUSIK ist die Musik der Biom-Regeln (forest heisst milifi:music.forest), NAME
 * der Dateiname ohne Endung. Jedes Stueck wird einmal heruntergeladen und liegt
 * dann in milifi/music/ im Spielordner; was schon da ist, wird nicht wieder
 * geladen. Ohne LINK zaehlt nur, was jemand selbst dorthin gelegt hat.
 *
 * Erlaubt sind Ogg Vorbis, MP3 (auch MP2, MP1) und WAV - erkannt am Inhalt, nie
 * an der Endung oder am Link (audio/MusicFormat). Das Stueck liegt dann als
 * NAME.ogg, NAME.mp3 (.mp2, .mp1) oder NAME.wav da. Eine Fehlerseite oder ein
 * Format, das nicht spielt, landet so nie als Musik auf der Platte.
 *
 * Teilen-Links von Dropbox zeigen eine Seite statt der Datei - mit dl=1 kommt
 * die Datei (direct).
 *
 * Wie die Stuecke ins Spiel kommen, steht in client/MusicPack.
 */
public final class MusicDownloads {

    /** Mehr nimmt milifi je Stueck nicht an. */
    static final long MAX_BYTES = 256L * 1024L * 1024L;
    static final int CONNECT_TIMEOUT = 15000;
    static final int READ_TIMEOUT = 60000;
    static final int MAX_REDIRECTS = 8;

    private static final Pattern MUSIC = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]+");

    private MusicDownloads() {
    }

    /** Ein Stueck: fuer welche Musik, unter welchem Namen, woher (null: nur von Hand hingelegt). */
    public static final class Piece {
        public final String music;
        public final String name;
        @Nullable
        public final String url;

        Piece(String music, String name, @Nullable String url) {
            this.music = music;
            this.name = name;
            this.url = url;
        }

        /** Das Ereignis in sounds.json, zu dem es gehoert. */
        public String event() {
            return "music." + music;
        }

        /**
         * So steht es in sounds.json - Minecraft sucht dazu assets/milifi/sounds/music/NAME.ogg,
         * auch wenn die Datei eine MP3 oder WAV ist (client/MusicPack, client/MusicCodec).
         */
        public String resource() {
            return Milchmann77Constants.MODID + ":music/" + name;
        }

        /**
         * Die Datei des Stuecks: NAME.ogg, .mp3, .wav, .mp2 oder .mp1 - die erste
         * davon, die da ist. null, wenn noch keine da ist.
         */
        @Nullable
        public File file(File dir) {
            for (String ending : MusicFormat.ENDINGS) {
                File file = new File(dir, name + ending);
                if (file.isFile()) {
                    return file;
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Die Liste aus der Config
    // ------------------------------------------------------------------

    /**
     * Liest die Zeilen. Leere und mit # davor zaehlen nicht; was sich nicht
     * lesen laesst, faellt weg und steht danach in problems.
     */
    public static List<Piece> parse(@Nullable String[] lines, List<String> problems) {
        List<Piece> pieces = new ArrayList<Piece>();
        Set<String> names = new HashSet<String>();
        if (lines == null) {
            return pieces;
        }
        for (String raw : lines) {
            if (raw == null) {
                continue;
            }
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("=", 3);
            if (parts.length < 2) {
                problems.add("\"" + line + "\": erwartet MUSIK=NAME=LINK");
                continue;
            }
            String music = parts[0].trim().toLowerCase(Locale.ROOT);
            String name = parts[1].trim().toLowerCase(Locale.ROOT);
            for (String ending : MusicFormat.ENDINGS) {
                if (name.endsWith(ending)) {
                    name = name.substring(0, name.length() - ending.length());
                    break;
                }
            }
            String url = parts.length > 2 ? parts[2].trim() : "";
            if (!MUSIC.matcher(music).matches()) {
                problems.add("\"" + line + "\": \"" + parts[0].trim() + "\" ist kein Musikname (forest, snow ...)");
                continue;
            }
            if (!NAME.matcher(name).matches()) {
                problems.add("\"" + line + "\": \"" + parts[1].trim() + "\" ist kein Dateiname (a-z, 0-9, - _ .)");
                continue;
            }
            String lower = url.toLowerCase(Locale.ROOT);
            if (!url.isEmpty() && !lower.startsWith("https://") && !lower.startsWith("http://")) {
                problems.add("\"" + line + "\": der Link muss mit https:// anfangen");
                continue;
            }
            if (!names.add(name)) {
                problems.add("\"" + line + "\": " + name + " steht schon weiter oben");
                continue;
            }
            pieces.add(new Piece(music, name, url.isEmpty() ? null : url));
        }
        return pieces;
    }

    /**
     * Ein Link, der die Datei selbst liefert: Bei Dropbox wird aus dl=0 dl=1
     * (oder es kommt dazu); raw=1 bleibt. Alles andere bleibt, wie es ist.
     */
    public static String direct(String url) {
        String host;
        try {
            host = new URL(url).getHost().toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            return url;
        }
        if (!host.equals("dropbox.com") && !host.endsWith(".dropbox.com")) {
            return url;
        }
        int hashAt = url.indexOf('#');
        String fragment = hashAt >= 0 ? url.substring(hashAt) : "";
        String rest = hashAt >= 0 ? url.substring(0, hashAt) : url;
        int queryAt = rest.indexOf('?');
        String base = queryAt >= 0 ? rest.substring(0, queryAt) : rest;
        List<String> params = new ArrayList<String>();
        boolean direct = false;
        if (queryAt >= 0) {
            for (String param : rest.substring(queryAt + 1).split("&")) {
                if (param.isEmpty()) {
                    continue;
                }
                if (param.startsWith("dl=") || param.equals("dl")) {
                    param = "dl=1";
                    direct = true;
                } else if (param.startsWith("raw=1")) {
                    direct = true;
                }
                params.add(param);
            }
        }
        if (!direct) {
            params.add("dl=1");
        }
        return base + "?" + String.join("&", params) + fragment;
    }

    // ------------------------------------------------------------------
    // Herunterladen
    // ------------------------------------------------------------------

    /**
     * Laedt ein Stueck nach dir. Erst in NAME.part, und nur wenn es ein Format
     * ist, das milifi spielt, wird es NAME mit der Endung dieses Formats.
     * Weiterleitungen werden verfolgt, auch von http nach https.
     *
     * @return die fertige Datei
     * @throws IOException mit einer Erklaerung, warum es nicht ging
     */
    public static File download(String url, File dir, String name) throws IOException {
        File part = new File(dir, name + ".part");
        URL current = new URL(direct(url));
        HttpURLConnection connection;
        for (int hop = 0; ; hop++) {
            connection = (HttpURLConnection) current.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setRequestProperty("User-Agent", "milifi/" + Milchmann77Constants.VERSION + " (Minecraft mod)");
            int code = connection.getResponseCode();
            if (code >= 300 && code < 400 && code != HttpURLConnection.HTTP_NOT_MODIFIED) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) {
                    throw new IOException("Weiterleitung ohne Ziel (HTTP " + code + ")");
                }
                if (hop >= MAX_REDIRECTS) {
                    throw new IOException("zu viele Weiterleitungen");
                }
                current = new URL(current, location);
                continue;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect();
                throw new IOException("HTTP " + code);
            }
            break;
        }
        try {
            long length = connection.getContentLengthLong();
            if (length > MAX_BYTES) {
                throw new IOException("zu gross (" + length / (1024 * 1024) + " MB)");
            }
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("Ordner " + dir + " laesst sich nicht anlegen");
            }
            InputStream in = connection.getInputStream();
            try {
                OutputStream out = new FileOutputStream(part);
                try {
                    byte[] buffer = new byte[65536];
                    long total = 0;
                    for (int n; (n = in.read(buffer)) > 0;) {
                        total += n;
                        if (total > MAX_BYTES) {
                            throw new IOException("zu gross (ueber " + MAX_BYTES / (1024 * 1024) + " MB)");
                        }
                        out.write(buffer, 0, n);
                    }
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
            MusicFormat format;
            try {
                format = MusicFormat.check(part);
            } catch (IOException e) {
                throw new IOException(e.getMessage() + " [" + connection.getContentType() + "]");
            }
            File file = new File(dir, name + format.ending);
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return file;
        } finally {
            connection.disconnect();
            if (part.exists()) {
                part.delete();
            }
        }
    }

    /**
     * Laedt alles, was noch fehlt, der Reihe nach. Gibt zurueck, wie viele
     * Stuecke neu dazugekommen sind.
     */
    public static int downloadAll(List<Piece> pieces, File dir, Logger log) {
        int fresh = 0;
        for (Piece piece : pieces) {
            if (piece.file(dir) != null) {
                continue;
            }
            if (piece.url == null) {
                log.warn("Biommusik: {} hat keinen Link und liegt nicht in {}", piece.name, dir);
                continue;
            }
            log.info("Biommusik: lade {} herunter ...", piece.name);
            try {
                File file = download(piece.url, dir, piece.name);
                fresh++;
                log.info("Biommusik: {} ist da ({}, {} MB).", piece.name, file.getName(), String.format(Locale.ROOT, "%.1f", file.length() / 1048576.0));
            } catch (IOException | RuntimeException e) {
                log.warn("Biommusik: {} liess sich nicht herunterladen: {}", piece.name, e.toString());
            }
        }
        return fresh;
    }

    // ------------------------------------------------------------------
    // Was da ist
    // ------------------------------------------------------------------

    /** Die Stuecke, deren Datei schon da ist - je Musik, in der Reihenfolge der Config. */
    public static Map<String, List<Piece>> present(List<Piece> pieces, File dir) {
        Map<String, List<Piece>> present = new LinkedHashMap<String, List<Piece>>();
        for (Piece piece : pieces) {
            if (piece.file(dir) != null) {
                List<Piece> list = present.get(piece.music);
                if (list == null) {
                    list = new ArrayList<Piece>();
                    present.put(piece.music, list);
                }
                list.add(piece);
            }
        }
        return present;
    }

    /**
     * Die sounds.json dazu: Jede Musik mit eigenen Stuecken bekommt genau diese -
     * "replace" verdraengt, was milifis Jar dort an Vanilla-Musik eintraegt.
     */
    public static String soundsJson(Map<String, List<Piece>> present) {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, List<Piece>> entry : present.entrySet()) {
            JsonObject event = new JsonObject();
            event.addProperty("category", "music");
            event.addProperty("replace", true);
            JsonArray sounds = new JsonArray();
            for (Piece piece : entry.getValue()) {
                JsonObject sound = new JsonObject();
                sound.addProperty("name", piece.resource());
                sound.addProperty("stream", true);
                sounds.add(sound);
            }
            event.add("sounds", sounds);
            root.add("music." + entry.getKey(), event);
        }
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }
}
