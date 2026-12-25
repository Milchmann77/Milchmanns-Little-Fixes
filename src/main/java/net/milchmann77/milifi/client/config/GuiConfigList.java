package net.milchmann77.milifi.client.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Liste der Einstellungen einer Kategorie - oder aller Kategorien, wenn man von der
 * Startseite aus sucht. Jede Zeile: Symbol, Name, Bedienelement (Schalter, Auswahl,
 * Eingabefeld oder Listen-Knopf) und ein Knopf, der auf den Standard zuruecksetzt.
 * Tooltip ueber dem Namen: Beschreibung, Standard, Bereich, Neustart; Shift zeigt den
 * ausfuehrlichen englischen Text. Rechtsklick auf den Namen verwirft die Aenderung.
 */
@SideOnly(Side.CLIENT)
public class GuiConfigList extends GuiScreen {

    private static final int HEADER_H = 20;
    private static final int ROW_H = 22;
    private static final int CONTROL_W = 104;
    private static final int TOGGLE_W = 58;
    private static final int RESET_W = 16;
    private static final int TOP = 46;
    private static final int ID_BACK = 0;
    private static final int ID_DONE = 1;
    /** Laengster Standardwert, der im Tooltip ganz gezeigt wird. */
    private static final int MAX_VALUE_TEXT = 160;

    private final GuiConfigHome home;
    private final ConfigModel model;
    /** null: Suche ueber alle Kategorien. */
    private final ConfigModel.CategoryView category;
    private final String initialQuery;
    private final ScrollPane pane = new ScrollPane();
    private final List<Row> rows = new ArrayList<Row>();
    private GuiTextField search;
    private int listX;
    private int listW;

    private static final class Row {
        /** Ueberschrift; null bei einer Einstellung. */
        final String title;
        final String icon;
        final ConfigEntry entry;
        GuiTextField field;
        int y;
        boolean stripe;

        Row(String title, String icon, ConfigEntry entry) {
            this.title = title;
            this.icon = icon;
            this.entry = entry;
        }

        int height() {
            return entry == null ? HEADER_H : ROW_H;
        }
    }

    GuiConfigList(GuiConfigHome home, ConfigModel model, ConfigModel.CategoryView category, String query) {
        this.home = home;
        this.model = model;
        this.category = category;
        this.initialQuery = query == null ? "" : query;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        int bw = Math.min(120, (width - 30) / 2);
        addButton(new GuiButton(ID_BACK, width / 2 - bw - 4, height - 26, bw, 20, ConfigTexts.gui("back")));
        addButton(new GuiButton(ID_DONE, width / 2 + 4, height - 26, bw, 20, ConfigTexts.gui("done")));

        listW = Math.min(width - 24, 470);
        listX = (width - listW) / 2;
        int sw = Math.min(220, listW);
        String text = search != null ? search.getText() : initialQuery;
        boolean focus = search != null ? search.isFocused() : category == null;
        search = new GuiTextField(2, fontRenderer, (width - sw) / 2, 28, sw, 12);
        search.setMaxStringLength(64);
        search.setText(text);
        search.setFocused(focus);
        search.setCanLoseFocus(true);

        pane.set(listX, TOP, listW, height - TOP - 34);
        rebuild();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
        Row focused = focusedRow();
        if (focused != null) {
            focused.field.updateCursorCounter();
        }
    }

    /** Baut die Zeilen nach Kategorie und Suchbegriff neu auf. */
    private void rebuild() {
        String focusedKey = null;
        Row focused = focusedRow();
        if (focused != null) {
            focusedKey = focused.entry.key;
        }
        rows.clear();
        String[] words = words(search.getText());
        List<ConfigModel.CategoryView> categories = category != null
                ? Collections.singletonList(category) : model.categories;
        int y = 0;
        int id = 10;
        int stripe = 0;
        for (ConfigModel.CategoryView c : categories) {
            for (ConfigModel.SectionView s : c.sections) {
                List<ConfigEntry> hits = new ArrayList<ConfigEntry>();
                for (ConfigEntry e : s.entries) {
                    if (matches(e, c, s, words)) {
                        hits.add(e);
                    }
                }
                if (hits.isEmpty()) {
                    continue;
                }
                String title;
                if (category != null) {
                    title = ConfigTexts.section(s.id);
                } else if (s.id.isEmpty()) {
                    title = ConfigTexts.category(c.id);
                } else {
                    title = ConfigTexts.category(c.id) + " \u00bb " + ConfigTexts.section(s.id);
                }
                if (!title.isEmpty()) {
                    Row header = new Row(title, s.id.isEmpty() ? c.icon : s.icon, null);
                    header.y = y;
                    y += HEADER_H;
                    rows.add(header);
                }
                for (ConfigEntry e : hits) {
                    Row row = new Row(null, e.icon, e);
                    if (e.isTextKind()) {
                        GuiTextField field = new GuiTextField(id++, fontRenderer, 0, 0, CONTROL_W - 2, 14);
                        field.setMaxStringLength(e.kind == ConfigEntry.Kind.STRING ? 1024 : 40);
                        field.setText(e.editText());
                        field.setCursorPositionZero();
                        field.setCanLoseFocus(true);
                        field.setFocused(e.key.equals(focusedKey));
                        row.field = field;
                        color(row);
                    }
                    row.y = y;
                    row.stripe = (stripe++ & 1) == 1;
                    y += ROW_H;
                    rows.add(row);
                }
            }
        }
        pane.contentHeight = y;
        pane.clamp();
    }

    private static String[] words(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        return q.isEmpty() ? new String[0] : q.split("\\s+");
    }

    private static boolean matches(ConfigEntry e, ConfigModel.CategoryView c, ConfigModel.SectionView s, String[] words) {
        if (words.length == 0) {
            return true;
        }
        String summary = ConfigTexts.summary(e);
        String text = (ConfigTexts.label(e) + '\n' + e.name + '\n' + e.key + '\n' + (summary == null ? "" : summary)
                + '\n' + e.comment + '\n' + ConfigTexts.category(c.id) + '\n' + ConfigTexts.section(s.id))
                .toLowerCase(Locale.ROOT);
        for (String word : words) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static void color(Row row) {
        ConfigEntry e = row.entry;
        row.field.setTextColor(e.invalid ? ConfigDraw.INVALID : e.isChanged() ? ConfigDraw.CHANGED : ConfigDraw.FIELD_TEXT);
    }

    /** Eingabefeld nach einer Aenderung von aussen (Zuruecksetzen) neu fuellen. */
    private static void refresh(Row row) {
        if (row.field != null) {
            row.field.setText(row.entry.editText());
            row.field.setCursorPositionZero();
            color(row);
        }
    }

    private int resetX() {
        return listX + listW - RESET_W - 4;
    }

    private int controlX() {
        return resetX() - 4 - CONTROL_W;
    }

    private int rowTop(Row row) {
        return pane.top + row.y - pane.scroll;
    }

    private Row rowAt(int mouseY) {
        int y = mouseY - pane.top + pane.scroll;
        for (Row row : rows) {
            if (y >= row.y && y < row.y + row.height()) {
                return row;
            }
        }
        return null;
    }

    private Row focusedRow() {
        for (Row row : rows) {
            if (row.field != null && row.field.isFocused()) {
                return row;
            }
        }
        return null;
    }

    private void unfocusFields(Row keep) {
        for (Row row : rows) {
            if (row.field != null && row != keep) {
                row.field.setFocused(false);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = TextFormatting.BOLD + (category != null ? ConfigTexts.category(category.id)
                : ConfigTexts.gui("search_title"));
        int iconSpace = category != null ? 20 : 0;
        int titleX = (width - fontRenderer.getStringWidth(title) - iconSpace) / 2 + iconSpace;
        if (category != null) {
            ConfigIcons.draw(mc, category.icon, titleX - 20, 5);
        }
        fontRenderer.drawStringWithShadow(title, titleX, 9, ConfigDraw.TEXT);

        search.drawTextBox();
        if (search.getText().isEmpty()) {
            fontRenderer.drawString(ConfigTexts.gui(category != null ? "filter" : "search"),
                    search.x + 4, search.y + 2, 0xFF707070);
        }

        Gui.drawRect(listX - 2, pane.top - 2, listX + listW + 2, pane.top + pane.height + 2, 0x60000000);
        Row hoverRow = null;
        pane.clip(mc);
        try {
            for (Row row : rows) {
                int y = rowTop(row);
                if (y + row.height() <= pane.top || y >= pane.top + pane.height) {
                    continue;
                }
                if (row.entry == null) {
                    drawHeader(row, y);
                } else {
                    boolean hover = !pane.dragging() && pane.inside(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW_H;
                    drawEntry(row, y, hover, mouseX, mouseY);
                    if (hover) {
                        hoverRow = row;
                    }
                }
            }
        } finally {
            ConfigDraw.unclip();
        }
        pane.drawBar(mouseX, mouseY);
        if (rows.isEmpty()) {
            drawCenteredString(fontRenderer, ConfigTexts.gui("no_results"), width / 2, pane.top + 16, ConfigDraw.MUTED);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (hoverRow != null) {
            tooltip(hoverRow, mouseX, mouseY);
        }
    }

    private void drawHeader(Row row, int y) {
        ConfigIcons.draw(mc, row.icon, listX + 4, y + 2);
        String text = ConfigDraw.fit(fontRenderer, row.title, listW - 32);
        fontRenderer.drawStringWithShadow(text, listX + 25, y + 6, ConfigDraw.ACCENT);
        int lineX = listX + 25 + fontRenderer.getStringWidth(text) + 6;
        if (lineX < listX + listW - 6) {
            Gui.drawRect(lineX, y + 10, listX + listW - 6, y + 11, 0x70E8A93A);
        }
    }

    private void drawEntry(Row row, int y, boolean hover, int mouseX, int mouseY) {
        ConfigEntry e = row.entry;
        if (hover) {
            Gui.drawRect(listX, y, listX + listW, y + ROW_H, 0x28FFFFFF);
        } else if (row.stripe) {
            Gui.drawRect(listX, y, listX + listW, y + ROW_H, 0x12FFFFFF);
        }
        if (e.isChanged() || e.invalid) {
            Gui.drawRect(listX, y + 2, listX + 2, y + ROW_H - 2, e.invalid ? ConfigDraw.INVALID : ConfigDraw.CHANGED);
        }
        ConfigIcons.draw(mc, e.icon, listX + 5, y + 3);

        int cx = controlX();
        int cy = y + 3;
        int labelX = listX + 26;
        String label = ConfigDraw.fit(fontRenderer, ConfigTexts.label(e), cx - labelX - 6);
        int color = e.invalid ? ConfigDraw.INVALID : e.isChanged() ? ConfigDraw.CHANGED : ConfigDraw.TEXT;
        fontRenderer.drawStringWithShadow(label, labelX, y + 7, color);

        boolean overControl = hover && mouseX >= cx && mouseX < cx + CONTROL_W && mouseY >= cy && mouseY < cy + 16;
        switch (e.kind) {
            case BOOL: {
                boolean on = Boolean.TRUE.equals(e.pending);
                int tx = cx + CONTROL_W - TOGGLE_W;
                boolean overToggle = overControl && mouseX >= tx;
                ConfigDraw.toggle(fontRenderer, tx, cy, TOGGLE_W, 16, on, overToggle, ConfigTexts.gui(on ? "on" : "off"));
                break;
            }
            case CHOICE:
            case ENUM: {
                ConfigDraw.frame(cx, cy, CONTROL_W, 16, overControl ? 0xFF3C3C3C : 0xFF262626,
                        overControl ? ConfigDraw.ACCENT : ConfigDraw.DARK);
                boolean left = overControl && mouseX < cx + CONTROL_W / 2;
                fontRenderer.drawString("<", cx + 4, cy + 4, left ? ConfigDraw.ACCENT : ConfigDraw.MUTED);
                fontRenderer.drawString(">", cx + CONTROL_W - 9, cy + 4,
                        overControl && !left ? ConfigDraw.ACCENT : ConfigDraw.MUTED);
                String value = ConfigDraw.fit(fontRenderer, ConfigTexts.choice(e, e.pending), CONTROL_W - 26);
                fontRenderer.drawStringWithShadow(value, cx + (CONTROL_W - fontRenderer.getStringWidth(value)) / 2,
                        cy + 4, e.isChanged() ? ConfigDraw.CHANGED : ConfigDraw.TEXT);
                break;
            }
            case STRING_LIST:
            case INT_LIST: {
                int n = e.kind == ConfigEntry.Kind.STRING_LIST ? ((String[]) e.pending).length : ((int[]) e.pending).length;
                ConfigDraw.button(fontRenderer, cx, cy, CONTROL_W, 16, ConfigTexts.gui(n == 1 ? "list_one" : "list", n),
                        overControl, e.isChanged() ? ConfigDraw.CHANGED : ConfigDraw.TEXT);
                break;
            }
            default: {
                row.field.x = cx + 1;
                row.field.y = cy + 1;
                row.field.drawTextBox();
                if (e.invalid) {
                    Gui.drawRect(cx, cy, cx + CONTROL_W, cy + 1, ConfigDraw.INVALID);
                    Gui.drawRect(cx, cy + 15, cx + CONTROL_W, cy + 16, ConfigDraw.INVALID);
                    Gui.drawRect(cx, cy, cx + 1, cy + 16, ConfigDraw.INVALID);
                    Gui.drawRect(cx + CONTROL_W - 1, cy, cx + CONTROL_W, cy + 16, ConfigDraw.INVALID);
                }
                break;
            }
        }

        if (!e.isDefault()) {
            int rx = resetX();
            boolean overReset = hover && mouseX >= rx && mouseX < rx + RESET_W && mouseY >= cy && mouseY < cy + 16;
            ConfigDraw.button(fontRenderer, rx, cy, RESET_W, 16, "\u21ba", overReset,
                    overReset ? ConfigDraw.ACCENT : ConfigDraw.TEXT);
        }
    }

    private void tooltip(Row row, int mouseX, int mouseY) {
        ConfigEntry e = row.entry;
        int cy = rowTop(row) + 3;
        boolean inControlY = mouseY >= cy && mouseY < cy + 16;
        int rx = resetX();
        List<String> lines = new ArrayList<String>();
        if (inControlY && mouseX >= rx && mouseX < rx + RESET_W) {
            if (!e.isDefault()) {
                lines.add(TextFormatting.YELLOW + ConfigTexts.gui("reset"));
                lines.add(TextFormatting.GOLD + ConfigTexts.gui("default", shown(e, e.def)));
            }
        } else if (inControlY && mouseX >= controlX() && mouseX < controlX() + CONTROL_W) {
            if (e.invalid) {
                lines.add(TextFormatting.RED + ConfigTexts.gui("invalid"));
                lines.add(TextFormatting.GRAY + rangeText(e));
            } else if (e.kind == ConfigEntry.Kind.CHOICE || e.kind == ConfigEntry.Kind.ENUM) {
                lines.add(TextFormatting.GRAY + ConfigTexts.gui("choice_hint"));
            } else if (e.isListKind()) {
                lines.add(TextFormatting.GRAY + shown(e, e.pending));
            }
        } else if (mouseX < controlX()) {
            lines = details(e);
        }
        ConfigDraw.tooltip(mc, lines, mouseX, mouseY, width, height);
    }

    /** Ausfuehrlicher Tooltip ueber dem Namen. */
    private List<String> details(ConfigEntry e) {
        List<String> lines = new ArrayList<String>();
        lines.add(TextFormatting.YELLOW + ConfigTexts.label(e));
        String summary = ConfigTexts.summary(e);
        boolean full = summary == null || isShiftKeyDown();
        if (!full) {
            lines.add(TextFormatting.GRAY + summary);
        } else if (!e.comment.isEmpty()) {
            lines.add(TextFormatting.GRAY + e.comment);
        }
        lines.add("");
        if (e.def != null) {
            lines.add(TextFormatting.GOLD + ConfigTexts.gui("default", shown(e, e.def)));
        }
        String range = rangeText(e);
        if (!range.isEmpty()) {
            lines.add(TextFormatting.GOLD + range);
        }
        if (e.restart) {
            lines.add(TextFormatting.RED + ConfigTexts.gui("restart"));
        }
        if (e.isChanged()) {
            lines.add(TextFormatting.YELLOW + ConfigTexts.gui("saved", shown(e, e.saved)));
            lines.add(TextFormatting.DARK_GRAY + ConfigTexts.gui("undo_hint"));
        }
        lines.add(TextFormatting.DARK_GRAY + ConfigTexts.gui("key", e.name));
        if (!full && !e.comment.isEmpty() && !ConfigTexts.english()) {
            lines.add(TextFormatting.DARK_GRAY + ConfigTexts.gui("shift"));
        }
        return lines;
    }

    private static String shown(ConfigEntry e, Object value) {
        String text = ConfigTexts.value(e, value);
        return text.length() > MAX_VALUE_TEXT ? text.substring(0, MAX_VALUE_TEXT) + " ..." : text;
    }

    private static String rangeText(ConfigEntry e) {
        if (e.hasMin && e.hasMax) {
            return ConfigTexts.gui("range", e.rangeNumber(e.min), e.rangeNumber(e.max));
        }
        if (e.hasMin) {
            return ConfigTexts.gui("range_min", e.rangeNumber(e.min));
        }
        if (e.hasMax) {
            return ConfigTexts.gui("range_max", e.rangeNumber(e.max));
        }
        return "";
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_BACK) {
            back();
        } else if (button.id == ID_DONE) {
            model.dropInvalidTexts();
            home.saveAndClose();
        }
    }

    private void back() {
        model.dropInvalidTexts();
        mc.displayGuiScreen(home);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            back();
            return;
        }
        Row focused = focusedRow();
        if (keyCode == Keyboard.KEY_TAB) {
            focusNext(focused, isShiftKeyDown() ? -1 : 1);
            return;
        }
        if (focused != null) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                focused.field.setFocused(false);
            } else if (focused.field.textboxKeyTyped(typedChar, keyCode)) {
                focused.entry.edit(focused.field.getText());
                color(focused);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_F && isCtrlKeyDown()) {
            search.setFocused(true);
            return;
        }
        if (!search.isFocused() && ChatAllowedCharacters.isAllowedCharacter(typedChar) && typedChar != ' ') {
            search.setFocused(true);
        }
        if (search.isFocused() && search.textboxKeyTyped(typedChar, keyCode)) {
            pane.scroll = 0;
            rebuild();
        }
    }

    private void focusNext(Row from, int dir) {
        List<Row> fields = new ArrayList<Row>();
        for (Row row : rows) {
            if (row.field != null) {
                fields.add(row);
            }
        }
        if (fields.isEmpty()) {
            return;
        }
        int index = from == null ? (dir > 0 ? -1 : fields.size()) : fields.indexOf(from);
        Row next = fields.get(Math.floorMod(index + dir, fields.size()));
        unfocusFields(null);
        search.setFocused(false);
        next.field.setFocused(true);
        next.field.setCursorPositionEnd();
        pane.reveal(next.y, ROW_H);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        boolean inSearch = mouseX >= search.x && mouseX < search.x + search.width
                && mouseY >= search.y && mouseY < search.y + search.height;
        search.mouseClicked(mouseX, mouseY, mouseButton);
        if (inSearch && mouseButton == 1 && !search.getText().isEmpty()) {
            search.setText("");
            rebuild();
        }
        if (pane.pressBar(mouseX, mouseY)) {
            unfocusFields(null);
            return;
        }
        Row hit = pane.inside(mouseX, mouseY) ? rowAt(mouseY) : null;
        if (hit == null || hit.entry == null) {
            unfocusFields(null);
            return;
        }
        ConfigEntry e = hit.entry;
        int cy = rowTop(hit) + 3;
        int cx = controlX();
        int rx = resetX();
        boolean inControlY = mouseY >= cy && mouseY < cy + 16;
        boolean inControl = inControlY && mouseX >= cx && mouseX < cx + CONTROL_W;
        unfocusFields(inControl && hit.field != null ? hit : null);

        if (inControlY && mouseX >= rx && mouseX < rx + RESET_W) {
            if (mouseButton == 0 && !e.isDefault()) {
                e.resetToDefault();
                refresh(hit);
                ConfigDraw.click(mc);
            }
            return;
        }
        if (inControl) {
            switch (e.kind) {
                case BOOL:
                    if (mouseX >= cx + CONTROL_W - TOGGLE_W) {
                        e.pending = Boolean.valueOf(!Boolean.TRUE.equals(e.pending));
                        ConfigDraw.click(mc);
                    }
                    return;
                case CHOICE:
                case ENUM:
                    e.cycle(mouseButton == 1 || isShiftKeyDown() || mouseX < cx + CONTROL_W / 2 ? -1 : 1);
                    ConfigDraw.click(mc);
                    return;
                case STRING_LIST:
                case INT_LIST:
                    if (mouseButton == 0) {
                        ConfigDraw.click(mc);
                        mc.displayGuiScreen(new GuiConfigArray(this, e));
                    }
                    return;
                default:
                    hit.field.x = cx + 1;
                    hit.field.y = cy + 1;
                    search.setFocused(false);
                    hit.field.mouseClicked(mouseX, mouseY, mouseButton);
                    return;
            }
        }
        if (mouseButton == 1 && mouseX < cx && e.isChanged()) {
            e.undo();
            refresh(hit);
            ConfigDraw.click(mc);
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
