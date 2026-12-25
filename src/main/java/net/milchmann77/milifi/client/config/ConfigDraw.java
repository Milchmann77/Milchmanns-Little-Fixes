package net.milchmann77.milifi.client.config;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.SoundEvents;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Farben und Zeichenhilfen des Einstellungsmenues. */
@SideOnly(Side.CLIENT)
final class ConfigDraw {

    static final int ACCENT = 0xFFE8A93A;
    static final int CHANGED = 0xFFFFE070;
    static final int INVALID = 0xFFFF6060;
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFA8A8A8;
    static final int DARK = 0xFF6A6A6A;
    static final int ON = 0xFF3C9A48;
    static final int OFF = 0xFF8A3434;
    static final int FIELD_TEXT = 0xFFE0E0E0;

    /** Farben und Hoehe der Tooltips wie bei Forge. */
    private static final int TIP_BACKGROUND = 0xF0100010;
    private static final int TIP_BORDER_TOP = 0x505000FF;
    private static final int TIP_BORDER_BOTTOM = 0x5028007F;
    private static final int TIP_Z = 300;
    private static final int TIP_MAX_WIDTH = 340;

    private ConfigDraw() {
    }

    /** Rechteck mit 1 Pixel Rand. */
    static void frame(int x, int y, int w, int h, int fill, int border) {
        Gui.drawRect(x, y, x + w, y + h, border);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    /** Flacher Knopf mit Text in der Mitte. */
    static void button(FontRenderer font, int x, int y, int w, int h, String text, boolean hover, int color) {
        frame(x, y, w, h, hover ? 0xFF3C3C3C : 0xFF262626, hover ? ACCENT : DARK);
        String shown = fit(font, text, w - 6);
        font.drawStringWithShadow(shown, x + (w - font.getStringWidth(shown)) / 2, y + (h - 8) / 2, color);
    }

    /** Schalter AN/AUS: farbige Flaeche mit hellem Knopf auf der Seite des Zustands. */
    static void toggle(FontRenderer font, int x, int y, int w, int h, boolean on, boolean hover, String text) {
        frame(x, y, w, h, on ? ON : OFF, hover ? ACCENT : (on ? 0xFF59C266 : 0xFFB05050));
        int knob = h - 4;
        int kx = on ? x + w - 2 - knob : x + 2;
        Gui.drawRect(kx, y + 2, kx + knob, y + 2 + knob, 0xFFEDEDED);
        Gui.drawRect(kx, y + 2 + knob - 1, kx + knob, y + 2 + knob, 0xFFB0B0B0);
        int textLeft = on ? x + 2 : x + 2 + knob;
        int textWidth = w - 4 - knob;
        String shown = fit(font, text, textWidth - 2);
        font.drawStringWithShadow(shown, textLeft + (textWidth - font.getStringWidth(shown)) / 2, y + (h - 8) / 2, TEXT);
    }

    /** Kuerzt einen Text mit "..." auf die Breite. */
    static String fit(FontRenderer font, String text, int width) {
        if (width <= 0) {
            return "";
        }
        if (font.getStringWidth(text) <= width) {
            return text;
        }
        String dots = "...";
        return font.trimStringToWidth(text, Math.max(0, width - font.getStringWidth(dots))) + dots;
    }

    /**
     * Tooltip im Aussehen von Forge, aber selbst gezeichnet. GuiUtils.drawHoveringText schickt
     * RenderTooltipEvents an alle Mods, und Betweenlands liest darin bei gedrueckter Umschalttaste
     * die Welt aus - im Hauptmenue gibt es keine, das Spiel stuerzte ab. Ohne diese Ereignisse
     * greift kein anderer Mod in die Tooltips des Menues. Ist der Text zu hoch fuer den
     * Bildschirm, wird er breiter umbrochen.
     */
    static void tooltip(Minecraft mc, List<String> lines, int mouseX, int mouseY, int screenW, int screenH) {
        if (lines.isEmpty()) {
            return;
        }
        FontRenderer font = mc.fontRenderer;
        int max = Math.min(screenW - 24, TIP_MAX_WIDTH);
        int[] title = new int[1];
        List<String> shown = wrap(font, lines, max, title);
        if (tipHeight(shown.size(), title[0]) + 8 > screenH && screenW - 16 > max) {
            shown = wrap(font, lines, screenW - 16, title);
        }
        int w = 0;
        for (String line : shown) {
            w = Math.max(w, font.getStringWidth(line));
        }
        int h = tipHeight(shown.size(), title[0]);
        int x = mouseX + 12;
        if (x + w + 4 > screenW) {
            x = mouseX - 16 - w;
        }
        x = Math.max(4, Math.min(x, screenW - w - 4));
        int y = Math.max(4, Math.min(mouseY - 12, screenH - h - 4));

        GlStateManager.disableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        int bg = TIP_BACKGROUND;
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y - 4, x + w + 3, y - 3, bg, bg);
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y + h + 3, x + w + 3, y + h + 4, bg, bg);
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y - 3, x + w + 3, y + h + 3, bg, bg);
        GuiUtils.drawGradientRect(TIP_Z, x - 4, y - 3, x - 3, y + h + 3, bg, bg);
        GuiUtils.drawGradientRect(TIP_Z, x + w + 3, y - 3, x + w + 4, y + h + 3, bg, bg);
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y - 2, x - 2, y + h + 2, TIP_BORDER_TOP, TIP_BORDER_BOTTOM);
        GuiUtils.drawGradientRect(TIP_Z, x + w + 2, y - 2, x + w + 3, y + h + 2, TIP_BORDER_TOP, TIP_BORDER_BOTTOM);
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y - 3, x + w + 3, y - 2, TIP_BORDER_TOP, TIP_BORDER_TOP);
        GuiUtils.drawGradientRect(TIP_Z, x - 3, y + h + 2, x + w + 3, y + h + 3, TIP_BORDER_BOTTOM, TIP_BORDER_BOTTOM);
        int lineY = y;
        for (int i = 0; i < shown.size(); i++) {
            font.drawStringWithShadow(shown.get(i), x, lineY, TEXT);
            lineY += i + 1 == title[0] ? 12 : 10;
        }
        GlStateManager.enableLighting();
        GlStateManager.enableDepth();
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableRescaleNormal();
    }

    /** Bricht jede Zeile auf die Breite um; title[0] = so viele Zeilen hat die erste (der Titel). */
    static List<String> wrap(FontRenderer font, List<String> lines, int width, int[] title) {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < lines.size(); i++) {
            List<String> parts = font.listFormattedStringToWidth(lines.get(i), Math.max(40, width));
            if (i == 0) {
                title[0] = parts.size();
            }
            out.addAll(parts);
        }
        return out;
    }

    /** Hoehe des Textes: 10 Pixel je Zeile, 2 Pixel Abstand unter dem Titel. */
    static int tipHeight(int lines, int title) {
        return 8 + (lines - 1) * 10 + (lines > title ? 2 : 0);
    }

    /** Zeichnen nur innerhalb des Rechtecks (GUI-Koordinaten). */
    static void clip(Minecraft mc, int x, int y, int w, int h) {
        int scale = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, Math.max(0, w) * scale, Math.max(0, h) * scale);
    }

    static void unclip() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    static void click(Minecraft mc) {
        mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
