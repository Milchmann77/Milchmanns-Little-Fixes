package net.milchmann77.milifi.client;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.common.io.ByteStreams;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die WebMap von JourneyMap weiter herauszoomen lassen.
 *
 * Die Weboberflaeche hoert bei Zoomstufe -2 auf (4 Bloecke pro Pixel). Die
 * Grenze steht in ihren Dateien (index.html und bundled/bundle.js), nicht im
 * Java-Code. JourneyMap kann diese Dateien aus einem eigenen Ordner laden, wenn
 * die Java-Einstellung journeymap.webmap.assets_root gesetzt ist.
 *
 * Also: Dateien aus der Jar von JourneyMap nach .minecraft/milifi/journeymap-web
 * kopieren, die Grenze auf den Wert aus der Config setzen und die Einstellung
 * setzen - vor dem Start der WebMap (JourneyMap startet sie in postInit, das
 * hier laeuft in preInit). Kopiert wird nur, wenn sich Jar oder Wert geaendert
 * haben. Findet sich die Grenze nicht (andere Version von JourneyMap), bleibt
 * alles, wie JourneyMap es mitbringt.
 *
 * Jede Stufe weiter heisst viermal so viele Kacheln; der Browser zoomt dafuer
 * die Kacheln der Stufe 0 klein.
 */
@SideOnly(Side.CLIENT)
public final class JourneyMapWebZoom {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String PROPERTY = "journeymap.webmap.assets_root";
    private static final String PREFIX = "assets/journeymap/web/";
    private static final String HTML = "index.html";
    private static final String SCRIPT = "bundled/bundle.js";
    private static final String STAMP = "milifi-stand.txt";
    /** Hochzaehlen, wenn sich hier etwas an der Art der Aenderung tut. */
    private static final int PATCH = 1;

    private JourneyMapWebZoom() {
    }

    public static void prepare() {
        int zoom = Milchmann77ConfigHandler.journeyMapWebMinZoom;
        if (zoom >= -2) {
            return;
        }
        if (System.getProperty(PROPERTY) != null) {
            LOG.info("JourneyMap-WebMap: {} ist schon gesetzt ({}) - milifi laesst die Dateien, wie sie sind",
                    PROPERTY, System.getProperty(PROPERTY));
            return;
        }
        ModContainer journeymap = Loader.instance().getIndexedModList().get("journeymap");
        File jar = journeymap == null ? null : journeymap.getSource();
        if (jar == null || !jar.isFile()) {
            return;
        }
        File dir = new File(new File(Minecraft.getMinecraft().mcDataDir, "milifi"), "journeymap-web");
        String stamp = jar.getName() + "|" + jar.length() + "|" + jar.lastModified() + "|" + zoom + "|" + PATCH;
        File stampFile = new File(dir, STAMP);
        try {
            if (!stamp.equals(readStamp(stampFile))) {
                if (!extract(jar, dir, zoom)) {
                    return;
                }
                Files.write(stampFile.toPath(), stamp.getBytes(StandardCharsets.UTF_8));
            }
            System.setProperty(PROPERTY, dir.getAbsolutePath());
            LOG.info("JourneyMap-WebMap: zoomt bis Stufe {} heraus (Dateien in {})", zoom, dir);
        } catch (IOException e) {
            LOG.warn("JourneyMap-WebMap: Dateien liessen sich nicht vorbereiten - Zoom bleibt bei -2", e);
        }
    }

    private static String readStamp(File file) {
        try {
            return file.isFile() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Kopiert die Webdateien; false (und nichts kopiert), wenn sich die Grenze nicht findet. */
    private static boolean extract(File jar, File dir, int zoom) throws IOException {
        try (ZipFile zip = new ZipFile(jar)) {
            byte[] html = read(zip, PREFIX + HTML);
            byte[] script = read(zip, PREFIX + SCRIPT);
            byte[] newHtml = html == null ? null
                    : replaceOnce(html, ":min-zoom=\"-2\"", ":min-zoom=\"" + zoom + "\"");
            byte[] newScript = script == null ? null
                    : replaceOnce(script, "options.minZoom = -2;", "options.minZoom = " + zoom + ";");
            if (newHtml == null || newScript == null) {
                LOG.warn("JourneyMap-WebMap: Zoomgrenze nicht gefunden (andere Version von JourneyMap?) - bleibt bei -2");
                return false;
            }
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(PREFIX) || name.contains("..")) {
                    continue;
                }
                String relative = name.substring(PREFIX.length());
                File out = new File(dir, relative);
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Ordner laesst sich nicht anlegen: " + parent);
                }
                byte[] content = relative.equals(HTML) ? newHtml
                        : relative.equals(SCRIPT) ? newScript : read(zip, name);
                Files.write(out.toPath(), content);
            }
        }
        return true;
    }

    private static byte[] read(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            return null;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return ByteStreams.toByteArray(in);
        }
    }

    /** Ersetzt den Text, wenn er genau einmal vorkommt (Bytes, damit sonst nichts an der Datei anders wird). */
    private static byte[] replaceOnce(byte[] data, String from, String to) {
        byte[] a = from.getBytes(StandardCharsets.US_ASCII);
        byte[] b = to.getBytes(StandardCharsets.US_ASCII);
        int at = indexOf(data, a, 0);
        if (at < 0 || indexOf(data, a, at + 1) >= 0) {
            return null;
        }
        byte[] out = new byte[data.length - a.length + b.length];
        System.arraycopy(data, 0, out, 0, at);
        System.arraycopy(b, 0, out, at, b.length);
        System.arraycopy(data, at + a.length, out, at + b.length, data.length - at - a.length);
        return out;
    }

    private static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = from; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
