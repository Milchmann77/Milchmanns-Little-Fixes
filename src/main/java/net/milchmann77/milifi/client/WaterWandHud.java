package net.milchmann77.milifi.client;

import net.milchmann77.milifi.item.ItemWaterWand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Ueber der Hotbar, solange man den Wasserstab haelt: wie viele Eimer er
 * gespeichert hat - in Wasserblau, der Farbe von Wasser in Minecraft.
 */
@SideOnly(Side.CLIENT)
public class WaterWandHud {

    /** Die Wasserfarbe von Minecraft (Ebene, Fluss). */
    static final int WATER_BLUE = 0x3F76E4;

    /** Abstand vom unteren Bildrand - ueber dem Namen des gehaltenen Gegenstands. */
    static final int OFFSET_Y = 70;

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.gameSettings.hideGUI) {
            return;
        }
        ItemStack wand = held(player);
        if (wand.isEmpty()) {
            return;
        }
        String text = ItemWaterWand.hasEvertide(player)
                ? I18n.format("item.water_wand.hud.endless", ItemWaterWand.buckets(ItemWaterWand.CAPACITY_MB))
                : I18n.format("item.water_wand.hud", ItemWaterWand.buckets(ItemWaterWand.water(wand)),
                        ItemWaterWand.buckets(ItemWaterWand.CAPACITY_MB));
        FontRenderer font = mc.fontRenderer;
        int x = event.getResolution().getScaledWidth() / 2 - font.getStringWidth(text) / 2;
        int y = event.getResolution().getScaledHeight() - OFFSET_Y;
        font.drawStringWithShadow(text, x, y, WATER_BLUE);
    }

    private static ItemStack held(EntityPlayer player) {
        ItemStack main = player.getHeldItemMainhand();
        if (!main.isEmpty() && main.getItem() instanceof ItemWaterWand) {
            return main;
        }
        ItemStack off = player.getHeldItemOffhand();
        if (!off.isEmpty() && off.getItem() instanceof ItemWaterWand) {
            return off;
        }
        return ItemStack.EMPTY;
    }
}
