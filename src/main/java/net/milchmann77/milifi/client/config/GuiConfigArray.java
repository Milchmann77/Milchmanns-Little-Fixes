package net.milchmann77.milifi.client.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Bearbeitet eine Liste (String[] oder int[]): ein Eingabefeld pro Eintrag, x entfernt,
 * Enter legt darunter einen neuen an, Pfeiltasten wechseln die Zeile. Leere Zeilen fallen
 * beim Uebernehmen weg. "Fertig" (oder Esc) uebernimmt, "Abbrechen" verwirft.
 */
@SideOnly(Side.CLIENT)
public class GuiConfigArray extends GuiScreen {

    private static final int ROW_H = 20;
    private static final int TOP = 38;
    private static final int ID_DEFAULT = 0;
    private static final int ID_CANCEL = 1;
    private static final int ID_DONE = 2;
    private static final int ID_ADD = 3;

    private final GuiScreen parent;
    private final ConfigEntry entry;
    private final List<GuiTextField> fields = new ArrayList<GuiTextField>();
    private final ScrollPane pane = new ScrollPane();
    private boolean loaded;
    private int listX;
    private int listW;
    private GuiButton done;

    GuiConfigArray(GuiScreen parent, ConfigEntry entry) {
        this.parent = parent;
        this.entry = entry;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        listW = Math.min(width - 40, 380);
        listX = (width - listW) / 2;
        int bw = Math.min(100, (width - 40) / 3);
        GuiButton def = addButton(new GuiButton(ID_DEFAULT, width / 2 - bw / 2 - 6 - bw, height - 26, bw, 20,
                ConfigTexts.gui("list_default")));
        def.enabled = entry.def != null;
        addButton(new GuiButton(ID_CANCEL, width / 2 - bw / 2, height - 26, bw, 20, ConfigTexts.gui("cancel")));
        done = addButton(new GuiButton(ID_DONE, width / 2 + bw / 2 + 6, height - 26, bw, 20, ConfigTexts.gui("done")));
        addButton(new GuiButton(ID_ADD, width / 2 - 60, height - 50, 120, 20, ConfigTexts.gui("list_add")));
        if (!loaded) {
            load(entry.pending);
            loaded = true;
        }
        pane.set(listX, TOP, listW, height - TOP - 56);
        relayout();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void load(Object value) {
        fields.clear();
        if (value instanceof String[]) {
            for (String s : (String[]) value) {
                fields.add(newField(s));
            }
        } else if (value instanceof int[]) {
            for (int i : (int[]) value) {
                fields.add(newField(Integer.toString(i)));
            }
        }
    }

    private GuiTextField newField(String text) {
        GuiTextField field = new GuiTextField(fields.size(), fontRenderer, 0, 0, listW - 46, 14);
        field.setMaxStringLength(1024);
        field.setText(text);
        field.setCursorPositionZero();
        field.setCanLoseFocus(true);
        return field;
    }

    private void relayout() {
        pane.contentHeight = fields.size() * ROW_H;
        pane.clamp();
        validate();
    }

    private boolean invalid(GuiTextField field) {
        return entry.kind == ConfigEntry.Kind.INT_LIST && !field.getText().trim().isEmpty()
                && entry.parseInt(field.getText()) == null;
    }

    private void validate() {
        boolean ok = true;
        for (GuiTextField field : fields) {
            boolean bad = invalid(field);
            field.setTextColor(bad ? ConfigDraw.INVALID : ConfigDraw.FIELD_TEXT);
            ok &= !bad;
        }
        if (done != null) {
            done.enabled = ok;
        }
    }

    /** Uebernimmt die Zeilen in den Eintrag (leere fallen weg). */
    private void apply() {
        List<String> values = new ArrayList<String>();
        for (GuiTextField field : fields) {
            if (!field.getText().trim().isEmpty()) {
                values.add(field.getText());
            }
        }
        if (entry.kind == ConfigEntry.Kind.STRING_LIST) {
            entry.pending = values.toArray(new String[values.size()]);
        } else {
            int[] numbers = new int[values.size()];
            for (int i = 0; i < numbers.length; i++) {
                numbers[i] = entry.parseInt(values.get(i)).intValue();
            }
            entry.pending = numbers;
        }
    }

    private int focusedIndex() {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).isFocused()) {
                return i;
            }
        }
        return -1;
    }

    private void focus(int index) {
        for (GuiTextField field : fields) {
            field.setFocused(false);
        }
        if (index >= 0 && index < fields.size()) {
            fields.get(index).setFocused(true);
            fields.get(index).setCursorPositionEnd();
            pane.reveal(index * ROW_H, ROW_H);
        }
    }

    private void insert(int index) {
        fields.add(index, newField(""));
        relayout();
        focus(index);
    }

    @Override
    public void updateScreen() {
        int i = focusedIndex();
        if (i >= 0) {
            fields.get(i).updateCursorCounter();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, TextFormatting.BOLD + ConfigTexts.label(entry), width / 2, 9, 0xFFFFFF);
        drawCenteredString(fontRenderer, ConfigTexts.gui("list_hint"), width / 2, 22, ConfigDraw.MUTED);

        Gui.drawRect(listX - 2, pane.top - 2, listX + listW + 2, pane.top + pane.height + 2, 0x60000000);
        pane.clip(mc);
        try {
            for (int i = 0; i < fields.size(); i++) {
                int y = pane.top + i * ROW_H - pane.scroll;
                if (y + ROW_H <= pane.top || y >= pane.top + pane.height) {
                    continue;
                }
                GuiTextField field = fields.get(i);
                String number = (i + 1) + ".";
                fontRenderer.drawString(number, listX + 19 - fontRenderer.getStringWidth(number), y + 6, ConfigDraw.MUTED);
                field.x = listX + 24;
                field.y = y + 3;
                field.width = listW - 46;
                field.drawTextBox();
                if (invalid(field)) {
                    int x0 = field.x - 1;
                    int x1 = field.x + field.width + 1;
                    Gui.drawRect(x0, y + 2, x1, y + 3, ConfigDraw.INVALID);
                    Gui.drawRect(x0, y + 17, x1, y + 18, ConfigDraw.INVALID);
                    Gui.drawRect(x0, y + 2, x0 + 1, y + 18, ConfigDraw.INVALID);
                    Gui.drawRect(x1 - 1, y + 2, x1, y + 18, ConfigDraw.INVALID);
                }
                int rx = listX + listW - 18;
                boolean over = pane.inside(mouseX, mouseY) && mouseX >= rx && mouseX < rx + 16
                        && mouseY >= y + 2 && mouseY < y + 18;
                ConfigDraw.button(fontRenderer, rx, y + 2, 16, 16, "\u00d7", over, over ? ConfigDraw.INVALID : ConfigDraw.TEXT);
            }
        } finally {
            ConfigDraw.unclip();
        }
        pane.drawBar(mouseX, mouseY);
        if (fields.isEmpty()) {
            drawCenteredString(fontRenderer, ConfigTexts.gui("empty"), width / 2, pane.top + 12, ConfigDraw.MUTED);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (mouseY < TOP - 4) {
            List<String> lines = new ArrayList<String>();
            lines.add(TextFormatting.YELLOW + ConfigTexts.label(entry));
            String summary = ConfigTexts.summary(entry);
            lines.add(TextFormatting.GRAY + (summary != null && !isShiftKeyDown() ? summary : entry.comment));
            ConfigDraw.tooltip(mc, lines, mouseX, mouseY, width, height);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        switch (button.id) {
            case ID_DEFAULT:
                load(entry.def);
                relayout();
                break;
            case ID_CANCEL:
                mc.displayGuiScreen(parent);
                break;
            case ID_DONE:
                apply();
                mc.displayGuiScreen(parent);
                break;
            case ID_ADD:
                insert(fields.size());
                break;
            default:
                break;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (done.enabled) {
                apply();
            }
            mc.displayGuiScreen(parent);
            return;
        }
        int i = focusedIndex();
        if (i < 0) {
            if (keyCode == Keyboard.KEY_TAB || keyCode == Keyboard.KEY_DOWN) {
                focus(0);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            insert(i + 1);
        } else if (keyCode == Keyboard.KEY_UP) {
            focus(Math.max(0, i - 1));
        } else if (keyCode == Keyboard.KEY_DOWN) {
            focus(Math.min(fields.size() - 1, i + 1));
        } else if (keyCode == Keyboard.KEY_TAB) {
            focus(Math.floorMod(i + (isShiftKeyDown() ? -1 : 1), fields.size()));
        } else if (fields.get(i).textboxKeyTyped(typedChar, keyCode)) {
            validate();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (pane.pressBar(mouseX, mouseY)) {
            focus(-1);
            return;
        }
        int hit = -1;
        if (pane.inside(mouseX, mouseY)) {
            int index = (mouseY - pane.top + pane.scroll) / ROW_H;
            if (index >= 0 && index < fields.size()) {
                hit = index;
            }
        }
        for (int i = 0; i < fields.size(); i++) {
            GuiTextField field = fields.get(i);
            if (i == hit) {
                field.x = listX + 24;
                field.y = pane.top + i * ROW_H - pane.scroll + 3;
                field.mouseClicked(mouseX, mouseY, mouseButton);
            } else {
                field.setFocused(false);
            }
        }
        if (hit >= 0 && mouseButton == 0) {
            int y = pane.top + hit * ROW_H - pane.scroll;
            int rx = listX + listW - 18;
            if (mouseX >= rx && mouseX < rx + 16 && mouseY >= y + 2 && mouseY < y + 18) {
                fields.remove(hit);
                relayout();
                ConfigDraw.click(mc);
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
        pane.wheel(Mouse.getEventDWheel(), ROW_H * 2);
    }
}
