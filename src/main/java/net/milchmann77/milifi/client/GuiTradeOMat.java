package net.milchmann77.milifi.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import net.milchmann77.milifi.compat.ic2.ContainerTradeOMat;
import net.milchmann77.milifi.compat.ic2.TradeOMat;
import net.milchmann77.milifi.compat.ic2.TradeOMatMoney;
import net.milchmann77.milifi.compat.ic2.TradeOMatNetwork;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletMoney;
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
 * Das Fenster des Tausch-O-Maten (compat/ic2/ContainerTradeOMat), gezeichnet wie die Vanilla-Fenster, ohne
 * eigene Textur.
 *
 * Besitzer: oben die Richtung (Verkauf/Ankauf) als Knopf, darunter die Ware je Handel, das Preisfeld mit
 * "OK", Lager und Zahl der Handel, das Geld in den Kisten mit Einwurf und "Kasse leeren".
 * Kunde: oben das Angebot (Ware, Preis, Vorrat) - nur zum Lesen -, darunter Einwurf und Geldboerse mit dem
 * Guthaben, rechts der Platz fuer die Ware, "Geld zurueck".
 */
@SideOnly(Side.CLIENT)
public class GuiTradeOMat extends GuiContainer {

    private static final long STATUS_MILLIS = 6000L;
    private static final int TEXT = 0x404040;
    private static final int GRAY = 0x808080;
    private static final int GOOD = 0x1E6B1E;
    private static final int BAD = 0xA01010;

    // Besitzer
    private static final int PRICE_Y = 65;
    private static final int INFO_Y = 90;
    private static final int TILL_Y = 101;
    private static final int OWNER_STATUS_Y = 137;
    // Kunde
    private static final int OFFER_Y = 17;
    private static final int OFFER_H = 42;
    private static final int BACK_Y = 86;
    private static final int CUSTOMER_STATUS_Y = 110;

    private final ContainerTradeOMat tom;
    private GuiButton mode;
    private GuiTextField priceField;
    private GuiButton setPrice;
    private GuiButton withdraw;
    private GuiButton moneyBack;
    private boolean priceFilled;

    public GuiTradeOMat(ContainerTradeOMat container) {
        super(container);
        this.tom = container;
        this.xSize = ContainerTradeOMat.WIDTH;
        this.ySize = ContainerTradeOMat.height(container.owner);
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        if (tom.owner) {
            String text = priceField == null ? "" : priceField.getText();
            mode = addButton(new GuiButton(1, guiLeft + 7, guiTop + 17, xSize - 14, 20, ""));
            priceField = new GuiTextField(0, fontRenderer, guiLeft + 40, guiTop + PRICE_Y, 100, 18);
            priceField.setMaxStringLength(24);
            priceField.setValidator(GuiTradeOMat::allowedInput);
            priceField.setText(text);
            setPrice = addButton(new GuiButton(2, guiLeft + 144, guiTop + PRICE_Y - 1, xSize - 151, 20,
                    I18n.format("milifi.tradeomat.button.price")));
            withdraw = addButton(new GuiButton(3, guiLeft + 30, guiTop + ContainerTradeOMat.DEPOSIT_Y - 1, 90, 20,
                    I18n.format("milifi.tradeomat.button.withdraw")));
        } else {
            moneyBack = addButton(new GuiButton(4, guiLeft + 7, guiTop + BACK_Y, 90, 20,
                    I18n.format("milifi.tradeomat.button.moneyback")));
        }
        updateButtons();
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
        if (priceField != null) {
            priceField.updateCursorCounter();
            // Der Preis aus dem ersten Stand des Servers, solange nichts getippt ist.
            if (!priceFilled && tom.stateVersion > 0) {
                priceFilled = true;
                if (priceField.getText().isEmpty() && tom.price > 0) {
                    priceField.setText(WalletMoney.format(tom.price, WalletText.thousands(), WalletText.decimal()));
                }
            }
        }
        updateButtons();
    }

    private void updateButtons() {
        if (tom.owner) {
            mode.displayString = I18n.format(tom.mode == TradeOMat.BUY ? "milifi.tradeomat.mode.buy"
                    : "milifi.tradeomat.mode.sell");
            long typed = WalletMoney.parse(priceField.getText());
            setPrice.enabled = typed > 0 && typed <= TradeOMatMoney.MAX_PRICE;
            withdraw.enabled = tom.till > 0;
        } else {
            moneyBack.enabled = tom.credit > 0 || tom.walletTotal != -1L || tom.getSlot(0).getHasStack();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button == mode) {
            byte next = tom.mode == TradeOMat.BUY ? TradeOMat.SELL : TradeOMat.BUY;
            TradeOMatNetwork.sendAction(tom.windowId, ContainerTradeOMat.SET_MODE, next);
        } else if (button == setPrice) {
            sendPrice();
        } else if (button == withdraw) {
            TradeOMatNetwork.sendAction(tom.windowId, ContainerTradeOMat.WITHDRAW, 0L);
        } else if (button == moneyBack) {
            TradeOMatNetwork.sendAction(tom.windowId, ContainerTradeOMat.MONEY_BACK, 0L);
        }
    }

    private void sendPrice() {
        long cents = WalletMoney.parse(priceField.getText());
        if (cents <= 0 || cents > TradeOMatMoney.MAX_PRICE) {
            tom.applyStatus(ContainerTradeOMat.INVALID, 0L, 0L, "");
            return;
        }
        priceField.setFocused(false);
        TradeOMatNetwork.sendAction(tom.windowId, ContainerTradeOMat.SET_PRICE, cents);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (priceField != null && priceField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                super.keyTyped(typedChar, keyCode);
            } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                sendPrice();
            } else {
                priceField.textboxKeyTyped(typedChar, keyCode);   // "E" schliesst hier nicht das Fenster
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (priceField != null) {
            priceField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (!mc.player.inventory.getItemStack().isEmpty()) {
            return;
        }
        List<String> tip = tooltip(mouseX, mouseY);
        if (tip != null) {
            drawHoveringText(tip, mouseX, mouseY);
        } else if (!tom.owner && !tom.goods.isEmpty() && isPointInRegion(12, OFFER_Y + 4, 16, 16, mouseX, mouseY)) {
            renderToolTip(tom.goods, mouseX, mouseY);
        } else {
            renderHoveredToolTip(mouseX, mouseY);
        }
    }

    /** Erklaerungen zu leeren Plaetzen und zur Richtung; null, wenn die Maus nicht darauf ist. */
    private List<String> tooltip(int mouseX, int mouseY) {
        Slot hovered = getSlotUnderMouse();
        boolean buying = tom.mode == TradeOMat.BUY;
        if (tom.owner) {
            if (mode.isMouseOver()) {
                return hint(buying ? "milifi.tradeomat.mode.buy" : "milifi.tradeomat.mode.sell",
                        I18n.format("milifi.tradeomat.mode.tip"));
            }
            if (hovered == tom.getSlot(0) && !hovered.getHasStack()) {
                return hint("milifi.tradeomat.goods",
                        I18n.format(buying ? "milifi.tradeomat.goods.tip.buy" : "milifi.tradeomat.goods.tip.sell"));
            }
            if (hovered == tom.getSlot(1) && !hovered.getHasStack()) {
                return hint("milifi.tradeomat.deposit", I18n.format("milifi.tradeomat.deposit.tip"));
            }
            String till = I18n.format("milifi.tradeomat.till", WalletText.amount(tom.till));
            int tillWidth = fontRenderer.getStringWidth(till);
            if (isPointInRegion(8, TILL_Y - 1, Math.min(tillWidth, xSize / 2), 10, mouseX, mouseY)) {
                return hint("milifi.tradeomat.till.name", I18n.format("milifi.tradeomat.till.tip"));
            }
            return null;
        }
        if (hovered == tom.getSlot(0) && !hovered.getHasStack()) {
            return hint("milifi.tradeomat.coin", I18n.format("milifi.tradeomat.coin.tip"));
        }
        if (hovered == tom.getSlot(1) && !hovered.getHasStack()) {
            return hint("milifi.tradeomat.wallet",
                    I18n.format(buying ? "milifi.tradeomat.wallet.tip.buy" : "milifi.tradeomat.wallet.tip.sell"));
        }
        if (hovered == tom.getSlot(2) && !hovered.getHasStack()) {
            if (buying) {
                return hint("milifi.tradeomat.ware.in", tom.goods.isEmpty() || tom.price <= 0 ? ""
                        : I18n.format("milifi.tradeomat.ware.in.tip", goodsText(tom.goods),
                                WalletText.amount(tom.price)));
            }
            return hint("milifi.tradeomat.ware.out", I18n.format("milifi.tradeomat.ware.out.tip"));
        }
        return null;
    }

    /** Ueberschrift und Erklaerung, die Erklaerung grau und umbrochen. */
    private List<String> hint(String titleKey, String text) {
        List<String> lines = new ArrayList<String>();
        lines.add(I18n.format(titleKey));
        if (!text.isEmpty()) {
            for (String line : fontRenderer.listFormattedStringToWidth(text, 200)) {
                lines.add(TextFormatting.GRAY + line);
            }
        }
        return lines;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        panel(guiLeft, guiTop, xSize, ySize);
        if (!tom.owner) {
            inset(guiLeft + 7, guiTop + OFFER_Y, xSize - 14, OFFER_H, 0xFFB9B9B9);
            slot(guiLeft + 11, guiTop + OFFER_Y + 3);
        }
        for (Slot s : inventorySlots.inventorySlots) {
            slot(guiLeft + s.xPos - 1, guiTop + s.yPos - 1);
        }
        if (priceField != null) {
            priceField.drawTextBox();
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        GlStateManager.disableLighting();
        String title = ic2Name();
        fontRenderer.drawString(title, 8, 6, TEXT);
        String who = tom.owner ? I18n.format("milifi.tradeomat.owner.self")
                : tom.ownerName.isEmpty() ? "" : I18n.format("milifi.tradeomat.owner", tom.ownerName);
        int room = xSize - 16 - fontRenderer.getStringWidth(title) - 8;
        who = fontRenderer.trimStringToWidth(who, Math.max(0, room));
        fontRenderer.drawString(who, xSize - 8 - fontRenderer.getStringWidth(who), 6, GRAY);
        if (tom.owner) {
            drawOwner();
        } else {
            drawCustomer();
        }
        drawStatus(tom.owner ? OWNER_STATUS_Y : CUSTOMER_STATUS_Y);
        int invTop = tom.owner ? ContainerTradeOMat.OWNER_INV_TOP : ContainerTradeOMat.CUSTOMER_INV_TOP;
        fontRenderer.drawString(I18n.format("container.inventory"), ContainerTradeOMat.INV_X + 1, invTop - 10, TEXT);
        GlStateManager.enableLighting();
    }

    /** Der Name des Blocks, wie IC2 ihn zeigt (deutsch "Tausch-O-Mat"). */
    private static String ic2Name() {
        String name = ic2.core.init.Localization.translate("ic2.te.trade_o_mat");
        return name == null || name.isEmpty() || name.startsWith("ic2.") ? I18n.format("milifi.tradeomat.title") : name;
    }

    private void drawOwner() {
        boolean buying = tom.mode == TradeOMat.BUY;
        int x = ContainerTradeOMat.GOODS_X + 22;
        fontRenderer.drawString(I18n.format("milifi.tradeomat.goods"), x, ContainerTradeOMat.GOODS_Y + 1, GRAY);
        String goods = tom.goods.isEmpty() ? I18n.format("milifi.tradeomat.goods.empty") : goodsText(tom.goods);
        fontRenderer.drawString(fit(goods, xSize - 8 - x), x, ContainerTradeOMat.GOODS_Y + 11,
                tom.goods.isEmpty() ? BAD : TEXT);

        fontRenderer.drawString(I18n.format("milifi.tradeomat.price"), 8, PRICE_Y + 5, TEXT);
        if (priceField.getText().isEmpty() && !priceField.isFocused()) {
            fontRenderer.drawString(I18n.format("milifi.tradeomat.price.hint"), 44, PRICE_Y + 5, GRAY);
        }

        // Verkauf: wie oft die Kisten die Ware noch hergeben; Ankauf: wie oft Kasse und Platz noch reichen.
        long left = buying ? (tom.price > 0 ? Math.min(tom.till / tom.price, tom.room) : 0L) : tom.stock;
        String stock = I18n.format(buying ? "milifi.tradeomat.offer.stock.buy" : "milifi.tradeomat.offer.stock.sell",
                WalletText.number(left));
        String trades = I18n.format("milifi.tradeomat.trades", WalletText.number(tom.trades));
        fontRenderer.drawString(trades, xSize - 8 - fontRenderer.getStringWidth(trades), INFO_Y, GRAY);
        fontRenderer.drawString(fit(stock, xSize - 20 - fontRenderer.getStringWidth(trades)), 8, INFO_Y,
                left > 0 ? TEXT : BAD);
        String room = buying ? I18n.format("milifi.tradeomat.room", WalletText.number(tom.room)) : "";
        if (!room.isEmpty()) {
            fontRenderer.drawString(room, xSize - 8 - fontRenderer.getStringWidth(room), TILL_Y,
                    tom.room > 0 ? GRAY : BAD);
        }
        String till = I18n.format("milifi.tradeomat.till", WalletText.amount(tom.till));
        fontRenderer.drawString(fit(till, WalletText.amount(tom.till), xSize - 20 - fontRenderer.getStringWidth(room)),
                8, TILL_Y, TEXT);
        if (!tom.getSlot(1).getHasStack()) {
            ghost(WalletCoin.EURO_1.stack(1), ContainerTradeOMat.DEPOSIT_X, ContainerTradeOMat.DEPOSIT_Y);
        }
    }

    private void drawCustomer() {
        boolean buying = tom.mode == TradeOMat.BUY;
        int x = 34;
        int width = xSize - 8 - x - 3;
        boolean offer = tom.price > 0 && !tom.goods.isEmpty();
        if (!tom.goods.isEmpty()) {
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(mc.player, tom.goods, 12, OFFER_Y + 4);
            itemRender.renderItemOverlayIntoGUI(fontRenderer, tom.goods, 12, OFFER_Y + 4, null);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
        }
        if (!offer) {
            fontRenderer.drawString(fit(I18n.format("milifi.tradeomat.offer.none"), width), x, OFFER_Y + 4, GRAY);
        } else {
            String head = I18n.format(buying ? "milifi.tradeomat.offer.buy" : "milifi.tradeomat.offer.sell",
                    goodsText(tom.goods));
            fontRenderer.drawString(fit(head, width), x, OFFER_Y + 3, TEXT);
            String price = I18n.format("milifi.tradeomat.offer.price", WalletText.amount(tom.price));
            fontRenderer.drawString(fit(price, width), x, OFFER_Y + 13, GOOD);
            String stock = I18n.format(buying ? "milifi.tradeomat.offer.stock.buy"
                    : "milifi.tradeomat.offer.stock.sell", WalletText.number(tom.stock));
            fontRenderer.drawString(fit(stock, width), x, OFFER_Y + 23, tom.stock > 0 ? TEXT : BAD);
        }
        if (tom.changed) {
            fontRenderer.drawString(fit(I18n.format("milifi.tradeomat.offer.changed"), width), x, OFFER_Y + 33, BAD);
        }

        int textX = ContainerTradeOMat.WALLET_X + 20;
        int textW = ContainerTradeOMat.WARE_X - 4 - textX;
        String credit = I18n.format("milifi.tradeomat.credit", WalletText.amount(tom.credit));
        fontRenderer.drawString(fit(credit, WalletText.amount(tom.credit), textW), textX,
                ContainerTradeOMat.MONEY_Y + 1, tom.credit > 0 ? GOOD : TEXT);
        String wallet;
        int walletColor = TEXT;
        if (tom.walletTotal == -2L) {
            wallet = I18n.format("milifi.tradeomat.wallet.foreign", tom.walletOwner);
            walletColor = BAD;
        } else if (tom.walletTotal >= 0L) {
            wallet = fit(I18n.format("milifi.tradeomat.wallet.total", WalletText.amount(tom.walletTotal)),
                    WalletText.amount(tom.walletTotal), textW);
        } else {
            wallet = I18n.format(buying ? "milifi.tradeomat.hint.buy" : "milifi.tradeomat.hint.sell");
            walletColor = GRAY;
        }
        fontRenderer.drawString(fit(wallet, textW), textX, ContainerTradeOMat.MONEY_Y + 11, walletColor);

        if (!tom.getSlot(0).getHasStack()) {
            ghost(WalletCoin.EURO_1.stack(1), ContainerTradeOMat.COIN_X, ContainerTradeOMat.MONEY_Y);
        }
        if (!tom.getSlot(1).getHasStack() && MilifiItems.hasWallet()) {
            ghost(new ItemStack(MilifiItems.wallet), ContainerTradeOMat.WALLET_X, ContainerTradeOMat.MONEY_Y);
        }
        if (!tom.getSlot(2).getHasStack() && offer) {
            ghost(tom.goods, ContainerTradeOMat.WARE_X, ContainerTradeOMat.MONEY_Y);
        }
    }

    /** "16x Diamant" - bei einem einzelnen Stueck nur der Name. */
    private static String goodsText(ItemStack goods) {
        String name = goods.getDisplayName();
        return goods.getCount() > 1 ? I18n.format("milifi.tradeomat.count", goods.getCount(), name) : name;
    }

    private void drawStatus(int y) {
        if (tom.status == ContainerTradeOMat.NONE || System.currentTimeMillis() - tom.statusTime > STATUS_MILLIS) {
            return;
        }
        String text = statusText();
        if (!text.isEmpty()) {
            fontRenderer.drawString(fit(text, xSize - 16), 8, y, good(tom.status) ? GOOD : BAD);
        }
    }

    private String statusText() {
        String amount = WalletText.amount(tom.statusAmount);
        String pieces = WalletText.number(tom.statusPieces);
        switch (tom.status) {
            case ContainerTradeOMat.PRICE_SET:
                return I18n.format("milifi.tradeomat.status.price", amount);
            case ContainerTradeOMat.INVALID:
                return I18n.format("milifi.tradeomat.status.invalid");
            case ContainerTradeOMat.MODE_SELL:
                return I18n.format("milifi.tradeomat.status.mode.sell");
            case ContainerTradeOMat.MODE_BUY:
                return I18n.format("milifi.tradeomat.status.mode.buy");
            case ContainerTradeOMat.WITHDRAWN:
                return I18n.format("milifi.tradeomat.status.withdrawn", amount, pieces);
            case ContainerTradeOMat.WITHDRAWN_PART:
                return I18n.format("milifi.tradeomat.status.withdrawn.part", amount, pieces);
            case ContainerTradeOMat.TILL_EMPTY:
                return I18n.format("milifi.tradeomat.status.tillempty");
            case ContainerTradeOMat.DEPOSITED:
                return I18n.format("milifi.tradeomat.status.deposited", amount);
            case ContainerTradeOMat.BOUGHT:
                return I18n.format("milifi.tradeomat.status.bought", pieces, amount);
            case ContainerTradeOMat.SOLD:
                return I18n.format("milifi.tradeomat.status.sold", pieces, amount);
            case ContainerTradeOMat.WALLET_PAID:
                return I18n.format("milifi.tradeomat.status.walletpaid", amount);
            case ContainerTradeOMat.MONEY_BACK_DONE:
                if (tom.statusText.isEmpty()) {
                    return I18n.format("milifi.tradeomat.status.back", amount);
                }
                return tom.statusAmount > 0 ? I18n.format("milifi.tradeomat.status.back.wallet", amount)
                        : I18n.format("milifi.tradeomat.status.back.walletonly");
            case ContainerTradeOMat.NOTHING_BACK:
                return I18n.format("milifi.tradeomat.status.nothingback");
            case ContainerTradeOMat.WALLET_FOREIGN:
                return I18n.format("milifi.tradeomat.status.walletforeign", tom.statusText);
            case ContainerTradeOMat.WALLET_SHORT:
                return I18n.format("milifi.tradeomat.status.walletshort", amount);
            case ContainerTradeOMat.SOLD_OUT:
                return I18n.format("milifi.tradeomat.status.soldout");
            case ContainerTradeOMat.OUTPUT_FULL:
                return I18n.format("milifi.tradeomat.status.outputfull");
            case ContainerTradeOMat.TILL_SHORT:
                return I18n.format("milifi.tradeomat.status.tillshort");
            case ContainerTradeOMat.NO_SPACE:
                return I18n.format("milifi.tradeomat.status.nospace");
            case ContainerTradeOMat.CHANGED:
                return I18n.format("milifi.tradeomat.status.changed");
            case ContainerTradeOMat.LEGACY:
                return I18n.format("milifi.tradeomat.status.legacy", pieces);
            case ContainerTradeOMat.NO_CHANGE:
                return I18n.format("milifi.tradeomat.status.nochange");
            case ContainerTradeOMat.NO_ROOM_MONEY:
                return I18n.format("milifi.tradeomat.status.noroommoney");
            case ContainerTradeOMat.LEGACY_TILL:
                return I18n.format("milifi.tradeomat.status.legacytill", amount, pieces);
            default:
                return "";
        }
    }

    /** Gute Nachricht gruen, schlechte rot. */
    static boolean good(byte status) {
        switch (status) {
            case ContainerTradeOMat.PRICE_SET:
            case ContainerTradeOMat.MODE_SELL:
            case ContainerTradeOMat.MODE_BUY:
            case ContainerTradeOMat.WITHDRAWN:
            case ContainerTradeOMat.WITHDRAWN_PART:
            case ContainerTradeOMat.DEPOSITED:
            case ContainerTradeOMat.BOUGHT:
            case ContainerTradeOMat.SOLD:
            case ContainerTradeOMat.WALLET_PAID:
            case ContainerTradeOMat.MONEY_BACK_DONE:
            case ContainerTradeOMat.LEGACY:
            case ContainerTradeOMat.LEGACY_TILL:
                return true;
            default:
                return false;
        }
    }

    /** Kuerzt auf die Breite. */
    private String fit(String text, int width) {
        return fontRenderer.getStringWidth(text) <= width ? text : fontRenderer.trimStringToWidth(text, width);
    }

    /** Passt "Guthaben: 12.345,67 EUR" nicht, dann wenigstens der Betrag. */
    private String fit(String text, String fallback, int width) {
        return fontRenderer.getStringWidth(text) <= width ? text : fallback;
    }

    /** Ein blasses Bild im leeren Platz: was dort hinein gehoert. */
    private void ghost(ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(mc.player, stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        drawRect(x, y, x + 16, y + 16, 0xA08B8B8B);
        GlStateManager.enableDepth();
    }

    // ------------------------------------------------------------------
    // Rahmen wie die Vanilla-Textur (wie GuiAtm und GuiWallet)
    // ------------------------------------------------------------------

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
