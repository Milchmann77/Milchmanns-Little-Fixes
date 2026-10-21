package net.milchmann77.milifi.client;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milifi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Items;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class ClockOverlay {

    public static final String[] WEEKDAYS = {
    		I18n.format("weekday.monday"),
    		I18n.format("weekday.tuesday"),
    		I18n.format("weekday.wednesday"),
    		I18n.format("weekday.thursday"),
    		I18n.format("weekday.friday"),
    		I18n.format("weekday.saturday"),
    		I18n.format("weekday.sunday")
    };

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

        String[] timeStrings = getTimeStrings(mc);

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

            String[] timeStrings = getTimeStrings(mc);

            // Text **statisch, Weltorientiert**
            mc.fontRenderer.drawString(timeStrings[0], -mc.fontRenderer.getStringWidth(timeStrings[0]) / 2, -10, 0x14283B);
            mc.fontRenderer.drawString(timeStrings[1], -mc.fontRenderer.getStringWidth(timeStrings[1]) / 2, 0, 0x3b3b3b);
            mc.fontRenderer.drawString(timeStrings[2], -mc.fontRenderer.getStringWidth(timeStrings[2]) / 2, 10, 0x080808);

            GlStateManager.popMatrix();
        }
    }


    // ------------------ Hilfsmethode: Uhrzeit, Tag, Wochentag ------------------
    private String[] getTimeStrings(Minecraft mc) {
        long totalTicks = mc.world.getWorldTime();

        // Tick seit Mitternacht
        long ticksSinceMidnight = (totalTicks + 6000) % 24000;

        // Tage ab Mitternacht
        long days = (totalTicks + 6000) / 24000 + 1;

        // Wochentag
        int weekdayIndex = (int)((days - 1) % 7);
        String weekdayText = WEEKDAYS[weekdayIndex];

        // Tag-Text
        String dayText = "Tag " + days;

        // Uhrzeit berechnen
        int totalSeconds = (int)(ticksSinceMidnight * 3.6);
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds / 60) % 60;
        int seconds = totalSeconds % 60;
        String timeText = String.format("%02d:%02d:%02d", hours, minutes, seconds);

        return new String[]{weekdayText, dayText, timeText};
    }
}