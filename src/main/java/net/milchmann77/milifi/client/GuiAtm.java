package net.milchmann77.milifi.client;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import net.milchmann77.milifi.atm.AtmAccount;
import net.milchmann77.milifi.atm.AtmData;
import net.milchmann77.milifi.atm.AtmMoney;
import net.milchmann77.milifi.atm.AtmNetwork;
import net.milchmann77.milifi.atm.ContainerAtm;
import net.milchmann77.milifi.init.MilifiCoins;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.item.ItemCrypto;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster des Geldautomaten.
 *
 *   links    die Konten - EMC, ForgeEssentials (nur auf dem Server), dann jede
 *            Kryptowaehrung, auf der etwas liegt, nach Wert sortiert. Das
 *            Suchfeld findet auch alle anderen, z.B. als Ziel eines Tauschs.
 *   rechts   das gewaehlte Konto: Stand, Wert in Euro, Kurs; darunter Betrag
 *            und die drei Wege - Auszahlen (als Muenzen bzw. ganze Coins),
 *            Tauschen (dann links das Zielkonto anklicken) und Ueberweisen
 *            (an einen anderen Spieler). Bei Euro-Konten neben dem Betrag der
 *            Knopf mit der Geldboerse: zahlt gleich in die eigene Geldboerse
 *            im Inventar aus.
 *   unten    der Einwurf: was hineinkommt, ist sofort gutgeschrieben -
 *            Muenzen auf das Euro-Konto, das der Knopf daneben zeigt.
 *            "Alles einzahlen" nimmt alle Muenzen und Coins aus dem Inventar.
 *   Kontoauszug  die letzten 40 Buchungen, Zeit im Milifi-Format.
 *
 * Gezeichnet ohne eigene Textur, im Stil der Vanilla-Fenster wie die Geldboerse.
 */
@SideOnly(Side.CLIENT)
public class GuiAtm extends GuiContainer {

    static final int LIST_X = 8;
    static final int LIST_Y = 33;
    static final int LIST_W = 140;
    static final int ROW_H = 18;
    static final int ROWS = 5;
    static final int PANEL_X = 154;
    static final int PANEL_W = 138;
    static final int STATUS_Y = 128;
    static final int DEPOSIT_ROW = 139;
    static final int HISTORY_LINES = 8;
    static final long STATUS_MILLIS = 8000L;
    /** Das Betragsfeld - schmaler, wenn der Knopf mit der Geldboerse daneben steht. */
    static final int AMOUNT_W = 94;
    static final int AMOUNT_W_WALLET = 72;

    private enum Mode { NORMAL, PICK, SEND }

    private final ContainerAtm atm;
    private GuiTextField search;
    private GuiTextField amount;
    private GuiTextField recipient;
    private GuiButton all;
    private WalletButton toWallet;
    private GuiButton withdraw;
    private GuiButton exchange;
    private GuiButton send;
    private GuiButton history;
    private GuiButton confirm;
    private GuiButton cancel;
    private GuiButton coinTarget;
    private GuiButton depositAll;
    private GuiButton back;

    private Mode mode = Mode.NORMAL;
    private boolean showHistory;
    private String selected;
    private String target;
    private int scroll;
    private int historyScroll;
    private List<String> rows = new ArrayList<String>();
    private int seenVersion = -1;
    private String seenSearch = "";

    public GuiAtm(ContainerAtm atm) {
        super(atm);
        this.atm = atm;
        this.xSize = ContainerAtm.WIDTH;
        this.ySize = ContainerAtm.HEIGHT;
    }

    // ------------------------------------------------------------------
    // Aufbau
    // ------------------------------------------------------------------

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        String s = search == null ? "" : search.getText();
        String a = amount == null ? "" : amount.getText();
        String r = recipient == null ? "" : recipient.getText();
        search = new GuiTextField(0, fontRenderer, guiLeft + LIST_X, guiTop + 19, LIST_W, 12);
        search.setMaxStringLength(32);
        search.setText(s);
        amount = new GuiTextField(1, fontRenderer, guiLeft + PANEL_X, guiTop + 61, AMOUNT_W, 20);
        amount.setMaxStringLength(40);
        amount.setValidator(GuiAtm::allowedAmount);
        amount.setText(a);
        recipient = new GuiTextField(2, fontRenderer, guiLeft + PANEL_X, guiTop + 41, PANEL_W, 16);
        recipient.setMaxStringLength(16);
        recipient.setText(r);
        buttonList.clear();
        int left = guiLeft + PANEL_X;
        int right = guiLeft + PANEL_X + 71;
        all = addButton(new GuiButton(1, guiLeft + PANEL_X + 97, guiTop + 61, 41, 20, I18n.format("milifi.atm.button.all")));
        withdraw = addButton(new GuiButton(2, left, guiTop + 84, 67, 20, I18n.format("milifi.atm.button.withdraw")));
        exchange = addButton(new GuiButton(3, right, guiTop + 84, 67, 20, I18n.format("milifi.atm.button.exchange")));
        send = addButton(new GuiButton(4, left, guiTop + 106, 67, 20, I18n.format("milifi.atm.button.send")));
        history = addButton(new GuiButton(5, right, guiTop + 106, 67, 20, I18n.format("milifi.atm.button.history")));
        confirm = addButton(new GuiButton(6, left, guiTop + 84, 67, 20, ""));
        cancel = addButton(new GuiButton(7, right, guiTop + 84, 67, 20, I18n.format("gui.cancel")));
        coinTarget = addButton(new GuiButton(8, guiLeft + 88, guiTop + DEPOSIT_ROW, 96, 20, ""));
        depositAll = addButton(new GuiButton(9, guiLeft + 188, guiTop + DEPOSIT_ROW, 104, 20,
                I18n.format("milifi.atm.button.depositall")));
        back = addButton(new GuiButton(10, right, guiTop + 104, 67, 20, I18n.format("milifi.atm.button.back")));
        toWallet = addButton(new WalletButton(11, guiLeft + PANEL_X + AMOUNT_W_WALLET + 3, guiTop + 61));
        refresh();
        updateButtons();
    }

    private static boolean allowedAmount(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!((c >= '0' && c <= '9') || c == '.' || c == ',' || c == ' ')) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    // ------------------------------------------------------------------
    // Zustand
    // ------------------------------------------------------------------

    /** Die Zeilen der Kontoliste, wenn sich Stand oder Suche geaendert haben. */
    private void refresh() {
        AtmText.feCurrency = atm.feCurrency;
        String q = search.getText().trim().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<String>();
        for (String key : atm.euroAccounts) {
            if (matches(key, q)) {
                out.add(key);
            }
        }
        List<String> held = new ArrayList<String>();
        for (String key : atm.balances.keySet()) {
            if (!out.contains(key) && atm.balance(key).signum() > 0 && matches(key, q)) {
                held.add(key);
            }
        }
        final java.util.Map<String, BigDecimal> value = new java.util.HashMap<String, BigDecimal>();
        for (String key : held) {
            BigDecimal rate = AtmText.rate(key, atm.feRate);
            value.put(key, rate == null ? BigDecimal.valueOf(-1L) : atm.balance(key).multiply(rate));
        }
        Collections.sort(held, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return value.get(b).compareTo(value.get(a));
            }
        });
        out.addAll(held);
        if (!q.isEmpty()) {
            for (ItemCrypto coin : MilifiCoins.all()) {
                String key = AtmAccount.crypto(coin.getSymbol());
                if (!out.contains(key) && matches(key, q)) {
                    out.add(key);
                }
            }
        }
        rows = out;
        if (selected == null || !AtmAccount.known(selected) || (AtmAccount.isEuro(selected)
                && !atm.euroAccounts.contains(selected) && atm.balance(selected).signum() == 0)) {
            selected = atm.euroAccounts.isEmpty() ? null : atm.euroAccounts.get(0);
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
        seenVersion = atm.stateVersion;
        seenSearch = search.getText();
    }

    private static boolean matches(String key, String q) {
        if (q.isEmpty()) {
            return true;
        }
        if (AtmText.label(key).toLowerCase(Locale.ROOT).contains(q) || AtmText.unit(key).toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        return key.toLowerCase(Locale.ROOT).contains(q);
    }

    private BigDecimal typed() {
        return AtmMoney.parse(amount.getText(), AtmText.decimal(), AtmText.thousands());
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        search.updateCursorCounter();
        amount.updateCursorCounter();
        recipient.updateCursorCounter();
        if (atm.stateVersion != seenVersion || !search.getText().equals(seenSearch)) {
            refresh();
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean main = !showHistory;
        BigDecimal value = typed();
        BigDecimal have = selected == null ? BigDecimal.ZERO : atm.balance(selected);
        boolean normal = main && mode == Mode.NORMAL;

        withdraw.visible = normal;
        exchange.visible = normal;
        send.visible = normal;
        history.visible = normal;
        all.visible = main;
        confirm.visible = main && mode != Mode.NORMAL;
        cancel.visible = main && mode != Mode.NORMAL;
        back.visible = showHistory;
        coinTarget.visible = true;
        depositAll.visible = true;

        all.enabled = selected != null && have.signum() > 0;
        withdraw.enabled = selected != null && value != null && value.compareTo(have) <= 0 && withdrawable(selected, value);
        toWallet.visible = normal && selected != null && AtmAccount.isEuro(selected);
        toWallet.hasWallet = toWallet.visible && !ownWallet().isEmpty();
        toWallet.enabled = toWallet.hasWallet && withdraw.enabled;
        amount.width = toWallet.visible ? AMOUNT_W_WALLET : AMOUNT_W;
        exchange.enabled = selected != null && have.signum() > 0;
        send.enabled = selected != null && have.signum() > 0;
        history.enabled = true;

        if (mode == Mode.PICK) {
            confirm.displayString = I18n.format("milifi.atm.button.exchange.do");
            confirm.enabled = target != null && value != null && value.compareTo(have) <= 0 && preview(value) != null
                    && preview(value).signum() > 0;
        } else if (mode == Mode.SEND) {
            confirm.displayString = I18n.format("milifi.atm.button.send.do");
            confirm.enabled = value != null && value.compareTo(have) <= 0 && !recipient.getText().trim().isEmpty()
                    && !recipient.getText().trim().equalsIgnoreCase(mc.player.getName());
        }

        String coins = atm.clientCoinTarget == null ? AtmAccount.EMC : atm.clientCoinTarget;
        coinTarget.displayString = I18n.format("milifi.atm.button.cointarget", AtmText.unit(coins));
        coinTarget.enabled = atm.euroAccounts.size() > 1;
        amount.setVisible(main);
        recipient.setVisible(main && mode == Mode.SEND);
        if (!main) {
            amount.setFocused(false);
            recipient.setFocused(false);
        }
    }

    /** Laesst sich so viel als Gegenstand auszahlen? Euro auf den Cent, Coins nur ganz. */
    private static boolean withdrawable(String key, BigDecimal value) {
        int scale = value.stripTrailingZeros().scale();
        return AtmAccount.isEuro(key) ? scale <= 2 : scale <= 0;
    }

    /** Was beim Tausch ungefaehr herauskommt - null ohne Kurs. */
    private BigDecimal preview(BigDecimal value) {
        if (selected == null || target == null || value == null) {
            return null;
        }
        BigDecimal from = AtmText.rate(selected, atm.feRate);
        BigDecimal to = AtmText.rate(target, atm.feRate);
        if (from == null || to == null) {
            return null;
        }
        return AtmMoney.exchange(value, from, to);
    }

    // ------------------------------------------------------------------
    // Eingaben
    // ------------------------------------------------------------------

    private void action(byte action, String keyA, String keyB, BigDecimal value, String text) {
        AtmNetwork.sendAction(atm.windowId, action, keyA == null ? "" : keyA, keyB == null ? "" : keyB,
                value == null ? "" : AtmMoney.plain(value), text);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        BigDecimal value = typed();
        if (button == all && selected != null) {
            BigDecimal have = atm.balance(selected);
            if (mode == Mode.NORMAL) {
                have = have.setScale(AtmAccount.itemScale(selected), RoundingMode.DOWN);   // was als Gegenstand geht
            }
            amount.setText(have.signum() > 0
                    ? AtmMoney.format(have, 0, AtmMoney.SCALE, AtmText.thousands(), AtmText.decimal()).replace(
                            String.valueOf(AtmText.thousands()), "")
                    : "");
        } else if (button == withdraw) {
            action(ContainerAtm.WITHDRAW, selected, "", value, "");
        } else if (button == toWallet) {
            action(ContainerAtm.TO_WALLET, selected, "", value, "");
        } else if (button == exchange) {
            mode = Mode.PICK;
            target = null;
        } else if (button == send) {
            mode = Mode.SEND;
            recipient.setFocused(true);
            amount.setFocused(false);
        } else if (button == history) {
            showHistory = true;
            historyScroll = Math.max(0, atm.history.size() - HISTORY_LINES);
        } else if (button == back) {
            showHistory = false;
        } else if (button == cancel) {
            mode = Mode.NORMAL;
            target = null;
        } else if (button == confirm) {
            if (mode == Mode.PICK) {
                action(ContainerAtm.EXCHANGE, selected, target, value, "");
            } else if (mode == Mode.SEND) {
                action(ContainerAtm.SEND, selected, "", value, recipient.getText().trim());
            }
            mode = Mode.NORMAL;
            target = null;
        } else if (button == coinTarget) {
            List<String> euros = atm.euroAccounts;
            int i = euros.indexOf(atm.clientCoinTarget);
            String next = euros.get((i + 1) % euros.size());
            atm.clientCoinTarget = next;
            action(ContainerAtm.COIN_TARGET, next, "", null, "");
        } else if (button == depositAll) {
            action(ContainerAtm.DEPOSIT_ALL, "", "", null, "");
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        GuiTextField focused = search.isFocused() ? search : amount.isFocused() ? amount
                : recipient.isFocused() ? recipient : null;
        if (focused != null && keyCode != Keyboard.KEY_ESCAPE) {
            if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) && focused != search) {
                GuiButton go = mode == Mode.NORMAL ? withdraw : confirm;
                if (go.visible && go.enabled) {
                    actionPerformed(go);
                }
                return;
            }
            focused.textboxKeyTyped(typedChar, keyCode);   // "E" schliesst hier nicht das Fenster
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (!showHistory) {
            search.mouseClicked(mouseX, mouseY, mouseButton);
            amount.mouseClicked(mouseX, mouseY, mouseButton);
            if (mode == Mode.SEND) {
                recipient.mouseClicked(mouseX, mouseY, mouseButton);
            }
            int row = rowAt(mouseX, mouseY);
            if (row >= 0 && mouseButton == 0) {
                String key = rows.get(row);
                if (mode == Mode.PICK) {
                    if (!key.equals(selected)) {
                        target = key;
                    }
                } else {
                    if (!key.equals(selected)) {
                        amount.setText("");
                    }
                    selected = key;
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int step = wheel > 0 ? -1 : 1;
        if (showHistory) {
            historyScroll = Math.max(0, Math.min(historyScroll + step, atm.history.size() - HISTORY_LINES));
        } else {
            scroll = Math.max(0, Math.min(scroll + step, rows.size() - ROWS));
        }
    }

    /** Die Zeile der Kontoliste unter der Maus, sonst -1. */
    private int rowAt(int mouseX, int mouseY) {
        int x = mouseX - guiLeft - LIST_X;
        int y = mouseY - guiTop - LIST_Y;
        if (showHistory || x < 0 || x >= LIST_W || y < 0 || y >= ROWS * ROW_H) {
            return -1;
        }
        int row = scroll + y / ROW_H;
        return row < rows.size() ? row : -1;
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        List<String> tip = tooltip(mouseX, mouseY);
        if (tip != null && mc.player.inventory.getItemStack().isEmpty()) {
            drawHoveringText(tip, mouseX, mouseY);
        } else {
            renderHoveredToolTip(mouseX, mouseY);
        }
    }

    private List<String> tooltip(int mouseX, int mouseY) {
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            String key = rows.get(row);
            List<String> lines = new ArrayList<String>();
            lines.add(AtmText.label(key));
            lines.add(TextFormatting.GRAY + AtmText.exact(key, atm.balance(key)));
            BigDecimal rate = AtmText.rate(key, atm.feRate);
            if (rate != null && !AtmAccount.EMC.equals(key) && !AtmAccount.EUR.equals(key)) {
                lines.add(TextFormatting.GRAY + "\u2248 " + AtmText.euros(atm.balance(key).multiply(rate)));
            }
            if (mode == Mode.PICK && !key.equals(selected)) {
                lines.add(TextFormatting.DARK_GRAY + I18n.format("milifi.atm.hint.picktarget"));
            }
            return lines;
        }
        if (toWallet.visible && toWallet.isMouseOver()) {
            List<String> lines = new ArrayList<String>();
            lines.add(I18n.format("milifi.atm.button.towallet"));
            for (String line : fontRenderer.listFormattedStringToWidth(I18n.format("milifi.atm.button.towallet.tip"), 200)) {
                lines.add(TextFormatting.GRAY + line);
            }
            if (!toWallet.hasWallet) {
                lines.add(TextFormatting.RED + I18n.format("milifi.atm.towallet.missing"));
            }
            return lines;
        }
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop;
        if (!showHistory && mode == Mode.NORMAL && selected != null && x >= PANEL_X && x < PANEL_X + PANEL_W
                && y >= 30 && y < 40) {
            List<String> lines = new ArrayList<String>();
            lines.add(TextFormatting.GRAY + I18n.format("milifi.atm.exact"));
            lines.add(AtmText.exact(selected, atm.balance(selected)));
            return lines;
        }
        if (x >= ContainerAtm.DEPOSIT_X - 1 && x < ContainerAtm.DEPOSIT_X + 17 && y >= ContainerAtm.DEPOSIT_Y - 1
                && y < ContainerAtm.DEPOSIT_Y + 17 && atm.getSlot(0).getStack().isEmpty()) {
            List<String> lines = new ArrayList<String>();
            lines.add(I18n.format("milifi.atm.deposit.title"));
            lines.add(TextFormatting.GRAY + I18n.format("milifi.atm.deposit.hint",
                    AtmText.label(atm.clientCoinTarget)));
            lines.add(TextFormatting.DARK_GRAY + I18n.format("milifi.atm.deposit.shift"));
            return lines;
        }
        if (showHistory) {
            int line = (y - 21) / 10;
            if (x >= 8 && x < xSize - 8 && y >= 21 && line >= 0 && line < HISTORY_LINES) {
                int index = historyScroll + line;
                if (index < atm.history.size()) {
                    AtmData.Entry e = atm.history.get(index);
                    List<String> lines = new ArrayList<String>();
                    lines.add(TextFormatting.GRAY + AtmText.when(e.time));
                    lines.add(AtmText.entry(e));
                    return lines;
                }
            }
        }
        return null;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        panel(guiLeft, guiTop, xSize, ySize);
        if (!showHistory) {
            inset(guiLeft + LIST_X - 1, guiTop + LIST_Y - 1, LIST_W + 2, ROWS * ROW_H + 2, 0xFF2B2B2B);
            inset(guiLeft + PANEL_X - 2, guiTop + 18, PANEL_W + 4, 40, 0xFFB9B9B9);
        } else {
            inset(guiLeft + 7, guiTop + 19, xSize - 14, HISTORY_LINES * 10 + 2, 0xFFB9B9B9);
        }
        slot(guiLeft + ContainerAtm.DEPOSIT_X - 1, guiTop + ContainerAtm.DEPOSIT_Y - 1);
        for (int i = 1; i < inventorySlots.inventorySlots.size(); i++) {
            net.minecraft.inventory.Slot s = inventorySlots.inventorySlots.get(i);
            slot(guiLeft + s.xPos - 1, guiTop + s.yPos - 1);
        }
        if (!showHistory) {
            search.drawTextBox();
            amount.drawTextBox();
            if (mode == Mode.SEND) {
                recipient.drawTextBox();
            }
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        GlStateManager.disableLighting();
        fontRenderer.drawString(showHistory ? I18n.format("milifi.atm.history.title") : I18n.format("tile.milifi.atm.name"),
                8, 6, 0x404040);
        String owner = atm.ownerName.isEmpty() ? "" : I18n.format("milifi.atm.owner", atm.ownerName);
        fontRenderer.drawString(owner, xSize - 8 - fontRenderer.getStringWidth(owner), 6, 0x404040);
        if (!showHistory && search.getText().isEmpty() && !search.isFocused()) {
            fontRenderer.drawString(I18n.format("milifi.atm.search"), LIST_X + 4, 21, 0x808080);
        }
        if (showHistory) {
            drawHistory();
        } else {
            drawList(mouseX, mouseY);
            drawPanel();
            if (amount.getText().isEmpty() && !amount.isFocused()) {
                fontRenderer.drawString(I18n.format("milifi.atm.amount"), PANEL_X + 4, 67, 0x808080);
            }
            if (mode == Mode.SEND && recipient.getText().isEmpty() && !recipient.isFocused()) {
                fontRenderer.drawString(I18n.format("milifi.atm.recipient"), PANEL_X + 4, 45, 0x808080);
            }
        }
        drawStatus();
        fontRenderer.drawString(I18n.format("milifi.atm.deposit.label"), 30, DEPOSIT_ROW + 6, 0x404040);
        if (atm.getSlot(0).getStack().isEmpty()) {
            ItemStack ghost = WalletCoin.EURO_1.stack(1);
            if (!ghost.isEmpty()) {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(mc.player, ghost, ContainerAtm.DEPOSIT_X, ContainerAtm.DEPOSIT_Y);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableLighting();
                GlStateManager.disableDepth();
                drawRect(ContainerAtm.DEPOSIT_X, ContainerAtm.DEPOSIT_Y, ContainerAtm.DEPOSIT_X + 16,
                        ContainerAtm.DEPOSIT_Y + 16, 0xA08B8B8B);
                GlStateManager.enableDepth();
            }
        }
        fontRenderer.drawString(I18n.format("container.inventory"), ContainerAtm.INV_X, ContainerAtm.INV_Y - 11, 0x404040);
        GlStateManager.enableLighting();
    }

    private void drawList(int mouseX, int mouseY) {
        if (rows.isEmpty()) {
            fontRenderer.drawString(I18n.format("milifi.atm.nothing"), LIST_X + 4, LIST_Y + 5, 0xE0E0E0);
            return;
        }
        int hovered = rowAt(mouseX, mouseY);
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            String key = rows.get(scroll + i);
            int y = LIST_Y + i * ROW_H;
            int bg = key.equals(selected) ? 0xFF3F5F8F : key.equals(target) ? 0xFF3F7F3F
                    : scroll + i == hovered ? 0xFF4A4A4A : 0;
            if (bg != 0) {
                drawRect(LIST_X, y, LIST_X + LIST_W, y + ROW_H, bg);
            }
            ItemStack icon = icon(key);
            if (!icon.isEmpty()) {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(mc.player, icon, LIST_X + 1, y + 1);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableLighting();
            }
            int textX = LIST_X + 20;
            int width = LIST_W - 22;
            fontRenderer.drawString(fontRenderer.trimStringToWidth(AtmText.label(key), width), textX, y + 1, 0xFFFFFF);
            String value = AtmText.amount(key, atm.balance(key), 8);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(value, width), textX, y + 10,
                    atm.balance(key).signum() > 0 ? 0xB8D8B8 : 0x9A9A9A);
        }
        if (rows.size() > ROWS) {
            int track = ROWS * ROW_H;
            int knob = Math.max(8, track * ROWS / rows.size());
            int top = (track - knob) * scroll / Math.max(1, rows.size() - ROWS);
            drawRect(LIST_X + LIST_W - 2, LIST_Y + top, LIST_X + LIST_W, LIST_Y + top + knob, 0xFFA0A0A0);
        }
    }

    private void drawPanel() {
        if (selected == null) {
            return;
        }
        BigDecimal have = atm.balance(selected);
        if (mode == Mode.PICK) {
            fontRenderer.drawString(I18n.format("milifi.atm.exchange.title"), PANEL_X, 21, 0x202020);
            BigDecimal value = typed();
            String from = value == null ? AtmText.label(selected) : AtmText.amount(selected, value, 10);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(I18n.format("milifi.atm.exchange.from", from),
                    PANEL_W), PANEL_X, 31, 0x404040);
            String to = target == null ? TextFormatting.DARK_GRAY + I18n.format("milifi.atm.hint.picktarget")
                    : AtmText.label(target);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(I18n.format("milifi.atm.exchange.to", to),
                    PANEL_W), PANEL_X, 41, 0x404040);
            if (target != null) {
                BigDecimal got = preview(value);
                String line = got == null
                        ? TextFormatting.DARK_RED + I18n.format("milifi.atm.noprice")
                        : "\u2248 " + AtmText.amount(target, got, 10);
                fontRenderer.drawString(fontRenderer.trimStringToWidth(line, PANEL_W), PANEL_X, 51, 0x1E6B1E);
            }
            return;
        }
        if (mode == Mode.SEND) {
            fontRenderer.drawString(I18n.format("milifi.atm.send.title"), PANEL_X, 21, 0x202020);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(I18n.format("milifi.atm.send.from",
                    AtmText.label(selected)), PANEL_W), PANEL_X, 31, 0x404040);
            return;
        }
        fontRenderer.drawString(fontRenderer.trimStringToWidth(AtmText.label(selected), PANEL_W), PANEL_X, 21, 0x202020);
        fontRenderer.drawString(fontRenderer.trimStringToWidth(AtmText.amount(selected, have, 10), PANEL_W),
                PANEL_X, 31, 0x404040);
        BigDecimal rate = AtmText.rate(selected, atm.feRate);
        if (AtmAccount.isCrypto(selected) || AtmAccount.FE.equals(selected)) {
            String worth = rate == null ? TextFormatting.DARK_RED + I18n.format("milifi.atm.noprice")
                    : "\u2248 " + AtmText.euros(have.multiply(rate));
            fontRenderer.drawString(fontRenderer.trimStringToWidth(worth, PANEL_W), PANEL_X, 41, 0x404040);
        }
        String price;
        if (AtmAccount.isCrypto(selected)) {
            String source = AtmText.source(selected);
            price = rate == null ? "" : "1 " + AtmText.unit(selected) + " = " + AtmText.euros(rate)
                    + (source.isEmpty() ? "" : " \u00b7 " + source);
        } else {
            price = "1 " + AtmText.unit(selected) + " = " + AtmText.euros(rate == null ? BigDecimal.ONE : rate);
        }
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.75F, 0.75F, 1.0F);
        fontRenderer.drawString(fontRenderer.trimStringToWidth(price, PANEL_W * 4 / 3), PANEL_X * 4 / 3, 51 * 4 / 3,
                0x606060);
        GlStateManager.popMatrix();
    }

    private void drawHistory() {
        if (atm.history.isEmpty()) {
            fontRenderer.drawString(I18n.format("milifi.atm.history.empty"), 10, 23, 0x606060);
            return;
        }
        int timeWidth = 0;
        for (int i = 0; i < HISTORY_LINES && historyScroll + i < atm.history.size(); i++) {
            timeWidth = Math.max(timeWidth, fontRenderer.getStringWidth(AtmText.when(atm.history.get(historyScroll + i).time)));
        }
        for (int i = 0; i < HISTORY_LINES && historyScroll + i < atm.history.size(); i++) {
            AtmData.Entry e = atm.history.get(historyScroll + i);
            int y = 22 + i * 10;
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.75F, 0.75F, 1.0F);
            fontRenderer.drawString(AtmText.when(e.time), 10 * 4 / 3, (y + 1) * 4 / 3, 0x606060);
            GlStateManager.popMatrix();
            int x = 10 + timeWidth * 3 / 4 + 6;
            fontRenderer.drawString(fontRenderer.trimStringToWidth(AtmText.entry(e), xSize - 10 - x), x, y, 0x404040);
        }
    }

    private void drawStatus() {
        String text;
        int color;
        if (!atm.statusKey.isEmpty() && System.currentTimeMillis() - atm.statusTime <= STATUS_MILLIS) {
            text = AtmText.status(atm.statusKey, atm.statusArgs);
            color = atm.statusOk ? 0x1E6B1E : 0xA01010;
        } else if (!showHistory && mode == Mode.PICK && target == null) {
            text = I18n.format("milifi.atm.hint.picktarget");
            color = 0x404040;
        } else {
            return;
        }
        fontRenderer.drawString(fontRenderer.trimStringToWidth(text, xSize - 16), 8, STATUS_Y, color);
    }

    // ------------------------------------------------------------------
    // Bildchen und Rahmen
    // ------------------------------------------------------------------

    /** Die eigene Geldboerse im Inventar - leer, wenn keine da ist. */
    private ItemStack ownWallet() {
        return MilifiItems.hasWallet() ? WalletData.ownWallet(mc.player.inventory, mc.player.getUniqueID(), false)
                : ItemStack.EMPTY;
    }

    /** Ein Knopf wie die anderen, darauf die Geldboerse statt einer Beschriftung. */
    private static final class WalletButton extends GuiButton {
        boolean hasWallet;

        WalletButton(int id, int x, int y) {
            super(id, x, y, 20, 20, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            super.drawButton(mc, mouseX, mouseY, partialTicks);
            if (!visible) {
                return;
            }
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableDepth();
            mc.getRenderItem().renderItemAndEffectIntoGUI(new ItemStack(MilifiItems.wallet), x + 2, y + 2);
            GlStateManager.disableDepth();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
            if (!enabled) {
                drawRect(x + 2, y + 2, x + 18, y + 18, 0x908B8B8B);   // ausgegraut wie die Beschriftung
            }
        }
    }

    private static ItemStack emcIcon;

    static ItemStack icon(String key) {
        if (AtmAccount.EMC.equals(key)) {
            if (emcIcon == null) {
                emcIcon = new ItemStack(Items.NETHER_STAR);
                for (String name : new String[] {"projecte:transmutation_table", "projecte:item.pe_transmutation_tablet",
                        "projecte:item.pe_philosophers_stone"}) {
                    Item item = Item.getByNameOrId(name);
                    if (item != null) {
                        emcIcon = new ItemStack(item);
                        break;
                    }
                }
            }
            return emcIcon;
        }
        if (AtmAccount.FE.equals(key)) {
            ItemStack coin = WalletCoin.EURO_100.stack(1);
            return coin.isEmpty() ? new ItemStack(Items.GOLD_INGOT) : coin;
        }
        if (AtmAccount.EUR.equals(key)) {
            ItemStack coin = WalletCoin.EURO_1.stack(1);
            return coin.isEmpty() ? new ItemStack(Items.GOLD_NUGGET) : coin;
        }
        ItemCrypto coin = AtmAccount.coin(key);
        return coin == null ? ItemStack.EMPTY : new ItemStack(coin);
    }

    /** Ein Fensterhintergrund wie die Vanilla-Textur. */
    private static void panel(int x, int y, int w, int h) {
        drawRect(x + 2, y, x + w - 2, y + 1, 0xFF000000);
        drawRect(x + 2, y + h - 1, x + w - 2, y + h, 0xFF000000);
        drawRect(x, y + 2, x + 1, y + h - 2, 0xFF000000);
        drawRect(x + w - 1, y + 2, x + w, y + h - 2, 0xFF000000);
        drawRect(x + 1, y + 1, x + 2, y + 2, 0xFF000000);
        drawRect(x + w - 2, y + 1, x + w - 1, y + 2, 0xFF000000);
        drawRect(x + 1, y + h - 2, x + 2, y + h - 1, 0xFF000000);
        drawRect(x + w - 2, y + h - 2, x + w - 1, y + h - 1, 0xFF000000);
        drawRect(x + 1, y + 2, x + w - 1, y + h - 2, 0xFFC6C6C6);
        drawRect(x + 2, y + 1, x + w - 2, y + h - 1, 0xFFC6C6C6);
        drawRect(x + 2, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
        drawRect(x + 1, y + 2, x + 3, y + h - 3, 0xFFFFFFFF);
        drawRect(x + 3, y + h - 3, x + w - 2, y + h - 1, 0xFF555555);
        drawRect(x + w - 3, y + 3, x + w - 1, y + h - 2, 0xFF555555);
    }

    /** Eine vertiefte Flaeche: oben links dunkel, unten rechts hell. */
    private static void inset(int x, int y, int w, int h, int fill) {
        drawRect(x, y, x + w, y + h, fill);
        drawRect(x, y, x + w - 1, y + 1, 0xFF373737);
        drawRect(x, y, x + 1, y + h - 1, 0xFF373737);
        drawRect(x + 1, y + h - 1, x + w, y + h, 0xFFFFFFFF);
        drawRect(x + w - 1, y + 1, x + w, y + h, 0xFFFFFFFF);
    }

    /** Ein Platz, 18 x 18. */
    private static void slot(int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0xFF8B8B8B);
        drawRect(x, y, x + 17, y + 1, 0xFF373737);
        drawRect(x, y, x + 1, y + 17, 0xFF373737);
        drawRect(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        drawRect(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }
}
