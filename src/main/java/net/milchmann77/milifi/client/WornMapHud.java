package net.milchmann77.milifi.client;

import java.util.Locale;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.map.WornMapBauble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eine als Bauble getragene Karte (map/WornMapBauble) klein im Bild - wie die
 * Karte in der Hand, mit Papierrand und dem eigenen Pfeil.
 *
 * Wo und wie gross, steht in der Config: Ecke, Abstand zu den Raendern, Groesse.
 * Von Haus aus links unten, ueber dem Squeedometer (dessen Kasten mit der
 * Sprunganzeige darueber reicht bis etwa 30 Pixel ueber den unteren Rand).
 *
 * Gezeichnet nach der Hotbar und vor dem Chat: Der Chat liegt darueber.
 * Nur mit Baubles registrieren.
 */
@SideOnly(Side.CLIENT)
public class WornMapHud {

    private static final ResourceLocation BACKGROUND = new ResourceLocation("textures/map/map_background.png");

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR || !Milchmann77ConfigHandler.wornMapHud) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.gameSettings.hideGUI) {
            return;
        }
        ItemStack stack = WornMapBauble.findWorn(mc.player);
        if (stack.isEmpty()) {
            return;
        }
        MapData data = ((ItemMap) stack.getItem()).getMapData(stack, mc.world);
        if (data == null) {
            // Der Server hat sie noch nicht geschickt.
            return;
        }
        ScaledResolution res = event.getResolution();
        int size = Math.max(16, Math.min(Milchmann77ConfigHandler.wornMapHudSize,
                Math.min(res.getScaledWidth(), res.getScaledHeight())));
        String corner = Milchmann77ConfigHandler.wornMapHudCorner == null ? ""
                : Milchmann77ConfigHandler.wornMapHudCorner.trim().toLowerCase(Locale.ROOT);
        boolean right = corner.endsWith("right");
        boolean top = corner.startsWith("top");
        int x = right ? res.getScaledWidth() - size - Milchmann77ConfigHandler.wornMapHudX
                : Milchmann77ConfigHandler.wornMapHudX;
        int y = top ? Milchmann77ConfigHandler.wornMapHudY
                : res.getScaledHeight() - size - Milchmann77ConfigHandler.wornMapHudY;

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.translate((float) x, (float) y, 0.0F);
        // Papier: 142 Einheiten breit, darin die Karte mit 128 und 7 Rand ringsum.
        mc.getTextureManager().bindTexture(BACKGROUND);
        Gui.drawModalRectWithCustomSizedTexture(0, 0, 0.0F, 0.0F, size, size, (float) size, (float) size);
        float scale = (float) size / 142.0F;
        GlStateManager.scale(scale, scale, 1.0F);
        GlStateManager.translate(7.0F, 7.0F, 0.0F);
        mc.entityRenderer.getMapItemRenderer().renderMap(data, false);
        GlStateManager.popMatrix();
        // Die Karte stellt die Mischung um - fuer alles, was danach kommt, zuruecksetzen.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.enableDepth();
    }
}
