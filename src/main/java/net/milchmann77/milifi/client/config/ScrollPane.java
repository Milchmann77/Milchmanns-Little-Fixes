package net.milchmann77.milifi.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Ein rollbarer Bereich: Ausschnitt (left/top/width/height), Hoehe des Inhalts, Rollposition
 * und eine Bildlaufleiste rechts daneben, die man ziehen kann.
 */
@SideOnly(Side.CLIENT)
final class ScrollPane {

    int left;
    int top;
    int width;
    int height;
    int contentHeight;
    int scroll;
    private boolean dragging;
    private int dragOffset;

    void set(int left, int top, int width, int height) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = Math.max(0, height);
        clamp();
    }

    int maxScroll() {
        return Math.max(0, contentHeight - height);
    }

    void clamp() {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    boolean inside(int x, int y) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    /** Mausrad: dwheel > 0 rollt nach oben. */
    void wheel(int dwheel, int step) {
        if (dwheel != 0) {
            scroll -= Integer.signum(dwheel) * step;
            clamp();
        }
    }

    /** Rollt so, dass der Bereich y..y+h des Inhalts sichtbar ist. */
    void reveal(int y, int h) {
        if (y < scroll) {
            scroll = y;
        } else if (y + h > scroll + height) {
            scroll = y + h - height;
        }
        clamp();
    }

    boolean barVisible() {
        return contentHeight > height && height > 0;
    }

    private int barX() {
        return left + width + 3;
    }

    private int thumbHeight() {
        return Math.max(12, (int) ((long) height * height / Math.max(1, contentHeight)));
    }

    private int thumbY() {
        int range = height - thumbHeight();
        return top + (maxScroll() == 0 ? 0 : (int) ((long) range * scroll / maxScroll()));
    }

    /** Klick auf die Bildlaufleiste: true, wenn sie getroffen wurde (dann wird gezogen). */
    boolean pressBar(int x, int y) {
        if (!barVisible() || x < barX() - 2 || x > barX() + 6 || y < top || y >= top + height) {
            return false;
        }
        int ty = thumbY();
        int th = thumbHeight();
        dragOffset = y >= ty && y < ty + th ? y - ty : th / 2;
        dragging = true;
        drag(y);
        return true;
    }

    void drag(int y) {
        if (!dragging) {
            return;
        }
        int range = height - thumbHeight();
        if (range > 0) {
            scroll = (int) ((long) (y - dragOffset - top) * maxScroll() / range);
            clamp();
        }
    }

    boolean dragging() {
        return dragging;
    }

    void release() {
        dragging = false;
    }

    void drawBar(int mouseX, int mouseY) {
        if (!barVisible()) {
            return;
        }
        int x = barX();
        Gui.drawRect(x, top, x + 4, top + height, 0x50000000);
        int ty = thumbY();
        boolean hover = dragging || mouseX >= x - 2 && mouseX <= x + 6 && mouseY >= ty && mouseY < ty + thumbHeight();
        Gui.drawRect(x, ty, x + 4, ty + thumbHeight(), hover ? 0xFFE0E0E0 : 0xFF909090);
        Gui.drawRect(x + 3, ty, x + 4, ty + thumbHeight(), hover ? 0xFFA0A0A0 : 0xFF606060);
    }

    void clip(Minecraft mc) {
        ConfigDraw.clip(mc, left, top, width, height);
    }
}
