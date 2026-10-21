package net.milchmann77.milifi.client;

import net.milchmann77.milifi.tileentity.TileEntityLightningRod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(Side.CLIENT)
public class LightningRodHUD {

    @SubscribeEvent
    public static void onRenderHUD(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.EXPERIENCE) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.objectMouseOver == null) return;

        RayTraceResult ray = mc.objectMouseOver;
        if (ray.typeOfHit != RayTraceResult.Type.BLOCK) return;

        BlockPos pos = ray.getBlockPos();
        if (mc.world == null) return;

        if (mc.world.getTileEntity(pos) instanceof TileEntityLightningRod) {
            TileEntityLightningRod rod = (TileEntityLightningRod) mc.world.getTileEntity(pos);
            long energy = rod.getEnergyStored();
            long max = 5_000_000_000L;

            float ratio = Math.min(1.0f, (float) energy / max);

            // Farbe berechnen: Grün -> Gelb -> Rot
            int r, g;
            if (ratio < 0.5f) {
                r = (int) (ratio * 2 * 255);
                g = 255;
            } else {
                r = 255;
                g = (int) ((1 - (ratio - 0.5f) * 2) * 255);
            }
            int b = 0;
            int color = (0xFF << 24) | (r << 16) | (g << 8) | b; // volle Alpha

            // Textbreite der größten Zahl ermitteln
            String maxText = max + " / " + max + " RF";
            int maxTextWidth = mc.fontRenderer.getStringWidth(maxText);

            // Balken über XP-Leiste
            ScaledResolution res = event.getResolution();
            int barWidth = (int) (maxTextWidth * ratio); // proportional
            int x = (res.getScaledWidth() / 2) - (maxTextWidth / 2);
            int y = res.getScaledHeight() - 60;

            // Hintergrund
            mc.ingameGUI.drawRect(x, y, x + maxTextWidth, y + 5, 0xFF555555);
            // Füllung
            mc.ingameGUI.drawRect(x, y, x + barWidth, y + 5, color);

            // Exakte Zahl bei Shift gedrückt
            if (mc.gameSettings.keyBindSneak.isKeyDown()) {
                String text = energy + " / " + max + " RF";
                int textWidth = mc.fontRenderer.getStringWidth(text);
                int textX = (res.getScaledWidth() / 2) - (textWidth / 2);
                int textY = y - 10;
                mc.fontRenderer.drawStringWithShadow(text, textX, textY, color);
            }
        }
    }
}
