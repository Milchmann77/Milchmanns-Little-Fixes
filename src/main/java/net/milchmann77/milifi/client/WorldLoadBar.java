package net.milchmann77.milifi.client;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.WorldLoadProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraftforge.fml.client.GuiNotification;
import net.minecraftforge.fml.common.ProgressManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zwei Balken auf dem Erd-Bildschirm, waehrend eine Welt erzeugt oder geladen wird (seit 25.12.2026) - vorher stand dort
 * minutenlang nur "Welt wird geladen".
 * <p>
 * Der obere zeigt, wie weit das Ganze ist, der untere den Schritt, der gerade laeuft, mit Zahlen zum Mitzaehlen:
 * <ol>
 * <li>Mods vorbereiten (Forge fragt jede Mod einzeln, ProgressManager "ServerAboutToStart"),</li>
 * <li>Dimensionen laden (util/WorldLoadProgress),</li>
 * <li>Startgebiet vorbereiten: mit Cubic Chunks Wuerfel fuer Wuerfel, sonst Minecrafts Prozent,</li>
 * <li>Mods starten ("ServerStarting" und "ServerStarted").</li>
 * </ol>
 * Der obere Balken rechnet mit festen Anteilen der Schritte ({@link #SHARE}) und geht nie zurueck. Aussehen wie Forges
 * Balken beim Spielstart, mit denselben Farben (config/splash.properties).
 * <p>
 * Haken: core/WorldLoadTransformer ruft draw() in LoadingScreenRenderer.setLoadingProgress auf, kurz bevor das Bild
 * fertig ist. Minecraft zeichnet es waehrend des Wartens auf den Server fuenfmal je Sekunde neu. Nur solange der eigene
 * Server startet; beim Speichern, beim Verbinden mit anderen Servern und unter Forges Rueckfragen (fehlende Bloecke)
 * erscheint nichts.
 */
@SideOnly(Side.CLIENT)
public final class WorldLoadBar {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static final int STEPS = 4;
    /** Anteile der vier Schritte am Ganzen, ungefaehr nach Ladezeiten von neuen und alten Welten. */
    private static final float[] SHARE = {0.10F, 0.40F, 0.35F, 0.15F};
    /** Die Oberwelt braucht laenger als die anderen: Sie zaehlt so viel wie zehn. */
    private static final float OVERWORLD = 10.0F;
    /** Nach so vielen Chunks gilt die Oberwelt als zu knapp zwei Dritteln geladen (niemand weiss, wie viele es werden). */
    private static final float OVERWORLD_CHUNKS = 400.0F;

    private static final int WIDTH = 280;
    private static final int HEIGHT = 12;

    private static WeakReference<IntegratedServer> server = new WeakReference<IntegratedServer>(null);
    private static long since;
    private static float best;
    private static boolean starting;
    private static boolean failed;

    private WorldLoadBar() {
    }

    /** Jedes Bild des Erd-Bildschirms, nach Minecrafts Texten. Darf nie werfen. */
    public static void draw() {
        if (failed || !Milchmann77ConfigHandler.worldLoadBar) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            IntegratedServer current = mc.getIntegratedServer();
            if (current == null || current.serverIsInRunLoop() || current.isServerStopped() || mc.fontRenderer == null
                    || mc.currentScreen instanceof GuiNotification) {
                return;
            }
            if (server.get() != current) {
                server = new WeakReference<IntegratedServer>(current);
                since = Minecraft.getSystemTime();
                best = 0.0F;
                starting = false;
            }
            State state = state(current);
            // Ganz voll ist er erst, wenn das Bild verschwindet.
            best = Math.max(best, Math.min(0.99F, total(state.step, state.done)));
            draw(mc, state, best, Minecraft.getSystemTime() - since);
        } catch (Throwable t) {
            failed = true;
            LOG.warn("Ladebalken fuer Welten: abgeschaltet nach einem Fehler", t);
        }
    }

    // ------------------------------------------------------------------
    // Stand
    // ------------------------------------------------------------------

    /** Der Schritt, der gerade laeuft (0 bis 3), wie weit er ist (0 bis 1) und was im Balken steht. */
    static final class State {
        final int step;
        final float done;
        final String title;
        final String inside;

        State(int step, float done, String title, String inside) {
            this.step = step;
            this.done = Math.max(0.0F, Math.min(1.0F, done));
            this.title = title;
            this.inside = inside;
        }
    }

    private static State state(IntegratedServer current) {
        ProgressManager.ProgressBar mods = null;
        for (Iterator<ProgressManager.ProgressBar> it = ProgressManager.barIterator(); it.hasNext();) {
            ProgressManager.ProgressBar bar = it.next();
            String title = bar.getTitle();
            if ("ServerAboutToStart".equals(title)) {
                return new State(0, part(bar.getStep(), bar.getSteps()), I18n.format("milifi.worldload.mods",
                        bar.getMessage()), count(bar.getStep(), bar.getSteps()));
            }
            if ("ServerStarting".equals(title) || "ServerStarted".equals(title)) {
                mods = bar;
            }
        }
        if (mods != null) {
            starting = true;
            // Zwei Runden durch alle Mods: erst ServerStarting, dann ServerStarted.
            float half = "ServerStarted".equals(mods.getTitle()) ? 0.5F : 0.0F;
            return new State(3, half + part(mods.getStep(), mods.getSteps()) / 2.0F, I18n.format(
                    "milifi.worldload.starting", mods.getMessage()), count(mods.getStep(), mods.getSteps()));
        }
        if (starting) {
            return new State(3, best > total(3, 0.5F) ? 1.0F : 0.5F, I18n.format("milifi.worldload.finish"), "");
        }
        if (!WorldLoadProgress.worldsStarted(current)) {
            return new State(0, 0.0F, I18n.format("milifi.worldload.begin"), "");
        }
        int cubes = WorldLoadProgress.cubesTotal();
        boolean vanilla = current.currentTask != null && !current.currentTask.isEmpty();
        if (cubes > 0) {
            float done = part(WorldLoadProgress.cubes(), cubes);
            return new State(2, done, I18n.format("milifi.worldload.spawn.percent", percent(done)),
                    count(WorldLoadProgress.cubes(), cubes));
        }
        if (WorldLoadProgress.worldsLoaded() || vanilla) {
            float done = vanilla ? current.percentDone / 100.0F : 0.0F;
            return new State(2, done, I18n.format("milifi.worldload.spawn"), vanilla ? percent(done) : "");
        }
        int loaded = WorldLoadProgress.loaded();
        int dimensions = WorldLoadProgress.dimensions();
        String name = dimensionName(WorldLoadProgress.currentDimension(), WorldLoadProgress.currentDimensionName());
        int chunks = WorldLoadProgress.chunks();
        String title = chunks > 0 ? I18n.format("milifi.worldload.dimensions.chunks", name, chunks)
                : I18n.format("milifi.worldload.dimensions", name);
        return new State(1, worlds(loaded, dimensions, WorldLoadProgress.overworldLoaded(), chunks), title,
                count(Math.min(loaded + 1, dimensions), dimensions));
    }

    /** Wie weit das Laden der Dimensionen ist; die Oberwelt zaehlt zehnfach und waechst mit ihren Chunks. */
    static float worlds(int loaded, int dimensions, boolean overworld, int chunks) {
        if (dimensions <= 0) {
            return 0.0F;
        }
        float all = OVERWORLD + dimensions - 1;
        if (overworld) {
            return Math.min(1.0F, (OVERWORLD + loaded - 1) / all);
        }
        float first = 1.0F - (float) Math.exp(-chunks / OVERWORLD_CHUNKS);
        return Math.min(1.0F, (loaded + 0.95F * OVERWORLD * first) / all);
    }

    /** Das Ganze (0 bis 1), wenn der Schritt step (0 bis 3) zu done (0 bis 1) fertig ist. */
    static float total(int step, float done) {
        float sum = 0.0F;
        for (int i = 0; i < step; i++) {
            sum += SHARE[i];
        }
        return Math.min(1.0F, sum + SHARE[step] * done);
    }

    private static float part(int n, int of) {
        return of <= 0 ? 0.0F : (float) n / (float) of;
    }

    private static String count(int n, int of) {
        return of <= 0 ? "" : n + " / " + of;
    }

    private static String percent(float part) {
        return (int) (part * 100.0F) + " %";
    }

    private static String time(long millis) {
        long s = Math.max(0L, millis) / 1000L;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** Oberwelt, Nether und Ende in der eigenen Sprache, alle anderen, wie ihre Mod sie nennt. */
    private static String dimensionName(int dimension, String name) {
        String key = "milifi.worldload.dim." + dimension;
        if (I18n.hasKey(key)) {
            return I18n.format(key);
        }
        return name.isEmpty() ? String.valueOf(dimension) : name;
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    private static void draw(Minecraft mc, State state, float total, long millis) {
        ScaledResolution res = new ScaledResolution(mc);
        int width = Math.min(WIDTH, res.getScaledWidth() - 40);
        int x = (res.getScaledWidth() - width) / 2;
        // Minecrafts Texte stehen 20 ueber und 4 unter der Mitte (der untere ist 8 hoch).
        int y = res.getScaledHeight() / 2 + 20;
        bar(mc.fontRenderer, x, y, width, I18n.format("milifi.worldload.total", state.step + 1, STEPS, time(millis)),
                total, percent(total));
        bar(mc.fontRenderer, x, y + HEIGHT + 16, width, state.title, state.done, state.inside);
        // So, wie Minecraft es fuer den Rest des Bildes hinterlassen hat (die Mod Tips zeichnet danach ihren Tipp).
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Mischen nach Alpha, wie Minecraft es auf diesem Bildschirm fuer seine Texte einstellt. */
    private static void blend() {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
    }

    /** Titel, darunter der Balken wie bei Forge: Rand, heller Grund, Fuellung, Zahlen in der Mitte. */
    private static void bar(FontRenderer font, int x, int y, int width, String title, float fill, String inside) {
        font.drawStringWithShadow(font.trimStringToWidth(title, width), x, y, 0xFFFFFF);
        int top = y + font.FONT_HEIGHT + 1;
        int[] colors = colors();
        Gui.drawRect(x, top, x + width, top + HEIGHT, 0xFF000000 | colors[0]);
        Gui.drawRect(x + 1, top + 1, x + width - 1, top + HEIGHT - 1, 0xFF000000 | colors[1]);
        int filled = Math.round((width - 2) * fill);
        if (filled > 0) {
            Gui.drawRect(x + 1, top + 1, x + 1 + filled, top + HEIGHT - 1, 0xFF000000 | colors[2]);
        }
        // drawRect schaltet das Mischen ab - ohne das staenden die Zahlen je nach Alpha-Test in schwarzen Kaesten.
        blend();
        if (!inside.isEmpty()) {
            font.drawString(inside, x + (width - font.getStringWidth(inside)) / 2, top + 2, colors[3]);
        }
    }

    private static int[] colors;

    /** Rand, Grund, Fuellung und Schrift von Forges Balken (config/splash.properties), sonst deren Standard. */
    private static int[] colors() {
        if (colors == null) {
            int[] c = {SplashLoadTime.splashInt("barBorderColor", 0xC0C0C0),
                    SplashLoadTime.splashInt("barBackgroundColor", 0xFFFFFF),
                    SplashLoadTime.splashInt("barColor", 0xCB3D35), SplashLoadTime.splashInt("fontColor", 0x000000)};
            // Alles 0: Forge hat die Datei nie gelesen.
            colors = (c[0] | c[1] | c[2] | c[3]) == 0 ? new int[] {0xC0C0C0, 0xFFFFFF, 0xCB3D35, 0x000000} : c;
        }
        return colors;
    }
}
