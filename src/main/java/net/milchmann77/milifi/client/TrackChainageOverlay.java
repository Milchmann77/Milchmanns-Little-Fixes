package net.milchmann77.milifi.client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.lwjgl.opengl.GL11;

import cam72cam.immersiverailroading.tile.TileRail;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.ir.TrackChainage;
import net.milchmann77.milifi.item.ItemTrackGauge;
import net.milchmann77.milifi.util.Chainage;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Kilometrierung des Gleisbogenmessgeraets (item/ItemTrackGauge, seit 17.12.2026): Solange man ein Messgeraet mit
 * Kilometrierung haelt oder traegt, stehen auf allen Gleisen von Immersive Railroading ringsum alle 100 m eine
 * Hektometertafel als Hologramm - weiss, oben die Kilometer, darunter die Hektometer wie an der Strecke (247 ueber 8
 * ist km 247,8) - bis trackChainageRange Bloecke weit, und jeden Meter eine kleine Zahl flach auf dem Gleis (km mit
 * drei Stellen) mit einem Strich quer genau am Meter, bis trackChainageMeterRange Bloecke weit.
 *
 * Gerechnet wird alle REFRESH Ticks: Linien aller geladenen Gleise (compat/ir/TrackChainage, je Gleisstueck gemerkt),
 * Entfernungen vom Nullpunkt in alle Richtungen (util/Chainage). Der Client kennt nur geladene Gleise; was einmal
 * gerechnet ist, merkt sich Chainage.Known und speichert es in .minecraft/milifi/kilometrierung/<Nummer>.txt - so
 * waechst die Kilometrierung mit, wenn man die Strecke abfaehrt, und ist nach einem Neustart noch da.
 *
 * Die Anzeige des Messgeraets fragt at() fuer die angesehene Stelle. Nur mit Immersive Railroading angemeldet.
 */
@SideOnly(Side.CLIENT)
public class TrackChainageOverlay {

    /** So oft (Ticks) rechnet es neu; so oft speichert es, was neu gemerkt ist. */
    static final int REFRESH = 20;
    static final int SAVE_TICKS = 600;
    /** Gleise so weit um den Spieler (praktisch alles Geladene). */
    static final double REACH = 4096;
    /** Hoechstens so viele Meterzahlen auf einmal. */
    static final int MAX_MARKS = 3000;
    /**
     * Hektometertafel: Unterkante so hoch ueber der Schiene (Bloecke), Groesse je Pixel, ab NEAR waechst sie bis
     * GROW.
     */
    static final double BOARD_LIFT = 1.2;
    static final float BOARD_SCALE = 0.035F;
    static final double BOARD_NEAR = 16;
    static final double BOARD_GROW = 4;
    /** Meterzahl: so hoch ueber der Schiene, Groesse je Pixel. */
    static final double MARK_LIFT = 0.06;
    static final float MARK_SCALE = 0.02F;
    /** Die Anzeige: so weit (waagerecht, senkrecht) darf die angesehene Stelle neben der Gleismitte liegen. */
    static final double HERE_XZ = 2.5;
    static final double HERE_Y = 3;

    private static TrackChainageOverlay current;
    private static boolean ioWarned;

    private final Map<TileRail, Object[]> cache = new WeakHashMap<TileRail, Object[]>();
    private ItemTrackGauge.Origin origin;
    private Chainage.Known known;
    private volatile Chainage.Field field;
    private volatile Model model;
    private int age = REFRESH;
    private int saveAge;

    public TrackChainageOverlay() {
        current = this;
    }

    /** Eine Hektometertafel: Stelle auf der Schiene und Wert (Hektometer seit dem Nullpunkt). */
    static final class Board {
        final double x, y, z;
        final long hecto;

        Board(double x, double y, double z, long hecto) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.hecto = hecto;
        }
    }

    /** Eine Meterzahl: Stelle auf der Schiene, Richtung des Gleises, Spurweite, Meter seit dem Nullpunkt. */
    static final class Mark {
        final double x, y, z, tx, tz, gauge;
        final long meter;

        Mark(double x, double y, double z, double tx, double tz, double gauge, long meter) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.tx = tx;
            this.tz = tz;
            this.gauge = gauge;
            this.meter = meter;
        }
    }

    /** Was gezeichnet wird. */
    static final class Model {
        final List<Board> boards = new ArrayList<Board>();
        final List<Mark> marks = new ArrayList<Mark>();
    }

    // ------------------------------------------------------------------ Rechnen

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        ItemTrackGauge.Origin o = player == null || mc.world == null || !ItemTrackGauge.isActive(player) ? null
                : ItemTrackGauge.origin(player);
        if (++saveAge >= SAVE_TICKS) {
            saveAge = 0;
            save();
        }
        if (o == null || o.dim != mc.world.provider.getDimension()) {
            model = null;
            field = null;
            age = REFRESH;
            return;
        }
        if (origin == null || origin.id != o.id) {
            save();
            origin = o;
            known = load(o);
            field = null;
            model = null;
            age = REFRESH;
        }
        if (++age < REFRESH) {
            return;
        }
        age = 0;
        try {
            cam72cam.mod.world.World world = cam72cam.mod.world.World.get(mc.world);
            List<Chainage.Line> lines = TrackChainage.lines(world, cache, player.posX, player.posZ, REACH);
            Chainage.Field f = Chainage.solve(lines, o.x, o.y, o.z, known);
            field = f;
            model = build(f, player.posX, player.posZ, Milchmann77ConfigHandler.trackChainageRange,
                    Milchmann77ConfigHandler.trackChainageMeterRange);
        } catch (RuntimeException | LinkageError e) {
            field = null;
            model = null;
            cache.clear();
            TickGuard.fail("Kilometrierung", e);
        }
    }

    /** Tafeln bis hecto, Meterzahlen bis meter Bloecke um (px, pz); jede Stelle nur einmal (an Stoessen doppelt). */
    static Model build(Chainage.Field f, double px, double pz, double hecto, double meter) {
        Model m = new Model();
        Set<Long> seen = new HashSet<Long>();
        for (int i = 0; i < f.lines.size(); i++) {
            if (!f.known(i)) {
                continue;
            }
            Chainage.Line l = f.lines.get(i);
            double dist = l.distance(px, pz);
            boolean boards = dist <= hecto;
            boolean marks = meter > 0 && dist <= meter;
            if (!boards && !marks) {
                continue;
            }
            double[] r = f.range(i);
            if (boards) {
                for (long k = (long) Math.ceil(r[0] / 100 - 1e-9); k * 100.0 <= r[1] + 1e-9; k++) {
                    for (double s : f.positions(i, k * 100.0)) {
                        double[] q = l.at(s);
                        if (near(q, px, pz, hecto) && seen.add(key(q, k, true))) {
                            m.boards.add(new Board(q[0], q[1] + l.lift, q[2], k));
                        }
                    }
                }
            }
            if (marks) {
                for (long v = (long) Math.ceil(r[0] - 1e-9); v <= r[1] + 1e-9 && m.marks.size() < MAX_MARKS; v++) {
                    for (double s : f.positions(i, v)) {
                        double[] q = l.at(s);
                        if (near(q, px, pz, meter) && seen.add(key(q, v, false))) {
                            m.marks.add(new Mark(q[0], q[1] + l.lift, q[2], q[3], q[4], l.gauge, v));
                        }
                    }
                }
            }
        }
        return m;
    }

    private static boolean near(double[] q, double px, double pz, double range) {
        double dx = q[0] - px, dz = q[2] - pz;
        return dx * dx + dz * dz <= range * range;
    }

    /** Dieselbe Zahl an (fast) derselben Stelle nur einmal: Stelle auf 1/4 Block, Wert, Art. */
    private static long key(double[] q, long value, boolean board) {
        long h = Math.round(q[0] * 4) * 0x9E3779B97F4A7C15L + Math.round(q[1] * 4) * 0xC2B2AE3D27D4EB4FL
                + Math.round(q[2] * 4) * 0x165667B19E3779F9L;
        return (h ^ value * 0x27D4EB2F165667C5L) * 2 + (board ? 1 : 0);
    }

    /**
     * Kilometrierung (Meter seit dem Nullpunkt) an der angesehenen Stelle - fuer die Anzeige des Messgeraets: auf dem
     * naechsten Gleis bis HERE_XZ daneben; NaN, wenn keine Kilometrierung laeuft oder dort keine bekannt ist.
     */
    public static double at(double x, double y, double z) {
        TrackChainageOverlay o = current;
        Chainage.Field f = o == null ? null : o.field;
        if (f == null) {
            return Double.NaN;
        }
        double best = HERE_XZ;
        double value = Double.NaN;
        for (int i = 0; i < f.lines.size(); i++) {
            Chainage.Line l = f.lines.get(i);
            if (!f.known(i) || l.distance(x, z) > best) {
                continue;
            }
            double[] q = l.nearest(x, z);
            if (q[1] <= best && Math.abs(q[2] + l.lift - y) <= HERE_Y) {
                best = q[1];
                value = f.at(i, q[0]);
            }
        }
        return value < Double.POSITIVE_INFINITY ? value : Double.NaN;
    }

    // ------------------------------------------------------------------ Merken

    /** Datei der Kilometrierung o: .minecraft/milifi/kilometrierung/<Nummer>.txt */
    static File file(ItemTrackGauge.Origin o) {
        File dir = new File(new File(Minecraft.getMinecraft().mcDataDir, "milifi"), "kilometrierung");
        return new File(dir, String.format(Locale.ROOT, "%016x.txt", o.id));
    }

    static Chainage.Known load(ItemTrackGauge.Origin o) {
        Chainage.Known k = new Chainage.Known();
        File f = file(o);
        if (f.isFile()) {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(Files.newInputStream(f.toPath()),
                    StandardCharsets.UTF_8))) {
                k.read(in);
            } catch (IOException | RuntimeException e) {
                warn(e);
            }
        }
        return k;
    }

    /** Speichert, was seit dem letzten Mal neu gemerkt ist (erst in eine neue Datei, dann an ihren Platz). */
    void save() {
        Chainage.Known k = known;
        ItemTrackGauge.Origin o = origin;
        if (k == null || o == null || !k.dirty) {
            return;
        }
        File f = file(o);
        try {
            Files.createDirectories(f.getParentFile().toPath());
            File tmp = new File(f.getPath() + ".neu");
            try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(tmp.toPath()),
                    StandardCharsets.UTF_8))) {
                out.write(String.format(Locale.ROOT, "# milifi Kilometrierung: Dimension %d, Nullpunkt %.4f %.4f %.4f",
                        o.dim, o.x, o.y, o.z));
                out.newLine();
                k.write(out);
            }
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            k.dirty = false;
        } catch (IOException | RuntimeException e) {
            warn(e);
        }
    }

    private static void warn(Exception e) {
        if (!ioWarned) {
            ioWarned = true;
            TickGuard.fail("Kilometrierung (Datei)", e);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            save();
            cache.clear();
            field = null;
            model = null;
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        save();
    }

    // ------------------------------------------------------------------ Zeichnen

    @SubscribeEvent
    public void onRenderLast(RenderWorldLastEvent event) {
        Model m = model;
        if (m == null || m.boards.isEmpty() && m.marks.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager rm = mc.getRenderManager();
        double cx = rm.viewerPosX, cy = rm.viewerPosY, cz = rm.viewerPosZ;
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        boolean lightmap = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        if (lightmap) {
            mc.entityRenderer.disableLightmap();
        }
        GlStateManager.pushMatrix();
        try {
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableCull();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            FontRenderer font = mc.fontRenderer;
            for (Mark k : m.marks) {
                mark(font, k, cx, cy, cz);
            }
            for (Board b : m.boards) {
                board(font, rm, b, cx, cy, cz);
            }
        } catch (RuntimeException | LinkageError e) {
            model = null;
            TickGuard.fail("Kilometrierung (zeichnen)", e);
        } finally {
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.resetColor();
            GlStateManager.color(1, 1, 1, 1);
            if (lighting) {
                GlStateManager.enableLighting();
            }
            GlStateManager.popMatrix();
            if (lightmap) {
                mc.entityRenderer.enableLightmap();
            }
        }
    }

    /** Text einer Meterzahl: km mit drei Stellen ("1,234"). */
    static String meterText(long meter) {
        return GaugeNumbers.decimal(meter / 1000.0, 3);
    }

    /**
     * Eine Meterzahl flach auf dem Gleis: ein Strich quer genau am Meter, darauf die Zahl auf dunklem Grund - so
     * gedreht (laengs oder quer zum Gleis), dass sie von der Kamera aus lesbar ist.
     */
    private static void mark(FontRenderer font, Mark k, double cx, double cy, double cz) {
        double x = k.x - cx, y = k.y + MARK_LIFT - cy, z = k.z - cz;
        double nx = -k.tz, nz = k.tx;
        // Strich quer ueber das Gleis
        double w = k.gauge / 2 + 0.15, t = 0.015;
        GlStateManager.disableTexture2D();
        quad(x + nx * w - k.tx * t, y, z + nz * w - k.tz * t, x - nx * w - k.tx * t, y, z - nz * w - k.tz * t,
                x - nx * w + k.tx * t, y, z - nz * w + k.tz * t, x + nx * w + k.tx * t, y, z + nz * w + k.tz * t,
                0xE6FFFFFF);
        // die Zahl: ihre Unterkante zeigt zur Kamera (eine der vier Richtungen laengs oder quer)
        double vx = -x, vz = -z;
        double[][] dirs = {{k.tx, k.tz}, {-k.tx, -k.tz}, {nx, nz}, {-nx, -nz}};
        double[] d = dirs[0];
        double bestDot = Double.NEGATIVE_INFINITY;
        for (double[] c : dirs) {
            double dot = c[0] * vx + c[1] * vz;
            if (dot > bestDot) {
                bestDot = dot;
                d = c;
            }
        }
        String text = meterText(k.meter);
        int tw = font.getStringWidth(text);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + 0.004, z);
        GlStateManager.rotate((float) Math.toDegrees(Math.atan2(d[0], d[1])), 0, 1, 0);
        GlStateManager.rotate(90, 1, 0, 0);
        GlStateManager.scale(MARK_SCALE, MARK_SCALE, MARK_SCALE);
        double left = -tw / 2.0 - 1.5, right = tw / 2.0 + 1.5;
        quad(left, -5, 0, left, 4.5, 0, right, 4.5, 0, right, -5, 0, 0xA0000000);
        GlStateManager.enableTexture2D();
        GlStateManager.translate(0, 0, -0.2);
        font.drawString(text, -tw / 2, -4, 0xFFFFFFFF);
        GlStateManager.popMatrix();
    }

    /**
     * Eine Hektometertafel als Hologramm: ein schmaler Mast von der Schiene hoch, darauf die weisse Tafel mit schwarzem
     * Rand, oben die Kilometer, darunter die Hektometer - immer zur Kamera gedreht, aufrecht; weiter weg groesser.
     */
    private static void board(FontRenderer font, RenderManager rm, Board b, double cx, double cy, double cz) {
        double x = b.x - cx, y = b.y - cy, z = b.z - cz;
        double dist = Math.sqrt(x * x + y * y + z * z);
        float grow = (float) Math.max(1, Math.min(BOARD_GROW, dist / BOARD_NEAR));
        GlStateManager.disableTexture2D();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
        double pole = 0.03 * grow;
        quad(-pole, 0, 0, -pole, BOARD_LIFT, 0, pole, BOARD_LIFT, 0, pole, 0, 0, 0xE0303030);
        GlStateManager.translate(0, BOARD_LIFT, 0);
        float s = BOARD_SCALE * grow;
        GlStateManager.scale(-s, -s, s);
        String km = Long.toString(b.hecto / 10);
        String hm = Long.toString(b.hecto % 10);
        int tw = Math.max(font.getStringWidth(km), font.getStringWidth(hm));
        double w = Math.max(tw + 6, 15) / 2.0;
        double h = 23;
        quad(-w - 1, -h - 1, 0, -w - 1, 1, 0, w + 1, 1, 0, w + 1, -h - 1, 0, 0xF0101010);
        quad(-w, -h, 0, -w, 0, 0, w, 0, 0, w, -h, 0, 0xF0F4F4F4);
        GlStateManager.enableTexture2D();
        font.drawString(km, -font.getStringWidth(km) / 2, (int) -h + 3, 0xFF000000);
        font.drawString(hm, -font.getStringWidth(hm) / 2, (int) -h + 13, 0xFF000000);
        GlStateManager.popMatrix();
    }

    /** Ein Viereck in einer Farbe (ARGB), Ecken der Reihe nach. */
    private static void quad(double x0, double y0, double z0, double x1, double y1, double z1, double x2, double y2,
            double z2, double x3, double y3, double z3, int argb) {
        int a = argb >>> 24, r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, bl = argb & 0xFF;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x0, y0, z0).color(r, g, bl, a).endVertex();
        buf.pos(x1, y1, z1).color(r, g, bl, a).endVertex();
        buf.pos(x2, y2, z2).color(r, g, bl, a).endVertex();
        buf.pos(x3, y3, z3).color(r, g, bl, a).endVertex();
        tess.draw();
    }

    /** Die Zeile der Anzeige zur Kilometrierung (Meter seit dem Nullpunkt). */
    static String hudLine(double meters) {
        return I18n.format("item.track_gauge.hud.chainage", GaugeNumbers.decimal(meters / 1000.0, 3));
    }
}
