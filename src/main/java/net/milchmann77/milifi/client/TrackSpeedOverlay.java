package net.milchmann77.milifi.client;

import org.lwjgl.opengl.GL11;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.ir.TrackSpeedMap;
import net.milchmann77.milifi.item.ItemTrackGauge;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Faerbung des Gleisbogenmessgeraets (item/ItemTrackGauge): Solange man es haelt oder als Bauble
 * traegt, liegt auf allen Gleisen von Immersive Railroading bis trackGaugeOverlayRange Bloecke weit ein
 * durchscheinendes Band in der Farbe der erlaubten Geschwindigkeit - rot ist langsam, ueber gelb zu gruen
 * (ab trackGaugeGreenSpeed und auf Geraden, ohne Zahl). Wo die 10-km/h-Stufe wechselt, steht eine weisse
 * Marke quer ueber dem Gleis, ueber jedem langsameren Abschnitt schwebt seine Zahl. Gerechnet wird in
 * compat/ir/TrackSpeedMap, hier nur gezeichnet (RenderWorldLastEvent, nach der Welt).
 *
 * Alle REFRESH Ticks stellt es neu zusammen; die Kurven rechnet TrackSpeedMap je Gleisstueck nur einmal.
 * Band und Marken liegen in einer Display-Liste (relativ zu einem Ursprung in ihrer Naehe, so bleibt float
 * auch bei sehr grossen Koordinaten genau); jedes Bild verschiebt sie nur zur Kamera. Die Zahlen drehen sich
 * jedes Bild zum Betrachter. Nur mit Immersive Railroading angemeldet (ClientProxy).
 */
@SideOnly(Side.CLIENT)
public class TrackSpeedOverlay {

    /** So oft (Ticks) stellt es neu zusammen - Gleise kommen dazu oder fallen weg. */
    static final int REFRESH = 20;
    /** Groesse der Zahl (Block je Pixel der Schrift) bis NEAR Bloecke; weiter weg waechst sie bis GROW. */
    static final float TEXT_SCALE = 0.04F;
    static final double NEAR = 12;
    static final double GROW = 6;

    private final TrackSpeedMap map = new TrackSpeedMap();
    private TrackSpeedMap.Model model;
    private int age = REFRESH;
    /** Display-Liste mit Band und Marken von compiled, relativ zu (ox, oy, oz); -1: keine. */
    private int list = -1;
    private TrackSpeedMap.Model compiled;
    private double ox, oy, oz;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (!Milchmann77ConfigHandler.trackGaugeOverlay || player == null || mc.world == null
                || !ItemTrackGauge.isActive(player)) {
            if (model != null) {
                model = null;
                map.forget();
            }
            if (list >= 0) {
                GLAllocation.deleteDisplayLists(list);
                list = -1;
                compiled = null;
            }
            age = REFRESH;
            return;
        }
        if (++age < REFRESH) {
            return;
        }
        age = 0;
        try {
            model = map.update(cam72cam.mod.world.World.get(mc.world), player.posX, player.posZ,
                    Milchmann77ConfigHandler.trackGaugeOverlayRange,
                    Milchmann77ConfigHandler.trackGaugeLateralAcceleration,
                    Milchmann77ConfigHandler.trackGaugeGreenSpeed, Milchmann77ConfigHandler.trackGaugeMergeLength);
        } catch (RuntimeException | LinkageError e) {
            model = null;
            map.clear();
            TickGuard.fail("Gleisbogenmessgeraet (Faerbung)", e);
        }
    }

    @SubscribeEvent
    public void onRenderLast(RenderWorldLastEvent event) {
        TrackSpeedMap.Model m = model;
        if (m == null || m.quadCount == 0 && m.labelCount == 0) {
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
            GlStateManager.disableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableCull();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            if (m != compiled) {
                compile(m);
            }
            if (m.quadCount > 0) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(ox - cx, oy - cy, oz - cz);
                GlStateManager.callList(list);
                // die Liste laesst die Farbe ihrer letzten Ecke stehen
                GlStateManager.resetColor();
                GlStateManager.popMatrix();
            }
            FontRenderer font = mc.fontRenderer;
            boolean front = mc.gameSettings.thirdPersonView == 2;
            for (int i = 0; i < m.labelCount; i++) {
                label(font, rm, front, m.labelPos[i * 3] - cx, m.labelPos[i * 3 + 1] - cy, m.labelPos[i * 3 + 2] - cz,
                        m.labelText[i], m.labelColor[i]);
            }
        } catch (RuntimeException | LinkageError e) {
            model = null;
            compiled = null;
            TickGuard.fail("Gleisbogenmessgeraet (Faerbung zeichnen)", e);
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

    /** Band und Marken von m in die Display-Liste, relativ zur ersten Ecke (auf ganze Bloecke). */
    private void compile(TrackSpeedMap.Model m) {
        compiled = m;
        if (m.quadCount == 0) {
            return;
        }
        if (list < 0) {
            list = GLAllocation.generateDisplayLists(1);
        }
        double[] q = m.quads;
        ox = Math.floor(q[0]);
        oy = Math.floor(q[1]);
        oz = Math.floor(q[2]);
        GlStateManager.glNewList(list, GL11.GL_COMPILE);
        try {
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            for (int i = 0; i < m.quadCount; i++) {
                int c = m.quadColor[i];
                int a = c >>> 24, r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                for (int k = 0; k < 4; k++) {
                    int o = i * 12 + k * 3;
                    buf.pos(q[o] - ox, q[o + 1] - oy, q[o + 2] - oz).color(r, g, b, a).endVertex();
                }
            }
            tess.draw();
        } finally {
            GlStateManager.glEndList();
        }
    }

    /** Eine Zahl am Punkt (x, y, z) relativ zur Kamera, zum Betrachter gedreht, auf dunklem Grund. */
    private static void label(FontRenderer font, RenderManager rm, boolean front, double x, double y, double z,
            String text, int rgb) {
        double dist = Math.sqrt(x * x + y * y + z * z);
        float scale = TEXT_SCALE * (float) Math.max(1, Math.min(GROW, dist / NEAR));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
        GlStateManager.rotate((front ? -1 : 1) * rm.playerViewX, 1, 0, 0);
        GlStateManager.scale(-scale, -scale, scale);
        int w = font.getStringWidth(text);
        int h = font.FONT_HEIGHT;
        double left = -w / 2.0 - 2, right = w / 2.0 + 2, top = -h / 2.0 - 2, bottom = h / 2.0 + 1;
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(left, top, 0).color(0, 0, 0, 150).endVertex();
        buf.pos(left, bottom, 0).color(0, 0, 0, 150).endVertex();
        buf.pos(right, bottom, 0).color(0, 0, 0, 150).endVertex();
        buf.pos(right, top, 0).color(0, 0, 0, 150).endVertex();
        tess.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        font.drawString(text, -w / 2, -h / 2, 0xFF000000 | rgb);
        GlStateManager.depthMask(false);
        GlStateManager.popMatrix();
    }
}
