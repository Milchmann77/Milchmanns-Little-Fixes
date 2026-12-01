package net.milchmann77.milifi.client;

import java.awt.Rectangle;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.accelerator.BlockIonAccelerator;
import net.milchmann77.milifi.accelerator.ContainerIonAccelerator;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.accelerator.GasStore;
import net.milchmann77.milifi.accelerator.IonFusion;
import net.milchmann77.milifi.accelerator.TileEntityIonAccelerator;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementNames;
import net.milchmann77.milifi.machine.MachineNetwork;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster des Schwerionenbeschleunigers:
 *
 *   [A]  +  [B]   ====>   [Ausgabe]      Energie
 *   Tank    Tank          Tank  [Fuell]
 *
 *   Am (95) + Ne (10)  ->  2 Db (105)
 *   2,19 Mio. RF  -  56,6 s  -  1.930 RF/t      (oder warum er wartet)
 *
 * Rechts daneben die Seiten der Maschine, wie man vor ihr steht (oben, links,
 * vorne, rechts, unten, hinten): je ein Knopf, was dort hinein- und
 * herausgeht (TileEntityIonAccelerator.SideMode) - Linksklick weiter,
 * Rechtsklick zurueck.
 *
 * Fahren mit der Maus ueber Tanks und Energie zeigt Inhalt und Menge. Hat ein
 * Eingang ein Gas von Mekanism, zeigt sein Tank das Gas (MekanismGasClient). Die
 * Kombination rechnet das Fenster selbst aus dem, was in den Plaetzen liegt
 * und was der Server ueber Tanks und Gase schickt.
 */
@SideOnly(Side.CLIENT)
public class GuiIonAccelerator extends GuiContainer implements ClientMachines.Screen {

    static final ResourceLocation TEXTURE =
            new ResourceLocation(Milchmann77Constants.MODID, "textures/gui/ion_accelerator.png");

    // Lage der Anzeigen im Fenster (Innenmasse) - passend zur Textur
    static final int[] TANK_A = {13, 40, 16, 30};
    static final int[] TANK_B = {49, 40, 16, 30};
    static final int[] TANK_OUT = {113, 40, 16, 30};
    static final int[] ENERGY = {161, 19, 8, 52};
    static final int[] ARROW = {74, 23, 32, 10};

    /** Die Seitenleiste rechts neben dem Fenster. */
    static final int PANEL_W = 54;
    static final int PANEL_H = 62;
    static final int BUTTON = 14;
    /** Knoepfe in der Leiste: oben, links, vorne, rechts, unten, hinten - wie man vor der Maschine steht. */
    static final String[] SIDE_NAMES = {"up", "left", "front", "right", "down", "back"};
    static final int[][] SIDE_AT = {{20, 13}, {4, 29}, {20, 29}, {36, 29}, {20, 45}, {36, 45}};
    /** Je SideMode (nach ordinal: AUTO, A, B, OUT, OFF, AB): Zeichen und Farbe. */
    static final String[] MODE_LABEL = {"*", "A", "B", "\u00bb", "\u00d7", "AB"};
    static final int[] MODE_COLOR = {0xFF8B8B8B, 0xFF3C6FD8, 0xFFD8843C, 0xFF3FA34D, 0xFF6A2424, 0xFF8A55C4};

    private final TileEntityIonAccelerator te;

    public GuiIonAccelerator(InventoryPlayer inventory, TileEntityIonAccelerator te) {
        super(new ContainerIonAccelerator(inventory, te));
        this.te = te;
        this.xSize = 176;
        this.ySize = 186;
    }

    @Override
    public BlockPos machine() {
        return te.getPos();
    }

    @Override
    public void receive(NBTTagCompound data) {
        te.readGuiStateClient(data);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
        List<String> tip = new ArrayList<String>();
        int button = sideButton(mouseX, mouseY);
        if (button >= 0) {
            TileEntityIonAccelerator.SideMode mode = te.side(absolute(button));
            tip.add(I18n.format("milifi.side." + SIDE_NAMES[button]) + ": "
                    + I18n.format("milifi.side_mode." + mode.name().toLowerCase(java.util.Locale.ROOT)));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.side_mode.hint"));
        }
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop;
        tankTip(tip, x, y, TANK_A, te.tankA(), te.gasA());
        tankTip(tip, x, y, TANK_B, te.tankB(), te.gasB());
        tankTip(tip, x, y, TANK_OUT, te.tankOut(), null);
        if (inside(x, y, ENERGY)) {
            tip.add(I18n.format("milifi.machine.energy", MachineGuiDraw.number(te.energy().getEnergyStoredLong()),
                    MachineGuiDraw.number(te.energy().getMaxEnergyStoredLong())));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.energy_used",
                    MachineGuiDraw.number(te.usedLastTick())));
        }
        if (!tip.isEmpty()) {
            drawHoveringText(tip, mouseX, mouseY);
        }
    }

    private static void tankTip(List<String> tip, int x, int y, int[] area, FluidTank tank, @Nullable GasStore gas) {
        if (!inside(x, y, area)) {
            return;
        }
        FluidStack fluid = tank.getFluid();
        if ((fluid == null || fluid.amount <= 0) && gas != null && !gas.isEmpty()) {
            tip.add(I18n.format("milifi.machine.gas", gasName(gas.name())));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.tank_amount",
                    String.format("%,d", gas.amount()), String.format("%,d", gas.capacity())));
            return;
        }
        if (fluid == null || fluid.amount <= 0) {
            tip.add(I18n.format("milifi.machine.tank_empty"));
        } else {
            tip.add(fluid.getLocalizedName());
        }
        tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.tank_amount",
                String.format("%,d", fluid == null ? 0 : fluid.amount), String.format("%,d", tank.getCapacity())));
    }

    /** Der Name eines Gases von Mekanism - unter Mekanisms Namen, sonst der des Elements. */
    public static String gasName(@Nullable String name) {
        String shown = TileEntityIonAccelerator.MEKANISM ? MekanismGasClient.localized(name) : null;
        if (shown != null) {
            return shown;
        }
        Element e = ElementUnits.named(name);
        return e != null ? I18n.format(ElementNames.nameKey(e)) : String.valueOf(name);
    }

    static boolean inside(int x, int y, int[] area) {
        return x >= area[0] && x < area[0] + area[2] && y >= area[1] && y < area[1] + area[3];
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);
        MachineGuiDraw.fluid(guiLeft + TANK_A[0], guiTop + TANK_A[1], TANK_A[2], TANK_A[3], te.tankA().getFluid(),
                te.tankA().getCapacity());
        MachineGuiDraw.fluid(guiLeft + TANK_B[0], guiTop + TANK_B[1], TANK_B[2], TANK_B[3], te.tankB().getFluid(),
                te.tankB().getCapacity());
        gas(TANK_A, te.gasA());
        gas(TANK_B, te.gasB());
        MachineGuiDraw.fluid(guiLeft + TANK_OUT[0], guiTop + TANK_OUT[1], TANK_OUT[2], TANK_OUT[3],
                te.tankOut().getFluid(), te.tankOut().getCapacity());
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        // Skalenstriche ueber die Fluessigkeit
        for (int[] tank : new int[][] {TANK_A, TANK_B, TANK_OUT}) {
            drawTexturedModalRect(guiLeft + tank[0], guiTop + tank[1], 176, 64, tank[2], tank[3]);
        }
        long stored = te.energy().getEnergyStoredLong();
        long max = Math.max(1L, te.energy().getMaxEnergyStoredLong());
        int filled = (int) Math.min(ENERGY[3], stored * ENERGY[3] / max);
        if (stored > 0 && filled == 0) {
            filled = 1;
        }
        drawTexturedModalRect(guiLeft + ENERGY[0], guiTop + ENERGY[1] + ENERGY[3] - filled, 176,
                ENERGY[3] - filled, ENERGY[2], filled);
        IonFusion.Fusion fusion = te.fusion();
        if (fusion != null && te.progress() > 0) {
            int width = Math.min(ARROW[2], te.progress() * ARROW[2] / Math.max(1, fusion.ticks));
            drawTexturedModalRect(guiLeft + ARROW[0], guiTop + ARROW[1], 184, 0, width, ARROW[3]);
        }
        drawSidePanel();
    }

    // ------------------------------------------------------------------
    // Seitenleiste
    // ------------------------------------------------------------------

    /** Wo die Seitenleiste liegt - auch fuer JEI, damit es dort nichts hinlegt. */
    public Rectangle sidePanel() {
        return new Rectangle(guiLeft + xSize + 1, guiTop + 4, PANEL_W, PANEL_H);
    }

    /** Die Seite der Welt hinter einem Knopf - nach der Blickrichtung der Maschine. */
    EnumFacing absolute(int button) {
        EnumFacing front = EnumFacing.NORTH;
        if (te.getWorld() != null) {
            IBlockState state = te.getWorld().getBlockState(te.getPos());
            if (state.getBlock() instanceof BlockIonAccelerator) {
                front = state.getValue(BlockIonAccelerator.FACING);
            }
        }
        switch (button) {
            case 0:
                return EnumFacing.UP;
            case 1:
                return front.rotateY();
            case 2:
                return front;
            case 3:
                return front.rotateYCCW();
            case 4:
                return EnumFacing.DOWN;
            default:
                return front.getOpposite();
        }
    }

    /** Der Knopf unter der Maus - -1: keiner. */
    int sideButton(int mouseX, int mouseY) {
        Rectangle panel = sidePanel();
        for (int i = 0; i < SIDE_AT.length; i++) {
            int x = panel.x + SIDE_AT[i][0];
            int y = panel.y + SIDE_AT[i][1];
            if (mouseX >= x && mouseX < x + BUTTON && mouseY >= y && mouseY < y + BUTTON) {
                return i;
            }
        }
        return -1;
    }

    private void drawSidePanel() {
        Rectangle panel = sidePanel();
        int x = panel.x;
        int y = panel.y;
        int w = panel.width;
        int h = panel.height;
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
        drawRect(x + 2, y, x + w - 2, y + 1, 0xFF000000);
        drawRect(x + 2, y + h - 1, x + w - 2, y + h, 0xFF000000);
        drawRect(x + w - 1, y + 2, x + w, y + h - 2, 0xFF000000);
        drawRect(x + 1, y + 1, x + w - 3, y + h - 3, 0xFFFFFFFF);
        drawRect(x + 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
        drawRect(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFC6C6C6);
        String title = I18n.format("milifi.ion_accelerator.sides");
        fontRenderer.drawString(title, x + (w - fontRenderer.getStringWidth(title)) / 2, y + 3, 0x404040);
        for (int i = 0; i < SIDE_AT.length; i++) {
            int bx = x + SIDE_AT[i][0];
            int by = y + SIDE_AT[i][1];
            TileEntityIonAccelerator.SideMode mode = te.side(absolute(i));
            drawRect(bx, by, bx + BUTTON, by + BUTTON, 0xFF373737);
            drawRect(bx + 1, by + 1, bx + BUTTON, by + BUTTON, 0xFFFFFFFF);
            drawRect(bx + 1, by + 1, bx + BUTTON - 1, by + BUTTON - 1, MODE_COLOR[mode.ordinal()]);
            String label = MODE_LABEL[mode.ordinal()];
            fontRenderer.drawStringWithShadow(label, bx + (BUTTON - fontRenderer.getStringWidth(label)) / 2 + 1,
                    by + 3, 0xFFFFFF);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        int button = sideButton(mouseX, mouseY);
        if (button >= 0 && (mouseButton == 0 || mouseButton == 1)) {
            EnumFacing side = absolute(button);
            TileEntityIonAccelerator.SideMode next = te.side(side).step(mouseButton == 0 ? 1 : -1);
            te.setSide(side, next);   // gleich zeigen, der Server bestaetigt
            MachineNetwork.sendAction(te.getPos(), TileEntityIonAccelerator.ACTION_SIDE,
                    (side.getIndex() << 4) | next.ordinal());
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    /** Ein Klick in die Seitenleiste ist kein Klick daneben - sonst fiele, was man am Mauszeiger haelt. */
    @Override
    protected boolean hasClickedOutside(int mouseX, int mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !sidePanel().contains(mouseX, mouseY);
    }

    /** Ein Gas von Mekanism in einem Eingangstank - mit Mekanisms Textur und Farbe. */
    private void gas(int[] tank, GasStore gas) {
        if (TileEntityIonAccelerator.MEKANISM && !gas.isEmpty()) {
            MekanismGasClient.draw(guiLeft + tank[0], guiTop + tank[1], tank[2], tank[3], gas.name(), gas.amount(),
                    gas.capacity());
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = I18n.format("tile.milifi.ion_accelerator.name");
        fontRenderer.drawString(title, 8, 6, 0x404040);
        fontRenderer.drawString("+", 36, 24, 0x404040);
        fontRenderer.drawString(I18n.format("container.inventory"), ContainerIonAccelerator.INV_X,
                ContainerIonAccelerator.INV_Y - 10, 0x404040);
        String[] lines = info();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int width = fontRenderer.getStringWidth(line);
            if (width > xSize - 12) {
                line = fontRenderer.trimStringToWidth(line, xSize - 16) + "\u2026";
            }
            fontRenderer.drawString(line, 8, 74 + i * 10, i == 0 ? 0x404040 : 0x606060);
        }
    }

    /** Die beiden Zeilen unter den Plaetzen: die Kombination und was sie kostet - oder warum es nicht geht. */
    String[] info() {
        Element a = te.inputA();
        Element b = te.inputB();
        if (a == null || b == null) {
            return new String[] {I18n.format("milifi.ion_accelerator.insert"),
                    I18n.format("milifi.ion_accelerator.insert2")};
        }
        if (a.z + b.z > IonFusion.MAX_Z) {
            return new String[] {a.symbol + " (" + a.z + ") + " + b.symbol + " (" + b.z + ") = " + (a.z + b.z),
                    I18n.format("milifi.ion_accelerator.too_heavy", IonFusion.MAX_Z)};
        }
        IonFusion.Fusion fusion = IonFusion.of(a, b);
        if (fusion == null) {
            return new String[] {"", ""};
        }
        String recipe = a.symbol + " (" + a.z + ") + " + b.symbol + " (" + b.z + ") \u2192 2 " + fusion.product.symbol
                + " (" + fusion.product.z + ") " + I18n.format(ElementNames.nameKey(fusion.product));
        String second;
        switch (te.status()) {
            case NO_ENERGY:
                second = TextFormatting.RED + I18n.format("milifi.ion_accelerator.no_energy",
                        MachineGuiDraw.number(fusion.perTick()));
                break;
            case OUTPUT_FULL:
                second = TextFormatting.RED + I18n.format("milifi.ion_accelerator.output_full");
                break;
            case NO_PRODUCT:
                second = TextFormatting.RED + I18n.format("milifi.ion_accelerator.no_product",
                        fusion.product.symbol);
                break;
            default:
                second = I18n.format("milifi.ion_accelerator.cost", MachineGuiDraw.number(fusion.energy),
                        MachineGuiDraw.duration(fusion.ticks), MachineGuiDraw.number(fusion.perTick()));
        }
        return new String[] {recipe, second};
    }
}
