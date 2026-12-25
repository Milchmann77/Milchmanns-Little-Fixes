package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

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
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;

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
 *
 * Andere Mods haengen dort auch Knoepfe hin: Quarks Ablege-Knopf (Store to
 * Chests) sitzt im Inventar 30 Pixel unter dem Ergebnisfeld, 16 x 16 gross,
 * die Truhe darauf kleiner gezeichnet - sein unsichtbarer oberer Rand reichte
 * in diesen Knopf hinein. Quarks Knopf kommt in der Liste zuerst, sein Klick
 * bricht die Kette ab (abgebrochenes ActionPerformedEvent), und dieser Knopf
 * kam nie dran - statt umzublaettern, legte Quark das Inventar in Truhen in der
 * Naehe ab, wenn welche da waren. Darum:
 * - Er setzt sich dorthin, wo er keinen anderen Knopf ueberdeckt (place).
 * - Und was auf ihm geklickt wird, gehoert ihm, auch wenn ein Knopf darunter
 *   zuerst an der Reihe ist (onAction) - er wird zuletzt gezeichnet, liegt
 *   also oben.
 *
 * Tinkers' Werkbaenke (Mantles GuiMultiModule) bestehen aus mehreren Fenstern:
 * dem eigentlichen und Teilen daneben (Reiter oben, eine Truhe links). Jeder
 * Teil meldet sich mit einem eigenen InitGuiEvent - die zaehlen hier nicht,
 * nur das offene Fenster (onInit). Und ausserhalb des Zeichnens umfasst das
 * Fenster auch diese Teile; seine Felder liegen relativ zum eigentlichen
 * Fenster, das es nur beim Zeichnen einstellt. Darum setzt sich der Knopf
 * beim Zeichnen an seinen Platz (ChoiceButton.drawButton).
 */
@SideOnly(Side.CLIENT)
public class RecipeChoiceButton {

    /** Eine Nummer, die kein anderes Fenster fuer seine Knoepfe nimmt. */
    static final int BUTTON_ID = 0x4D52;
    static final int HEIGHT = 11;
    /** Abstand unter dem Ergebnisfeld - der grosse Rahmen der Werkbank reicht 5 Pixel ueber das Feld. */
    static final int GAP = 7;
    /** Der kleinere Abstand, wenn dort ein anderer Knopf liegt: gleich unter einem gewoehnlichen Rahmen (1 Pixel). */
    static final int NEAR = 2;

    private GuiContainer gui;
    private Slot result;
    private InventoryCrafting matrix;
    private ChoiceButton button;
    /** Die Knoepfe des Fensters (GuiScreen.buttonList) - auch die, die andere Mods hineinlegen. */
    private List<GuiButton> buttons = Collections.emptyList();

    private List<IRecipe> recipes = Collections.emptyList();
    private List<ItemStack> outputs = Collections.emptyList();
    private long fingerprint;
    private ItemStack shown = ItemStack.EMPTY;
    private int index = -1;

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.getGui() != Minecraft.getMinecraft().currentScreen) {
            return;   // ein Teil eines Fensters (Tinkers' Reiter, die Truhe daneben), nicht das Fenster selbst
        }
        this.gui = null;
        this.button = null;
        this.buttons = Collections.emptyList();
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
        this.button = new ChoiceButton(this);
        this.buttons = event.getButtonList();
        // Hinten anhaengen, nicht vorne einfuegen: manche Fenster greifen ueber die Stelle in der Liste auf ihre Knoepfe zu.
        this.buttons.add(this.button);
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

    /**
     * Klick auf den Knopf. Liegt ein anderer Knopf mit unter der Maus und kommt in
     * der Liste vorher dran (Quarks Ablege-Knopf), kommt dessen Ereignis zuerst -
     * dann wird es hier abgebrochen und umgeblaettert: Der Klick lag auf diesem
     * Knopf, und den sieht man oben. Abgebrochen erreicht das Ereignis Quark nicht
     * mehr, und Minecraft fragt danach keinen weiteren Knopf.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (this.button == null || event.getGui() != this.gui) {
            return;
        }
        if (event.getButton() != this.button && !clickedHere()) {
            return;
        }
        event.setCanceled(true);
        this.button.playPressSound(Minecraft.getMinecraft().getSoundHandler());
        RecipeChoiceNetwork.sendCycle(this.gui.inventorySlots.windowId, GuiScreen.isShiftKeyDown() ? -1 : 1);
    }

    /** Zutaten oder Ergebnis geaendert? Dann Rezepte, Nummer und Beschriftung neu - den Platz sucht er beim Zeichnen. */
    private void refresh() {
        Minecraft mc = Minecraft.getMinecraft();
        long now = RecipeChoice.fingerprint(this.matrix);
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
    }

    /**
     * Wohin der Knopf kommt - nach seiner Breite, den Feldern und den anderen
     * Knoepfen im Fenster. Beim Zeichnen gerufen: Dann hat das Fenster seine Lage
     * so eingestellt, wie es seine Felder zeichnet.
     */
    void place(ChoiceButton drawn) {
        if (drawn != this.button || this.gui == null) {
            return;
        }
        int width = this.button.width;
        int left = this.gui.getGuiLeft();
        int top = this.gui.getGuiTop();
        // innerhalb des Fensters bleiben: ein Klick daneben liesse sonst ein gehaltenes Item fallen
        int x = Math.max(0, Math.min(this.result.xPos + 8 - width / 2, this.gui.getXSize() - width));
        int below = this.result.yPos + 16 + GAP;
        int above = this.result.yPos - GAP - HEIGHT;
        // Die erste Stelle, die weder ein Feld noch einen anderen Knopf verdeckt: unter dem
        // Feld, dicht darunter, darueber, dicht darueber. Im Inventar mit Quark ist es "dicht
        // darunter" - mit vollem Abstand reichte Quarks Ablege-Knopf hinein.
        int[] tries = {below, this.result.yPos + 16 + NEAR, above, this.result.yPos - NEAR - HEIGHT};
        int y = -1;
        for (int t : tries) {
            if (t >= 0 && t + HEIGHT <= this.gui.getYSize() && !coversSlot(x, t, width)
                    && !coversButton(left + x, top + t, width)) {
                y = t;
                break;
            }
        }
        if (y < 0) {
            // ueberall etwas im Weg: wie bisher - unten, ausser dort liegt ein Feld
            y = coversSlot(x, below, width) ? Math.max(0, above) : below;
        }
        this.button.x = left + x;
        this.button.y = top + y;
    }

    /** Laege der Knopf (auf dem Bildschirm gerechnet) auf einem anderen sichtbaren Knopf? */
    private boolean coversButton(int x, int y, int width) {
        for (GuiButton other : this.buttons) {
            if (other == null || other == this.button || !other.visible) {
                continue;
            }
            if (other.x < x + width && other.x + other.width > x && other.y < y + HEIGHT && other.y + other.height > y) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gilt der Mausklick, den Minecraft gerade verteilt, diesem Knopf? Dieselbe Rechnung
     * wie in GuiScreen.handleMouseInput - und nur fuer das Druecken der linken Taste, mit
     * der Minecraft Knoepfe ausloest.
     */
    private boolean clickedHere() {
        if (!this.button.visible || !Mouse.getEventButtonState() || Mouse.getEventButton() != 0) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int mouseX = Mouse.getEventX() * this.gui.width / mc.displayWidth;
        int mouseY = this.gui.height - Mouse.getEventY() * this.gui.height / mc.displayHeight - 1;
        return this.button.mousePressed(mc, mouseX, mouseY);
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

        @Nullable
        private final RecipeChoiceButton owner;

        ChoiceButton(@Nullable RecipeChoiceButton owner) {
            super(BUTTON_ID, 0, 0, 18, HEIGHT, "");
            this.owner = owner;
            this.visible = false;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!this.visible) {
                return;
            }
            if (this.owner != null) {
                this.owner.place(this);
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
