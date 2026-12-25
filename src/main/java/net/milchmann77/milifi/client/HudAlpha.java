package net.milchmann77.milifi.client;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Durstleiste von Tough As Nails war manchmal schwarz hinterlegt.
 *
 * TAN zeichnet sie in RenderGameOverlayEvent.Pre fuer AIR und setzt dabei
 * selbst keinen Zeichenzustand. Blending ist dort aus - Minecrafts Leisten
 * davor (Leben, Ruestung, Hunger) schalten es am Ende ab. Dass die
 * durchsichtigen Pixel um die Tropfen trotzdem nicht zu sehen sind, macht der
 * Alpha-Test - und den schaltet erst das Fadenkreuz wieder ein
 * (GuiIngame.renderAttackIndicator). Das zeichnet Minecraft aber nur in der
 * Ich-Ansicht ohne F3-Bildschirm.
 *
 * Davor zeichnet die Schnellleiste ihre Gegenstaende, und RenderItem schaltet
 * nach jedem den Alpha-Test ab (renderItemModelIntoGUI); nur ein
 * Haltbarkeitsbalken schaltet ihn danach wieder ein. In der Ansicht von hinten
 * oder vorn (F5), mit F3 oder als Zuschauer bleibt er also aus, wenn der
 * letzte Gegenstand der Leiste keinen Balken hat. Die durchsichtigen Pixel der
 * Tropfen (in TANs overlay.png schwarz mit Alpha 0) landen dann schwarz auf
 * dem Bildschirm - die ganze Leiste ist schwarz hinterlegt.
 *
 * Hier wird der Alpha-Test vor allen anderen fuer AIR wieder eingeschaltet,
 * wie es in der Ich-Ansicht ohnehin ist. Halbdurchsichtige Pixel haben die
 * Tropfen nicht, sie sehen also genau so aus wie in der Ich-Ansicht.
 */
@SideOnly(Side.CLIENT)
public final class HudAlpha {

    private HudAlpha() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPreOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.AIR) {
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        }
    }
}
