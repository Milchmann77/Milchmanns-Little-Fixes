package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zeichnet den Tipp der Tips-Mod (Darkhax, 1.0.9) auf den Ladebildschirmen - an Stelle von TipsAPI.renderTip
 * (core/TipsLayoutTransformer), seit 17.12.2026.
 *
 * Tips setzt den Titel fest auf Hoehe "unten minus yOffset" (Standard 40) und den Text darunter, umbrochen auf die
 * halbe Bildschirmbreite. Ein Tipp mit mehr als zwei Zeilen lief so unten aus dem Bild. Jetzt ist der Block unten
 * buendig: Die letzte Zeile endet immer gleich weit ueber dem unteren Rand (yOffset - 3 Zeilen, mindestens MARGIN -
 * ein Tipp mit zwei Zeilen steht also genau wie bisher), laengere wachsen nach oben. Sonst alles wie bei Tips: Farben,
 * Abstand links (xOffset mal GUI-Massstab, wie Tips es rechnet), fetter Titel, eigener Titel nach "#SPLIT#".
 * Abgeschaltet (tipsAtBottom) zeichnet es genau wie Tips.
 */
@SideOnly(Side.CLIENT)
public final class TipsLayout {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** So weit (GUI-Pixel) endet die letzte Zeile mindestens ueber dem unteren Rand. */
    static final int MARGIN = 4;
    /** Eigener Titel eines Tipps: "Text#SPLIT#Titel" (wie bei Tips). */
    static final String SPLIT = "#SPLIT#";

    private static boolean failed;

    private TipsLayout() {
    }

    /** Der Tipp tip mit den Einstellungen der Tips-Mod (Config.xOffset, yOffset, titleColor, textColor). */
    public static void render(@Nullable String tip, int xOffset, int yOffset, int titleColor, int textColor) {
        if (tip == null) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            FontRenderer font = mc.fontRenderer;
            ScaledResolution res = new ScaledResolution(mc);
            int x = xOffset * res.getScaleFactor();
            String[] parts = tip.split(SPLIT);
            String title = TextFormatting.BOLD + (parts.length == 2 ? parts[1] : I18n.format("tips.gui.title"));
            String text = parts.length > 0 ? parts[0] : "";
            int wrap = res.getScaledWidth() / 2;
            int lines = font.listFormattedStringToWidth(text, wrap).size();
            boolean bottom = Milchmann77ConfigHandler.tipsAtBottom;
            int top = top(res.getScaledHeight(), yOffset, font.FONT_HEIGHT, lines, bottom);
            font.drawString(title, x, top, titleColor);
            font.drawSplitString(text, x, top + font.FONT_HEIGHT, wrap, textColor);
        } catch (RuntimeException e) {
            if (!failed) {
                failed = true;
                LOG.error("Tipps: Der Tipp liess sich nicht zeichnen.", e);
            }
        }
    }

    /**
     * Oberkante des Titels (GUI-Pixel) fuer einen Tipp mit lines Textzeilen: unten buendig - oder (bottom false) wie
     * bei Tips, height - yOffset.
     */
    static int top(int height, int yOffset, int lineHeight, int lines, boolean bottom) {
        if (!bottom) {
            return height - yOffset;
        }
        int margin = Math.max(MARGIN, yOffset - 3 * lineHeight);
        return height - margin - (Math.max(1, lines) + 1) * lineHeight;
    }
}
