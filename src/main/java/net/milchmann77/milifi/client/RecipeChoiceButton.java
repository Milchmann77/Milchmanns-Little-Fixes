package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.crafting.RecipeChoice;
import net.milchmann77.milifi.crafting.RecipeChoiceNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Knopf der Rezeptwahl (crafting/RecipeChoice) unter dem Ergebnisfeld - in
 * jedem Fenster mit Minecrafts Ergebnisfeld (SlotCrafting): Werkbank, auch die
 * von FastWorkbench, das 2x2-Feld im Inventar und die Werkbaenke anderer Mods,
 * soweit sie es nutzen.
 *
 * Zu sehen ist er nur, wenn mindestens zwei Rezepte auf die Zutaten passen. Er
 * zeigt, das wievielte gerade dran ist ("2/3"); Klick schaltet weiter,
 * Shift-Klick zurueck. Der Tooltip listet alle mit ihrer Mod. Welche Rezepte
 * passen, rechnet der Client selbst aus - nur wenn sich die Zutaten aendern;
 * welches gerade dran ist, sieht er am Ergebnis, das der Server schickt.
 */
@SideOnly(Side.CLIENT)
public class RecipeChoiceButton {

    /** Eine Nummer, die kein anderes Fenster fuer seine Knoepfe nimmt. */
    static final int BUTTON_ID = 0x4D52;
    static final int HEIGHT = 11;
    /** Abstand unter dem Ergebnisfeld - der grosse Rahmen der Werkbank reicht 5 Pixel ueber das Feld. */
    static final int GAP = 7;

    private GuiContainer gui;
    private Slot result;
    private InventoryCrafting matrix;
    private ChoiceButton button;

    private List<IRecipe> recipes = Collections.emptyList();
    private List<ItemStack> outputs = Collections.emptyList();
    private long fingerprint;
    private ItemStack shown = ItemStack.EMPTY;
    private int index = -1;

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        this.gui = null;
        this.button = null;
        if (!Milchmann77ConfigHandler.craftingRecipeChoice || !(event.getGui() instanceof GuiContainer)) {
            return;
        }
        GuiContainer screen = (GuiContainer) event.getGui();
        Slot slot = RecipeChoice.resultSlot(screen.inventorySlots);
        InventoryCrafting inv = RecipeChoice.craftMatrix(slot);
        if (inv == null) {
            return;
        }
        this.gui = screen;
        this.result = slot;
        this.matrix = inv;
        this.recipes = Collections.emptyList();
        this.outputs = Collections.emptyList();
        this.fingerprint = Long.MIN_VALUE;
        this.shown = ItemStack.EMPTY;
        this.index = -1;
        this.button = new ChoiceButton();
        event.getButtonList().add(this.button);
    }

    @SubscribeEvent
    public void onDrawPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (this.button == null || event.getGui() != this.gui) {
            return;
        }
        refresh();
    }

    @SubscribeEvent
    public void onDrawPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (this.button == null || event.getGui() != this.gui || !this.button.visible
                || !this.button.isMouseOver()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        List<String> lines = new ArrayList<String>();
        lines.add(I18n.format("milifi.recipe_choice.title", this.index < 0 ? "?" : this.index + 1, this.recipes.size()));
        for (int i = 0; i < this.recipes.size(); i++) {
            ItemStack out = this.outputs.get(i);
            String text = out.isEmpty() ? "?" : out.getCount() + "x " + out.getDisplayName();
            lines.add((i == this.index ? TextFormatting.YELLOW + "\u00bb " : TextFormatting.GRAY + "   ") + text
                    + TextFormatting.DARK_GRAY + " (" + modName(this.recipes.get(i)) + ")");
        }
        lines.add(TextFormatting.DARK_GRAY + I18n.format("milifi.recipe_choice.hint"));
        lines.add(TextFormatting.DARK_GRAY + I18n.format("milifi.recipe_choice.remembered"));
        GuiUtils.drawHoveringText(lines, event.getMouseX(), event.getMouseY(), this.gui.width, this.gui.height, -1,
                mc.fontRenderer);
    }

    @SubscribeEvent
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (this.button == null || event.getButton() != this.button || event.getGui() != this.gui) {
            return;
        }
        event.setCanceled(true);
        this.button.playPressSound(Minecraft.getMinecraft().getSoundHandler());
        RecipeChoiceNetwork.sendCycle(this.gui.inventorySlots.windowId, GuiScreen.isShiftKeyDown() ? -1 : 1);
    }

    /** Zutaten oder Ergebnis geaendert? Dann Rezepte, Nummer, Beschriftung und Platz neu. */
    private void refresh() {
        Minecraft mc = Minecraft.getMinecraft();
        long now = fingerprint(this.matrix);
        if (now != this.fingerprint) {
            this.fingerprint = now;
            this.recipes = mc.world == null ? Collections.<IRecipe>emptyList() : RecipeChoice.allMatching(this.matrix, mc.world);
            List<ItemStack> list = new ArrayList<ItemStack>(this.recipes.size());
            for (IRecipe recipe : this.recipes) {
                list.add(RecipeChoice.result(recipe, this.matrix));
            }
            this.outputs = list;
            this.shown = null;
        }
        ItemStack stack = this.result.getStack();
        if (this.shown == null || !ItemStack.areItemStacksEqual(stack, this.shown)) {
            this.shown = stack.copy();
            this.index = RecipeChoice.indexOf(this.outputs, stack);
        }
        this.button.visible = this.recipes.size() >= 2 && !stack.isEmpty();
        if (!this.button.visible) {
            return;
        }
        FontRenderer font = mc.fontRenderer;
        this.button.displayString = (this.index < 0 ? "?" : String.valueOf(this.index + 1)) + "/" + this.recipes.size();
        this.button.width = Math.max(18, font.getStringWidth(this.button.displayString) + 8);
        int left = this.gui.getGuiLeft();
        int top = this.gui.getGuiTop();
        // innerhalb des Fensters bleiben: ein Klick daneben liesse sonst ein gehaltenes Item fallen
        int x = Math.max(0, Math.min(this.result.xPos + 8 - this.button.width / 2, this.gui.getXSize() - this.button.width));
        int y = this.result.yPos + 16 + GAP;
        if (coversSlot(x, y, this.button.width)) {
            y = Math.max(0, this.result.yPos - GAP - HEIGHT);   // unten liegt ein anderes Feld: dann darueber
        }
        this.button.x = left + x;
        this.button.y = top + y;
    }

    /** Laege der Knopf (im Fenster gerechnet) auf einem Feld? */
    private boolean coversSlot(int x, int y, int width) {
        for (Slot slot : this.gui.inventorySlots.inventorySlots) {
            if (slot.xPos < x + width && slot.xPos + 16 > x && slot.yPos < y + HEIGHT && slot.yPos + 16 > y) {
                return true;
            }
        }
        return false;
    }

    /** Was im Feld liegt, als Zahl - ohne die Menge: weniger Zutaten aendern nichts an den Rezepten. */
    private static long fingerprint(InventoryCrafting inv) {
        long hash = 17;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            hash = hash * 31 + i;
            if (!stack.isEmpty()) {
                hash = hash * 31 + Item.getIdFromItem(stack.getItem());
                hash = hash * 31 + stack.getMetadata();
                hash = hash * 31 + (stack.getTagCompound() == null ? 0 : stack.getTagCompound().hashCode());
            }
        }
        return hash;
    }

    private static String modName(IRecipe recipe) {
        ResourceLocation id = recipe.getRegistryName();
        if (id == null) {
            return "?";
        }
        ModContainer mod = Loader.instance().getIndexedModList().get(id.getResourceDomain());
        return mod != null ? mod.getName() : "minecraft".equals(id.getResourceDomain()) ? "Minecraft" : id.getResourceDomain();
    }

    /** Ein kleiner Knopf im Stil der Felder: grau, beim Darueberfahren heller. */
    static final class ChoiceButton extends GuiButton {

        ChoiceButton() {
            super(BUTTON_ID, 0, 0, 18, HEIGHT, "");
            this.visible = false;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!this.visible) {
                return;
            }
            this.hovered = mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.width && mouseY < this.y + this.height;
            drawRect(this.x, this.y, this.x + this.width, this.y + this.height, this.hovered ? 0xFFFFFFFF : 0xFF373737);
            drawRect(this.x + 1, this.y + 1, this.x + this.width - 1, this.y + this.height - 1,
                    this.hovered ? 0xFF9C9C9C : 0xFF8B8B8B);
            FontRenderer font = mc.fontRenderer;
            int textWidth = font.getStringWidth(this.displayString);
            font.drawStringWithShadow(this.displayString, this.x + (this.width - textWidth) / 2.0F, this.y + 2,
                    this.hovered ? 0xFFFFA0 : 0xFFFFFF);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
