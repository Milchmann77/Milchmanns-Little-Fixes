package net.milchmann77.milifi.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import net.milchmann77.milifi.wallet.ContainerWallet;
import net.milchmann77.milifi.wallet.WalletActions;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletData;
import net.milchmann77.milifi.wallet.WalletMoney;
import net.milchmann77.milifi.wallet.WalletNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster der Geldboerse: 20 Muenzplaetze nebeneinander, nach Wert sortiert,
 * darunter der Gesamtbetrag mit dem Schalter "Muenzen direkt einsammeln", das
 * Betragsfeld mit "Auszahlen" (ins Inventar) und "Auswerfen" (vor sich, zum
 * Handeln) und der Knopf "Alles einzahlen", ganz unten das Inventar.
 *
 * Gezeichnet wird ohne eigene Textur, im Stil der Vanilla-Fenster - fuer 374
 * Pixel Breite gibt es keine.
 */
@SideOnly(Side.CLIENT)
public class GuiWallet extends GuiContainer {

    private static final int FIELD_X = 8;
    private static final int ROW_Y = 55;
    private static final int FIELD_W = 96;
    private static final int PAY_X = FIELD_X + FIELD_W + 4;
    private static final int PAY_W = 64;
    private static final int DROP_X = PAY_X + PAY_W + 4;
    private static final int DROP_W = 64;
    private static final int DEPOSIT_W = 108;
    private static final int TOTAL_Y = 42;
    private static final int STATUS_Y = 81;

    private final ContainerWallet wallet;
    private GuiTextField amount;
    private GuiButton pay;
    private GuiButton drop;
    private GuiButton deposit;
    private Toggle collect;
    /** Der Klick ging auf einen Muenzplatz - das Loslassen gehoert nicht mehr GuiContainer. */
    private boolean swallowRelease;

    public GuiWallet(ContainerWallet wallet) {
        super(wallet);
        this.wallet = wallet;
        this.xSize = ContainerWallet.WIDTH;
        this.ySize = ContainerWallet.HEIGHT;
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        String text = amount == null ? "" : amount.getText();
        amount = new GuiTextField(0, fontRenderer, guiLeft + FIELD_X, guiTop + ROW_Y, FIELD_W, 20);
        amount.setMaxStringLength(24);
        amount.setValidator(GuiWallet::allowedInput);
        amount.setText(text);
        buttonList.clear();
        pay = addButton(new GuiButton(1, guiLeft + PAY_X, guiTop + ROW_Y, PAY_W, 20,
                I18n.format("milifi.wallet.button.payout")));
        drop = addButton(new GuiButton(3, guiLeft + DROP_X, guiTop + ROW_Y, DROP_W, 20,
                I18n.format("milifi.wallet.button.drop")));
        collect = addButton(new Toggle(4, guiTop + TOTAL_Y - 2, I18n.format("milifi.wallet.collect"), fontRenderer));
        collect.x = guiLeft + xSize - 8 - collect.width;
        deposit = addButton(new GuiButton(2, guiLeft + xSize - 8 - DEPOSIT_W, guiTop + ROW_Y, DEPOSIT_W, 20,
                I18n.format("milifi.wallet.button.deposit")));
        updateEnabled();
    }

    private static boolean allowedInput(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!WalletMoney.allowed(text.charAt(i))) {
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

    @Override
    public void updateScreen() {
        super.updateScreen();
        amount.updateCursorCounter();
        updateEnabled();
    }

    private void updateEnabled() {
        boolean owns = wallet.viewerOwns;
        boolean typed = WalletMoney.parse(amount.getText()) > 0;
        pay.enabled = owns && typed;
        drop.enabled = owns && typed;
        deposit.enabled = owns;
        collect.enabled = owns;
        collect.on = wallet.collects;
        amount.setEnabled(owns);
        if (!owns) {
            amount.setFocused(false);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button == pay) {
            payOut();
        } else if (button == drop) {
            send(ContainerWallet.DROP);
        } else if (button == deposit) {
            WalletNetwork.sendAction(wallet.windowId, ContainerWallet.DEPOSIT_ALL, 0, 0, false, 0L);
        } else if (button == collect) {
            wallet.collects = !wallet.collects;   // gleich sehen, der Server bestaetigt es
            collect.on = wallet.collects;
            WalletNetwork.sendAction(wallet.windowId, ContainerWallet.COLLECT, 0, 0, false, wallet.collects ? 1L : 0L);
        }
    }

    private void payOut() {
        send(ContainerWallet.PAY_OUT);
    }

    /** Auszahlen oder Auswerfen: der Betrag aus dem Feld geht an den Server. */
    private void send(int action) {
        long cents = WalletMoney.parse(amount.getText());
        if (cents <= 0) {
            wallet.applyStatus(WalletActions.INVALID, 0L, 0L);
            return;
        }
        WalletNetwork.sendAction(wallet.windowId, action, 0, 0, false, cents);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (amount.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                super.keyTyped(typedChar, keyCode);
            } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                if (pay.enabled) {
                    payOut();
                }
            } else {
                amount.textboxKeyTyped(typedChar, keyCode);   // "E" schliesst hier nicht das Fenster
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        amount.mouseClicked(mouseX, mouseY, mouseButton);
        int coin = coinAt(mouseX, mouseY);
        if (coin >= 0) {
            swallowRelease = true;
            if (wallet.viewerOwns && (mouseButton == 0 || mouseButton == 1)) {
                WalletNetwork.sendAction(wallet.windowId, ContainerWallet.CLICK, coin, mouseButton, isShiftKeyDown(), 0L);
            } else if (!wallet.viewerOwns) {
                wallet.applyStatus(WalletActions.VIEW_ONLY, 0L, 0L);
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (swallowRelease) {
            swallowRelease = false;
            return;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    /** Der Muenzplatz unter der Maus, sonst -1. */
    private int coinAt(int mouseX, int mouseY) {
        int x = mouseX - guiLeft - ContainerWallet.COIN_X;
        int y = mouseY - guiTop - ContainerWallet.COIN_Y;
        if (x < 0 || y < 0 || y >= 18 || x >= WalletCoin.COUNT * 18) {
            return -1;
        }
        return x / 18;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        int coin = coinAt(mouseX, mouseY);
        boolean empty = mc.player.inventory.getItemStack().isEmpty();
        if (coin >= 0 && empty) {
            drawHoveringText(tooltip(WalletCoin.values()[coin]), mouseX, mouseY);
        } else if (empty && drop.isMouseOver()) {
            drawHoveringText(hint("milifi.wallet.button.drop", "milifi.wallet.button.drop.tip"), mouseX, mouseY);
        } else if (empty && collect.isMouseOver()) {
            drawHoveringText(hint("milifi.wallet.collect", "milifi.wallet.collect.tip"), mouseX, mouseY);
        } else {
            renderHoveredToolTip(mouseX, mouseY);
        }
    }

    /** Ueberschrift und Erklaerung, die Erklaerung grau und umbrochen. */
    private List<String> hint(String title, String text) {
        List<String> lines = new ArrayList<String>();
        lines.add(I18n.format(title));
        for (String line : fontRenderer.listFormattedStringToWidth(I18n.format(text), 200)) {
            lines.add(TextFormatting.GRAY + line);
        }
        return lines;
    }

    private List<String> tooltip(WalletCoin coin) {
        List<String> lines = new ArrayList<String>();
        ItemStack stack = coin.stack(1);
        long count = wallet.counts[coin.ordinal()];
        lines.add(stack.isEmpty() ? I18n.format("milifi.wallet.coin.missing") : stack.getDisplayName());
        lines.add(TextFormatting.GRAY + I18n.format("milifi.wallet.coin.value", WalletText.amount(coin.cents())));
        lines.add(TextFormatting.GRAY + I18n.format("milifi.wallet.coin.count", WalletText.number(count)));
        if (count > 0) {
            lines.add(TextFormatting.GRAY + I18n.format("milifi.wallet.coin.sum",
                    WalletText.amount(WalletData.total(single(coin, count)))));
        }
        if (wallet.viewerOwns && !stack.isEmpty()) {
            lines.add(TextFormatting.DARK_GRAY + I18n.format("milifi.wallet.coin.hint"));
        }
        return lines;
    }

    private static long[] single(WalletCoin coin, long count) {
        long[] counts = new long[WalletCoin.COUNT];
        counts[coin.ordinal()] = count;
        return counts;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        panel(guiLeft, guiTop, xSize, ySize);
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            slot(guiLeft + ContainerWallet.COIN_X + i * 18, guiTop + ContainerWallet.COIN_Y);
        }
        for (Slot slot : inventorySlots.inventorySlots) {
            slot(guiLeft + slot.xPos - 1, guiTop + slot.yPos - 1);
        }
        amount.drawTextBox();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(title(), 8, 6, 0x404040);

        // Die Muenzen - auch die, von denen keine drin ist, damit man sieht, wohin was gehoert.
        RenderHelper.enableGUIStandardItemLighting();
        for (WalletCoin coin : WalletCoin.values()) {
            ItemStack stack = coin.stack(1);
            if (!stack.isEmpty()) {
                itemRender.renderItemAndEffectIntoGUI(mc.player, stack, coinX(coin), ContainerWallet.COIN_Y + 1);
            }
        }
        RenderHelper.disableStandardItemLighting();

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        int hovered = coinAt(mouseX, mouseY);
        for (WalletCoin coin : WalletCoin.values()) {
            int x = coinX(coin);
            int y = ContainerWallet.COIN_Y + 1;
            long count = wallet.counts[coin.ordinal()];
            if (count <= 0 || coin.item() == null) {
                drawRect(x, y, x + 16, y + 16, 0xA08B8B8B);   // leer: nur blass zu sehen
            } else {
                count(WalletText.compact(count), x, y);
            }
            if (coin.ordinal() == hovered) {
                drawGradientRect(x, y, x + 16, y + 16, 0x80FFFFFF, 0x80FFFFFF);
            }
        }

        // Der Wert unter jedem Platz, halb so gross.
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.5F, 0.5F, 1.0F);
        for (WalletCoin coin : WalletCoin.values()) {
            String label = WalletText.label(coin);
            int center = (ContainerWallet.COIN_X + coin.ordinal() * 18 + 9) * 2;
            fontRenderer.drawString(label, center - fontRenderer.getStringWidth(label) / 2,
                    (ContainerWallet.COIN_Y + 19) * 2, 0x404040);
        }
        GlStateManager.popMatrix();

        fontRenderer.drawString(I18n.format("milifi.wallet.total", WalletText.amount(WalletData.total(wallet.counts))),
                8, TOTAL_Y, 0x404040);
        String status = WalletText.status(wallet);
        int color = WalletText.statusColor(wallet);
        if (status.isEmpty() && !wallet.viewerOwns && !wallet.ownerName.isEmpty()) {
            status = I18n.format("milifi.wallet.status.viewonly", wallet.ownerName);   // steht dauerhaft da
            color = 0x404040;
        }
        if (!status.isEmpty()) {
            fontRenderer.drawString(fontRenderer.trimStringToWidth(status, xSize - 16), 8, STATUS_Y, color);
        }
        fontRenderer.drawString(I18n.format("container.inventory"), ContainerWallet.INV_X + 1,
                ContainerWallet.INV_TOP - 10, 0x404040);
        GlStateManager.enableLighting();
        GlStateManager.enableDepth();
    }

    private String title() {
        if (wallet.viewerOwns) {
            return I18n.format("milifi.wallet.title.own");
        }
        if (wallet.ownerName.isEmpty()) {
            return I18n.format("item.wallet.name");
        }
        return I18n.format("milifi.wallet.title", wallet.ownerName);
    }

    private static int coinX(WalletCoin coin) {
        return ContainerWallet.COIN_X + 1 + coin.ordinal() * 18;
    }

    /** Die Anzahl unten rechts im Platz, wie bei Vanilla - laengeres halb so gross. */
    private void count(String text, int x, int y) {
        int width = fontRenderer.getStringWidth(text);
        if (width <= 16) {
            fontRenderer.drawStringWithShadow(text, x + 17 - width, y + 9, 0xFFFFFF);
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.5F, 0.5F, 1.0F);
        fontRenderer.drawStringWithShadow(text, (x + 17) * 2 - width, (y + 12) * 2, 0xFFFFFF);
        GlStateManager.popMatrix();
    }

    /** Ein Fensterhintergrund wie die Vanilla-Textur: hellgrau, oben links hell, unten rechts dunkel. */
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

    /**
     * Ein Kaestchen mit Beschriftung im Stil des Fensters - Vanilla hat keins,
     * das von Forge ist fuer dunklen Hintergrund gemacht. An: ein gruenes Feld.
     */
    private static final class Toggle extends GuiButton {
        boolean on;

        Toggle(int id, int y, String label, FontRenderer font) {
            super(id, 0, y, 12 + font.getStringWidth(label), 11, label);
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!visible) {
                return;
            }
            hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
            slotBox(x, y + 1, 9);
            if (on) {
                drawRect(x + 2, y + 3, x + 7, y + 8, enabled ? 0xFF2E9E2E : 0xFF6E8E6E);
            }
            if (hovered && enabled) {
                drawRect(x + 1, y + 2, x + 8, y + 9, 0x50FFFFFF);
            }
            mc.fontRenderer.drawString(displayString, x + 12, y + 2, enabled ? 0x404040 : 0x808080);
        }
    }

    /** Ein vertieftes Feld: oben links dunkel, unten rechts hell. */
    private static void slotBox(int x, int y, int size) {
        drawRect(x, y, x + size, y + size, 0xFF8B8B8B);
        drawRect(x, y, x + size - 1, y + 1, 0xFF373737);
        drawRect(x, y, x + 1, y + size - 1, 0xFF373737);
        drawRect(x + 1, y + size - 1, x + size, y + size, 0xFFFFFFFF);
        drawRect(x + size - 1, y + 1, x + size, y + size, 0xFFFFFFFF);
    }

    /** Ein Platz, 18 x 18: oben links dunkel, unten rechts hell. */
    private static void slot(int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0xFF8B8B8B);
        drawRect(x, y, x + 17, y + 1, 0xFF373737);
        drawRect(x, y, x + 1, y + 17, 0xFF373737);
        drawRect(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        drawRect(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }
}
