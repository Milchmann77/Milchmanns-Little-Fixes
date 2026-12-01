package net.milchmann77.milifi.client;

import java.time.LocalDateTime;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.MilifiTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Items;
import net.minecraft.util.EnumHand;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class ClockOverlay {


    // ------------------ HUD über XP-Leiste ------------------
    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.EXPERIENCE) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;

        // Prüfen, ob Uhr in Main- oder Offhand
        boolean hasClock =
                mc.player.getHeldItem(EnumHand.MAIN_HAND).getItem() == Items.CLOCK ||
                mc.player.getHeldItem(EnumHand.OFF_HAND).getItem() == Items.CLOCK;

        if (!hasClock) return;

        String[] timeStrings = getTimeStrings(mc, event.getPartialTicks());

        int centerX = event.getResolution().getScaledWidth() / 2;
        int baseY = event.getResolution().getScaledHeight() - 49;

        // Wochentag (oben)
        mc.fontRenderer.drawStringWithShadow(
                timeStrings[0],
                centerX - mc.fontRenderer.getStringWidth(timeStrings[0]) / 2,
                baseY - Milchmann77ConfigHandler.clockStringOffset - 20,
                0x55AAFF
        );

        // Tag (mitte)
        mc.fontRenderer.drawStringWithShadow(
                timeStrings[1],
                centerX - mc.fontRenderer.getStringWidth(timeStrings[1]) / 2,
                baseY - Milchmann77ConfigHandler.clockStringOffset - 10,
                0xAAAAAA
        );

        // Uhrzeit (unten)
        mc.fontRenderer.drawStringWithShadow(
                timeStrings[2],
                centerX - mc.fontRenderer.getStringWidth(timeStrings[2]) / 2,
                baseY - Milchmann77ConfigHandler.clockStringOffset,
                0xFFFFFF
        );
    }

    // ------------------ Text über ItemFrames ------------------
    @SubscribeEvent
    public void onRenderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;

        for (EntityItemFrame frame : mc.world.getEntitiesWithinAABB(EntityItemFrame.class,
                mc.player.getEntityBoundingBox().grow(10))) {
            if (frame.getDisplayedItem().getItem() != Items.CLOCK) continue;

            double x = frame.posX - mc.getRenderManager().viewerPosX;
            double y = frame.posY - mc.getRenderManager().viewerPosY + 0.5; // über Frame
            double z = frame.posZ - mc.getRenderManager().viewerPosZ;

            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);

            // Kleine Verschiebung nach vorne je nach Facing des Frames
            switch (frame.facingDirection) {
            	case NORTH: GlStateManager.rotate(-180, 0, 1, 0); break; // Text nach Süden drehen
            	case SOUTH: GlStateManager.rotate(0, 0, 1, 0); break;   // nach Norden
            	case WEST:  GlStateManager.rotate(270, 0, 1, 0); break;  // nach Osten
            	case EAST:  GlStateManager.rotate(90, 0, 1, 0); break; // nach Westen
            }

            // Vor Frame platzieren
            GlStateManager.translate(0, -0.565, 0.05); // Y hoch, Z nach vorne

            // Skaliere Text und Y spiegeln
            GlStateManager.scale(0.003, -0.003, 0.003);

            String[] timeStrings = getTimeStrings(mc, event.getPartialTicks());

            // Text **statisch, Weltorientiert**
            mc.fontRenderer.drawString(timeStrings[0], -mc.fontRenderer.getStringWidth(timeStrings[0]) / 2, -10, 0x14283B);
            mc.fontRenderer.drawString(timeStrings[1], -mc.fontRenderer.getStringWidth(timeStrings[1]) / 2, 0, 0x3b3b3b);
            mc.fontRenderer.drawString(timeStrings[2], -mc.fontRenderer.getStringWidth(timeStrings[2]) / 2, 10, 0x080808);

            GlStateManager.popMatrix();
        }
    }


    // ------------------ Hilfsmethode: Wochentag, Datum, Uhrzeit ------------------
    /**
     * Wochentag, Datum und Uhrzeit im Milifi-Format (siehe util/MilifiTime):
     * Tick 0 ist der 1.1.0001 um 06:00:00, jeder Tick 3,6 Sekunden. Mit B3M
     * laufen die Sekunden auch zwischen zwei Schritten der Weltzeit weiter.
     */
    private String[] getTimeStrings(Minecraft mc, float partialTicks) {
        LocalDateTime now = MilifiTime.now(mc.world, partialTicks);
        return new String[] { I18n.format(MilifiTime.weekdayKey(now)), MilifiTime.date(now), MilifiTime.time(now) };
    }
}