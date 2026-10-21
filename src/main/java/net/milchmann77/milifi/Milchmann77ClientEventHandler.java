package net.milchmann77.milifi;

import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber
public class Milchmann77ClientEventHandler {
	
	/*@SubscribeEvent
	public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
	    if (event.getType() != RenderGameOverlayEvent.ElementType.EXPERIENCE) return;

	    Minecraft mc = Minecraft.getMinecraft();
	    if (mc.player == null || mc.world == null) return;

	    boolean hasClock =
	            mc.player.getHeldItem(EnumHand.MAIN_HAND).getItem() == Items.CLOCK ||
	            mc.player.getHeldItem(EnumHand.OFF_HAND).getItem() == Items.CLOCK;

	    if (!hasClock) return;

	    long time = mc.world.getWorldTime() % 24000;
	    int totalSeconds = (int) (time * 3.6);

	    int s = totalSeconds % 60;
	    int m = (totalSeconds / 60) % 60;
	    int h = (totalSeconds / 3600 + 6) % 24;

	    String text = String.format("%02d:%02d:%02d", h, m, s);

	    int x = event.getResolution().getScaledWidth() / 2
	                - mc.fontRenderer.getStringWidth(text) / 2;
	    int y = event.getResolution().getScaledHeight() - Milchmann77ConfigHandler.clockStringOffset;

	    mc.fontRenderer.drawStringWithShadow(text, x, y, 0xFFFFFF);
	}*/
}