package net.milchmann77.milifi.client;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Ein Ladebalken im Ladebildschirm von Forge, der nach der Zeit geht.
 *
 * Milifi misst bei jedem Start, wie lange es vom Start von Java bis zum ersten
 * Bild des Hauptmenues dauert, und haengt die Zeit als Zeile an
 * config/milifi-ladezeiten.txt an (MenuListener). Beim naechsten Start zeigt
 * der Balken, wie viel vom Durchschnitt aller bisherigen Starts schon vergangen
 * ist - er steigt gleichmaessig und bleibt bei 100 %, wenn es laenger dauert.
 * Beim allerersten Start gibt es noch keinen Durchschnitt: dann steht nur die
 * laufende Zeit da. Rein zur Zierde; mit jeder Messung wird er etwas genauer.
 *
 * Forges Ladebildschirm laeuft in einem eigenen Thread mit eigenem OpenGL und
 * laesst sich nicht erweitern. core/SplashTransformer haengt deshalb einen
 * Aufruf von render() in seine Zeichenschleife, kurz bevor das Bild auf den
 * Schirm kommt. Das geschieht, bevor die Mods geladen sind - also liest diese
 * Klasse ihre Einstellung selbst aus der Config-Datei, die Sprache aus
 * options.txt und Farben und Schrift aus Forges SplashProgress (Reflection).
 * Geht dabei etwas schief, schaltet sich der Balken ab; der Ladebildschirm
 * laeuft weiter wie immer.
 */
public final class SplashLoadTime {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String FILE = "milifi-ladezeiten.txt";
    /** So heisst die Einstellung in Milchmann77ConfigHandler (splashLoadTimeBar). */
    private static final String CONFIG_NAME = "Loading screen: show load time bar?";
    private static final String SPLASH = "net.minecraftforge.fml.client.SplashProgress";

    // Wie Forges Balken: 400 x 20, Schrift doppelt so gross.
    private static final int BAR_WIDTH = 400;
    private static final int BAR_HEIGHT = 20;
    /** Oberkante unter der Speicheranzeige (die reicht bis 60). */
    private static final float TOP = 75.0F;

    private static boolean ready;
    private static volatile boolean disabled;
    private static boolean german;
    /** Durchschnitt der bisherigen Starts in Millisekunden, 0 = noch keiner. */
    private static long average;
    private static FontRenderer font;
    private static int fontColor;
    private static int barBorderColor = 0xC0C0C0;
    private static int barColor = 0xCB3D35;
    private static int barBackgroundColor = 0xFFFFFF;

    private static boolean recorded;

    private SplashLoadTime() {
    }

    // ------------------------------------------------------------------
    // Ladebildschirm (Thread von Forge)
    // ------------------------------------------------------------------

    /** Jedes Bild des Ladebildschirms. Darf nie werfen. */
    public static void render() {
        if (disabled) {
            return;
        }
        try {
            if (!ready) {
                prepare();
                if (disabled) {
                    return;
                }
            }
            if (font == null) {
                font = splashFont();
                if (font == null) {
                    return;
                }
            }
            draw(System.currentTimeMillis() - startTime());
        } catch (Throwable t) {
            disabled = true;
            LOG.warn("Ladezeit-Balken: abgeschaltet nach einem Fehler", t);
        }
    }

    private static void prepare() {
        ready = true;
        File home = home();
        File config = new File(home, "config");
        if (!configEnabled(new File(config, "milchmannslittlefixes.cfg"))) {
            disabled = true;
            return;
        }
        german = germanLanguage(new File(home, "options.txt"));
        List<Long> times = readTimes(new File(config, FILE));
        long sum = 0;
        for (Long t : times) {
            sum += t.longValue();
        }
        average = times.isEmpty() ? 0 : sum / times.size();
        fontColor = splashInt("fontColor", fontColor);
        barBorderColor = splashInt("barBorderColor", barBorderColor);
        barColor = splashInt("barColor", barColor);
        barBackgroundColor = splashInt("barBackgroundColor", barBackgroundColor);
    }

    private static void draw(long elapsed) {
        String title;
        float fill = 0.0F;
        String inside = "";
        if (average > 0) {
            fill = Math.min(1.0F, (float) elapsed / (float) average);
            inside = (int) (fill * 100.0F) + " %";
            title = german ? "Ladezeit: " + time(elapsed) + " von ca. " + time(average)
                    : "Load time: " + time(elapsed) + " of about " + time(average);
        } else {
            title = german ? "Ladezeit: " + time(elapsed) + " (erste Messung)"
                    : "Load time: " + time(elapsed) + " (measuring)";
        }
        GL11.glPushMatrix();
        // Forges Logo hat die Matrix verschoben - wieder von vorn.
        GL11.glLoadIdentity();
        GL11.glTranslatef(320.0F - BAR_WIDTH / 2.0F, TOP, 0.0F);
        text(title);
        GL11.glTranslatef(0.0F, 20.0F, 0.0F);
        color(barBorderColor);
        box(BAR_WIDTH, BAR_HEIGHT);
        color(barBackgroundColor);
        GL11.glTranslatef(1.0F, 1.0F, 0.0F);
        box(BAR_WIDTH - 2, BAR_HEIGHT - 2);
        if (fill > 0.0F) {
            color(barColor);
            box((int) ((BAR_WIDTH - 2) * fill), BAR_HEIGHT - 2);
        }
        if (!inside.isEmpty()) {
            GL11.glTranslatef((BAR_WIDTH - 2) / 2.0F - font.getStringWidth(inside), 2.0F, 0.0F);
            text(inside);
        }
        GL11.glPopMatrix();
    }

    /** Wie Forge: doppelt so gross, Texturen nur fuer die Schrift an. */
    private static void text(String s) {
        GL11.glPushMatrix();
        color(fontColor);
        GL11.glScalef(2.0F, 2.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        font.drawString(s, 0, 0, 0x000000);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glPopMatrix();
    }

    private static void color(int rgb) {
        GL11.glColor3ub((byte) ((rgb >> 16) & 0xFF), (byte) ((rgb >> 8) & 0xFF), (byte) (rgb & 0xFF));
    }

    private static void box(int w, int h) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(0, 0);
        GL11.glVertex2f(0, h);
        GL11.glVertex2f(w, h);
        GL11.glVertex2f(w, 0);
        GL11.glEnd();
    }

    private static String time(long millis) {
        long s = Math.max(0, millis) / 1000;
        if (s >= 3600) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
        }
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private static FontRenderer splashFont() throws ReflectiveOperationException {
        Field f = Class.forName(SPLASH).getDeclaredField("fontRenderer");
        f.setAccessible(true);
        return (FontRenderer) f.get(null);
    }

    /** Eine Farbe aus Forges SplashProgress (config/splash.properties); auch fuer client/WorldLoadBar. */
    static int splashInt(String name, int fallback) {
        try {
            Field f = Class.forName(SPLASH).getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------
    // Messen (Hauptthread)
    // ------------------------------------------------------------------

    /** Das erste Bild eines Menues nach dem Laden ist das Hauptmenue: Zeit festhalten. */
    public static final class MenuListener {

        @SubscribeEvent
        public void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
            if (!recorded) {
                recorded = true;
                record(System.currentTimeMillis() - startTime());
            }
        }
    }

    private static void record(long millis) {
        if (millis <= 0) {
            return;
        }
        File file = new File(new File(home(), "config"), FILE);
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date()) + ";" + millis
                + System.lineSeparator();
        try {
            if (!file.isFile()) {
                String head = "# Ladezeiten von Milifi: vom Start von Java bis zum Hauptmenue, eine Zeile pro Start"
                        + System.lineSeparator()
                        + "# (Datum und Uhrzeit;Millisekunden). Der Ladebalken im Ladebildschirm rechnet mit dem"
                        + System.lineSeparator()
                        + "# Durchschnitt aller Zeilen - wer eine Zeile loescht, nimmt diesen Start heraus."
                        + System.lineSeparator();
                Files.write(file.toPath(), head.getBytes(StandardCharsets.UTF_8));
            }
            Files.write(file.toPath(), line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
            LOG.info("Ladezeit bis zum Hauptmenue: {} s (in config/{})", String.format(Locale.ROOT, "%.1f", millis / 1000.0), FILE);
        } catch (IOException e) {
            LOG.warn("Ladezeit liess sich nicht speichern", e);
        }
    }

    // ------------------------------------------------------------------
    // Dateien
    // ------------------------------------------------------------------

    /** Wann Java gestartet ist - kurz nachdem der Launcher das Spiel startet. */
    private static long startTime() {
        return ManagementFactory.getRuntimeMXBean().getStartTime();
    }

    private static File home() {
        File home = Launch.minecraftHome;
        return home != null ? home : new File(".");
    }

    static List<Long> readTimes(File file) {
        List<Long> out = new ArrayList<Long>();
        if (!file.isFile()) {
            return out;
        }
        try {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                int semi = line.lastIndexOf(';');
                if (line.isEmpty() || line.startsWith("#") || semi < 0) {
                    continue;
                }
                try {
                    long t = Long.parseLong(line.substring(semi + 1).trim());
                    if (t > 0) {
                        out.add(Long.valueOf(t));
                    }
                } catch (NumberFormatException e) {
                    // Kaputte Zeile: zaehlt nicht.
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Ladezeiten liessen sich nicht lesen", e);
        }
        return out;
    }

    /** Die Config ist noch nicht geladen - also selbst in der Datei nachsehen. */
    private static boolean configEnabled(File cfg) {
        if (!cfg.isFile()) {
            return true;
        }
        try {
            for (String line : Files.readAllLines(cfg.toPath(), StandardCharsets.UTF_8)) {
                if (line.contains("\"" + CONFIG_NAME + "\"=")) {
                    return !line.trim().endsWith("=false");
                }
            }
        } catch (IOException | RuntimeException e) {
            // dann eben an
        }
        return true;
    }

    private static boolean germanLanguage(File options) {
        try {
            if (options.isFile()) {
                for (String line : Files.readAllLines(options.toPath(), StandardCharsets.UTF_8)) {
                    if (line.startsWith("lang:")) {
                        return line.substring(5).trim().toLowerCase(Locale.ROOT).startsWith("de");
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // weiter unten
        }
        return "de".equals(Locale.getDefault().getLanguage());
    }
}
