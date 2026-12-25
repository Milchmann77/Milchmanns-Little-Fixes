package net.milchmann77.milifi.client.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Startseite des Einstellungsmenues: Suche und Kacheln fuer die Kategorien. Aenderungen
 * sammeln sich ueber alle Seiten; "Fertig" (oder Esc) speichert, "Abbrechen" verwirft.
 */
@SideOnly(Side.CLIENT)
public class GuiConfigHome extends GuiScreen {

    private static final int TILE_H = 30;
    private static final int GAP = 5;
    private static final int TOP = 56;
    private static final int ID_CANCEL = 0;
    private static final int ID_DONE = 1;

    private final GuiScreen parent;
    final ConfigModel model;
    private final ScrollPane pane = new ScrollPane();
    private GuiTextField search;
    private int cols;
    private int tileW;
    private ConfigModel.CategoryView hovered;

    public GuiConfigHome(GuiScreen parent) {
        this.parent = parent;
        this.model = new ConfigModel();
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        int bw = Math.min(120, (width - 30) / 2);
        addButton(new GuiButton(ID_CANCEL, width / 2 - bw - 4, height - 26, bw, 20, ConfigTexts.gui("cancel")));
        addButton(new GuiButton(ID_DONE, width / 2 + 4, height - 26, bw, 20, ConfigTexts.gui("done")));

        int sw = Math.min(220, width - 40);
        search = new GuiTextField(2, fontRenderer, (width - sw) / 2, 36, sw, 12);
        search.setMaxStringLength(64);
        search.setFocused(true);
        search.setCanLoseFocus(true);

        int avail = width - 30;
        cols = avail >= 3 * 140 + 2 * GAP ? 3 : avail >= 2 * 130 + GAP ? 2 : 1;
        tileW = Math.min(180, (avail - (cols - 1) * GAP) / cols);
        int gridW = cols * tileW + (cols - 1) * GAP;
        int rows = (model.categories.size() + cols - 1) / cols;
        pane.contentHeight = rows * (TILE_H + GAP) - GAP;
        pane.set((width - gridW) / 2, TOP, gridW, height - TOP - 34);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, TextFormatting.BOLD + ConfigTexts.gui("title"), width / 2, 10, 0xFFFFFF);
        String sub = ConfigTexts.gui("version", Milchmann77Constants.VERSION);
        int changed = model.changedCount();
        if (changed > 0) {
            sub += TextFormatting.DARK_GRAY + "  |  " + TextFormatting.YELLOW
                    + ConfigTexts.gui(changed == 1 ? "unsaved_one" : "unsaved", changed);
        }
        drawCenteredString(fontRenderer, sub, width / 2, 22, ConfigDraw.MUTED);

        search.drawTextBox();
        if (search.getText().isEmpty()) {
            fontRenderer.drawString(ConfigTexts.gui("search"), search.x + 4, search.y + 2, 0xFF707070);
        }

        hovered = null;
        pane.clip(mc);
        try {
            for (int i = 0; i < model.categories.size(); i++) {
                ConfigModel.CategoryView category = model.categories.get(i);
                int x = tileX(i);
                int y = tileY(i);
                if (y + TILE_H < pane.top || y > pane.top + pane.height) {
                    continue;
                }
                boolean hover = !pane.dragging() && pane.inside(mouseX, mouseY)
                        && mouseX >= x && mouseX < x + tileW && mouseY >= y && mouseY < y + TILE_H;
                if (hover) {
                    hovered = category;
                }
                drawTile(category, x, y, hover);
            }
        } finally {
            ConfigDraw.unclip();
        }
        pane.drawBar(mouseX, mouseY);

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (hovered != null) {
            List<String> lines = new ArrayList<String>();
            lines.add(TextFormatting.YELLOW + ConfigTexts.category(hovered.id));
            String desc = ConfigTexts.categoryDesc(hovered.id);
            if (desc != null) {
                lines.add(TextFormatting.GRAY + desc);
            }
            ConfigDraw.tooltip(mc, lines, mouseX, mouseY, width, height);
        }
    }

    private int tileX(int index) {
        return pane.left + (index % cols) * (tileW + GAP);
    }

    private int tileY(int index) {
        return pane.top + (index / cols) * (TILE_H + GAP) - pane.scroll;
    }

    private void drawTile(ConfigModel.CategoryView category, int x, int y, boolean hover) {
        int changed = category.changed();
        ConfigDraw.frame(x, y, tileW, TILE_H, hover ? 0xC0383838 : 0xA0141414,
                hover ? ConfigDraw.ACCENT : changed > 0 ? 0xC0C8A040 : 0x50FFFFFF);
        ConfigIcons.draw(mc, category.icon, x + 7, y + (TILE_H - 16) / 2);
        int textX = x + 30;
        int textW = tileW - 36;
        int nameW = textW;
        if (changed > 0) {
            // gelbes Abzeichen oben rechts: so viele Einstellungen sind geaendert
            String number = Integer.toString(changed);
            int bw = fontRenderer.getStringWidth(number) + 6;
            int bx = x + tileW - bw - 3;
            Gui.drawRect(bx, y + 3, bx + bw, y + 13, ConfigDraw.CHANGED);
            fontRenderer.drawString(number, bx + 3, y + 4, 0xFF202020);
            nameW -= bw + 2;
        }
        fontRenderer.drawStringWithShadow(ConfigDraw.fit(fontRenderer, ConfigTexts.category(category.id), nameW),
                textX, y + 6, hover ? ConfigDraw.ACCENT : ConfigDraw.TEXT);
        int size = category.size();
        String count = changed > 0 ? ConfigTexts.gui("changed", changed)
                : ConfigTexts.gui(size == 1 ? "count_one" : "count", size);
        fontRenderer.drawString(ConfigDraw.fit(fontRenderer, count, textW), textX, y + 17,
                changed > 0 ? ConfigDraw.CHANGED : ConfigDraw.MUTED);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_DONE) {
            saveAndClose();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            saveAndClose();
            return;
        }
        if (!search.isFocused() && ChatAllowedCharacters.isAllowedCharacter(typedChar) && typedChar != ' ') {
            search.setFocused(true);
        }
        if (search.isFocused() && search.textboxKeyTyped(typedChar, keyCode)) {
            if (!search.getText().trim().isEmpty()) {
                String query = search.getText();
                search.setText("");
                mc.displayGuiScreen(new GuiConfigList(this, model, null, query));
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        search.mouseClicked(mouseX, mouseY, mouseButton);
        if (pane.pressBar(mouseX, mouseY)) {
            return;
        }
        if (mouseButton == 0 && pane.inside(mouseX, mouseY)) {
            for (int i = 0; i < model.categories.size(); i++) {
                int x = tileX(i);
                int y = tileY(i);
                if (mouseX >= x && mouseX < x + tileW && mouseY >= y && mouseY < y + TILE_H) {
                    ConfigDraw.click(mc);
                    mc.displayGuiScreen(new GuiConfigList(this, model, model.categories.get(i), ""));
                    return;
                }
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        pane.release();
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        pane.drag(mouseY);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        pane.wheel(Mouse.getEventDWheel(), TILE_H + GAP);
    }

    /** Speichert alle Aenderungen und schliesst das Menue (mit Hinweis, wenn ein Neustart noetig ist). */
    void saveAndClose() {
        List<ConfigEntry> restart = model.save();
        mc.displayGuiScreen(restart.isEmpty() ? parent : new GuiConfigRestart(parent, restart));
    }
}
