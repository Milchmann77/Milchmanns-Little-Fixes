package net.milchmann77.milifi.client;

import net.milchmann77.milifi.chest.ChestType;
import net.milchmann77.milifi.chest.ContainerShieldedChest;
import net.milchmann77.milifi.chest.TileEntityShieldedChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster der Blei- und Wolframtruhe - gezeichnet statt aus einer Textur,
 * damit jede Groesse passt: der graue Kasten mit hellem und dunklem Rand wie
 * bei Minecraft, dazu je Platz das vertiefte Feld.
 */
@SideOnly(Side.CLIENT)
public class GuiShieldedChest extends GuiContainer {

    private static final int BLACK = 0xFF000000;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int BODY = 0xFFC6C6C6;
    private static final int SLOT_DARK = 0xFF373737;
    private static final int SLOT_INSIDE = 0xFF8B8B8B;
    private static final int TEXT = 0x404040;

    private final TileEntityShieldedChest chest;
    private final InventoryPlayer playerInventory;
    private final ChestType type;

    public GuiShieldedChest(InventoryPlayer playerInventory, TileEntityShieldedChest chest) {
        super(new ContainerShieldedChest(playerInventory, chest));
        this.chest = chest;
        this.playerInventory = playerInventory;
        this.type = chest.type();
        this.xSize = type.guiWidth();
        this.ySize = type.guiHeight();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        if (type.titled()) {
            fontRenderer.drawString(chest.getDisplayName().getUnformattedText(), type.chestLeft(), 6, TEXT);
            fontRenderer.drawString(playerInventory.getDisplayName().getUnformattedText(), type.inventoryLeft(),
                    type.inventoryTop() - 11, TEXT);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        panel(guiLeft, guiTop, xSize, ySize);
        for (Slot slot : inventorySlots.inventorySlots) {
            slot(guiLeft + slot.xPos - 1, guiTop + slot.yPos - 1);
        }
    }

    /** Der Kasten: schwarzer Rand mit runden Ecken, oben links hell, unten rechts dunkel. */
    private static void panel(int x, int y, int w, int h) {
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, BLACK);
        drawRect(x + 2, y, x + w - 2, y + 1, BLACK);
        drawRect(x + 2, y + h - 1, x + w - 2, y + h, BLACK);
        drawRect(x, y + 2, x + 1, y + h - 2, BLACK);
        drawRect(x + w - 1, y + 2, x + w, y + h - 2, BLACK);
        drawRect(x + 1, y + 1, x + w - 3, y + h - 3, LIGHT);
        drawRect(x + 3, y + 3, x + w - 1, y + h - 1, SHADOW);
        drawRect(x + 3, y + 3, x + w - 3, y + h - 3, BODY);
        drawRect(x + 1, y + 1, x + 2, y + 2, BLACK);
        drawRect(x + w - 2, y + h - 2, x + w - 1, y + h - 1, BLACK);
    }

    /** Ein Platz, 18 x 18: oben links dunkel, unten rechts hell. */
    private static void slot(int x, int y) {
        drawRect(x, y, x + 18, y + 18, SLOT_DARK);
        drawRect(x + 1, y + 1, x + 18, y + 18, LIGHT);
        drawRect(x + 1, y + 1, x + 17, y + 17, SLOT_INSIDE);
    }
}
