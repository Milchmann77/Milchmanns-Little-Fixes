package net.milchmann77.milifi.compat.gc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Mouse;

import micdoodle8.mods.galacticraft.planets.mars.inventory.ContainerGasLiquefier;
import micdoodle8.mods.galacticraft.planets.mars.tile.TileEntityGasLiquefier;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.client.ClientMachines;
import net.milchmann77.milifi.client.MachineGuiDraw;
import net.milchmann77.milifi.machine.MachineNetwork;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster des umgebauten Gasverfluessigers (statt Galacticrafts
 * GuiGasLiquefier, siehe core/GalacticraftTransformer):
 *
 *   links    Eingangsplatz (Atmosphaerenventil oder Behaelter mit Gas), der
 *            Gastank fuer Gas aus dem Rohr, die Ausgabe (Fluessigkeit und
 *            Mekanism-Gas), Kanisterplatz, Akku, Energie; darunter, was er
 *            gerade macht, was es kostet und wie schnell es geht
 *   rechts   die Luft dieser Welt: jedes Gas mit Anteil, ein Klick waehlt es.
 *            Blau: kommt als Fluessigkeit, gruen: als Mekanism-Gas, grau: als
 *            gasfoermige Fluessigkeit, dunkel: gibt es im Modpack nicht.
 *
 * Die Plaetze sind die von Galacticrafts Container; das Fenster legt sie nur
 * anders hin. Was es anzeigt, schickt der Server (GasLiquefierHooks.state).
 */
@SideOnly(Side.CLIENT)
public class GuiLiquefier extends GuiContainer implements ClientMachines.Screen {

    static final ResourceLocation TEXTURE =
            new ResourceLocation(Milchmann77Constants.MODID, "textures/gui/gas_liquefier.png");
    static final int TEX_W = 512;
    static final int TEX_H = 256;

    static final int MAIN_W = 176;
    static final int LIST_X = 180;
    static final int LIST_W = 106;
    static final int ROW_H = 12;
    static final int ROWS = 15;
    static final int LIST_Y = 18;

    // Innenmasse der Anzeigen
    static final int[] GAS_TANK = {13, 40, 16, 40};
    static final int[] LIQUID = {75, 19, 16, 61};
    static final int[] GAS_OUT = {95, 19, 16, 61};
    static final int[] ENERGY = {161, 19, 8, 61};
    static final int[] ARROW = {36, 46, 32, 10};
    static final int[][] MACHINE_SLOTS = {{119, 63}, {13, 19}, {119, 19}};   // Akku, Eingang, Ausgabe
    static final int INV_Y = 128;

    private final TileEntityGasLiquefier te;
    private final List<Entry> gases = new ArrayList<Entry>();
    private NBTTagCompound state = new NBTTagCompound();
    private int scroll;

    /** Ein Gas der Liste, wie der Server es schickt. */
    static final class Entry {
        String key;
        double share;
        double rfPerBucket;
        String out = "";

        String formula() {
            LiquefierGases.Gas gas = LiquefierGases.get(key);
            return gas == null ? key : gas.formula;
        }

        String name() {
            return I18n.format("milifi.gas." + key);
        }

        boolean available() {
            return !out.isEmpty();
        }

        int color(boolean selected) {
            if (!available()) {
                return 0x7A7A7A;
            }
            if (out.startsWith("gas:")) {
                return selected ? 0x8CFF8C : 0x3FBF3F;
            }
            Fluid fluid = FluidRegistry.getFluid(out.substring(out.indexOf(':') + 1));
            if (fluid != null && fluid.isGaseous()) {
                return selected ? 0xFFFFFF : 0xD0D0D0;
            }
            return selected ? 0x9CDCFF : 0x4FB4FF;
        }
    }

    public GuiLiquefier(InventoryPlayer inventory, TileEntityGasLiquefier te) {
        super(new ContainerGasLiquefier(inventory, te, FMLClientHandler.instance().getClient().player));
        this.te = te;
        this.xSize = LIST_X + LIST_W;
        this.ySize = INV_Y + 82;
        for (int i = 0; i < inventorySlots.inventorySlots.size(); i++) {
            Slot slot = inventorySlots.inventorySlots.get(i);
            if (i < 3) {
                slot.xPos = MACHINE_SLOTS[i][0];
                slot.yPos = MACHINE_SLOTS[i][1];
            } else if (i < 30) {
                int index = i - 3;
                slot.xPos = 8 + (index % 9) * 18;
                slot.yPos = INV_Y + (index / 9) * 18;
            } else {
                slot.xPos = 8 + (i - 30) * 18;
                slot.yPos = INV_Y + 58;
            }
        }
    }

    @Override
    public BlockPos machine() {
        return te.getPos();
    }

    @Override
    public void receive(NBTTagCompound data) {
        state = data;
        gases.clear();
        NBTTagList list = data.getTagList("Gases", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            Entry e = new Entry();
            e.key = tag.getString("Key");
            e.share = tag.getDouble("Share");
            e.rfPerBucket = tag.getDouble("RfPerBucket");
            e.out = tag.getString("Out");
            gases.add(e);
        }
        scroll = Math.max(0, Math.min(scroll, gases.size() - ROWS));
    }

    // ------------------------------------------------------------------
    // Eingaben
    // ------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        int row = row(mouseX, mouseY);
        if (button == 0 && row >= 0) {
            Entry e = gases.get(row);
            if (e.available()) {
                MachineNetwork.sendAction(te.getPos(), GasLiquefierHooks.ACTION_SELECT, row);
                state.setString("Selected", e.key);
                mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(
                        net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && gases.size() > ROWS) {
            scroll = Math.max(0, Math.min(gases.size() - ROWS, scroll + (wheel > 0 ? -1 : 1)));
        }
    }

    /** Welche Zeile der Liste unter der Maus ist - -1: keine. */
    int row(int mouseX, int mouseY) {
        int x = mouseX - guiLeft - LIST_X;
        int y = mouseY - guiTop - LIST_Y;
        if (x < 3 || x >= LIST_W - 3 || y < 0 || y >= ROWS * ROW_H) {
            return -1;
        }
        int row = scroll + y / ROW_H;
        return row < gases.size() ? row : -1;
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
        List<String> tip = new ArrayList<String>();
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop;
        FluidStack gasTank = fluid("GasTank");
        FluidStack liquid = fluid("LiquidTank");
        if (inside(x, y, GAS_TANK)) {
            tip.add(I18n.format("milifi.liquefier.gas_tank"));
            tankLines(tip, gasTank, te.gasTank.getCapacity());
        } else if (inside(x, y, LIQUID)) {
            tip.add(I18n.format("milifi.liquefier.liquid_tank"));
            tankLines(tip, liquid, te.liquidTank.getCapacity());
        } else if (inside(x, y, GAS_OUT)) {
            tip.add(I18n.format("milifi.liquefier.gas_out"));
            String name = state.getString("OutGasName");
            int amount = state.getInteger("OutAmount");
            tip.add(amount > 0 ? (name.isEmpty() ? state.getString("OutGas") : name)
                    : I18n.format("milifi.machine.tank_empty"));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.tank_amount", String.format("%,d", amount),
                    String.format("%,d", GasLiquefierHooks.GAS_CAPACITY)));
        } else if (inside(x, y, ENERGY)) {
            tip.add(I18n.format("milifi.liquefier.energy", MachineGuiDraw.number(state.getFloat("Energy"))));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.energy_used",
                    MachineGuiDraw.number(state.getDouble("Used"))));
            tip.add(TextFormatting.DARK_GRAY + I18n.format("milifi.liquefier.energy_any"));
        } else if (inside(x, y, new int[] {MACHINE_SLOTS[1][0], MACHINE_SLOTS[1][1], 16, 16})
                && !inventorySlots.getSlot(1).getHasStack()) {
            tip.add(I18n.format("milifi.liquefier.input_slot"));
            tip.add(TextFormatting.GRAY + I18n.format("milifi.liquefier.input_slot2"));
        } else if (inside(x, y, new int[] {MACHINE_SLOTS[2][0], MACHINE_SLOTS[2][1], 16, 16})
                && !inventorySlots.getSlot(2).getHasStack()) {
            tip.add(I18n.format("milifi.liquefier.output_slot"));
        }
        int row = row(mouseX, mouseY);
        if (row >= 0) {
            Entry e = gases.get(row);
            tip.add(e.name() + " (" + e.formula() + ")");
            tip.add(TextFormatting.GRAY + I18n.format("milifi.liquefier.share", share(e.share / total())));
            if (e.available()) {
                tip.add(TextFormatting.GRAY + I18n.format("milifi.liquefier.cost", MachineGuiDraw.number(e.rfPerBucket)));
                tip.add(TextFormatting.GRAY + output(e.out));
            } else {
                tip.add(TextFormatting.DARK_GRAY + I18n.format("milifi.liquefier.unavailable"));
            }
        }
        if (!tip.isEmpty()) {
            drawHoveringText(tip, mouseX, mouseY);
        }
    }

    private static void tankLines(List<String> tip, FluidStack fluid, int capacity) {
        tip.add(fluid == null || fluid.amount <= 0 ? I18n.format("milifi.machine.tank_empty") : fluid.getLocalizedName());
        tip.add(TextFormatting.GRAY + I18n.format("milifi.machine.tank_amount",
                String.format("%,d", fluid == null ? 0 : fluid.amount), String.format("%,d", capacity)));
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        Gui.drawModalRectWithCustomSizedTexture(guiLeft, guiTop, 0, 0, xSize, ySize, TEX_W, TEX_H);
        MachineGuiDraw.fluid(guiLeft + GAS_TANK[0], guiTop + GAS_TANK[1], GAS_TANK[2], GAS_TANK[3], fluid("GasTank"),
                te.gasTank.getCapacity());
        MachineGuiDraw.fluid(guiLeft + LIQUID[0], guiTop + LIQUID[1], LIQUID[2], LIQUID[3], fluid("LiquidTank"),
                te.liquidTank.getCapacity());
        int gas = state.getInteger("OutAmount");
        if (gas > 0) {
            int h = Math.max(1, Math.min(GAS_OUT[3], gas * GAS_OUT[3] / GasLiquefierHooks.GAS_CAPACITY));
            drawRect(guiLeft + GAS_OUT[0], guiTop + GAS_OUT[1] + GAS_OUT[3] - h, guiLeft + GAS_OUT[0] + GAS_OUT[2],
                    guiTop + GAS_OUT[1] + GAS_OUT[3], 0xC03FBF3F);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        // Skalenstriche
        for (int[] tank : new int[][] {GAS_TANK, LIQUID, GAS_OUT}) {
            Gui.drawModalRectWithCustomSizedTexture(guiLeft + tank[0], guiTop + tank[1], 300, 0, tank[2], tank[3],
                    TEX_W, TEX_H);
        }
        // Energie: so voll, wie sie im Verhaeltnis zum Verbrauch ist - mehr als 20 Ticks Vorrat zaehlt als voll
        double used = Math.max(1.0D, state.getDouble("Used"));
        int filled = (int) Math.min(ENERGY[3], state.getFloat("Energy") / (used * 20.0D) * ENERGY[3]);
        if (state.getFloat("Energy") > 0.0F && filled == 0) {
            filled = 1;
        }
        Gui.drawModalRectWithCustomSizedTexture(guiLeft + ENERGY[0], guiTop + ENERGY[1] + ENERGY[3] - filled, 320,
                ENERGY[3] - filled, ENERGY[2], filled, TEX_W, TEX_H);
        if (state.getByte("Status") == GasLiquefierHooks.Status.RUNNING.ordinal()) {
            int phase = (int) (mc.world.getTotalWorldTime() % 20L);
            int width = (phase + 1) * ARROW[2] / 20;
            Gui.drawModalRectWithCustomSizedTexture(guiLeft + ARROW[0], guiTop + ARROW[1], 330, 0, width, ARROW[3],
                    TEX_W, TEX_H);
        }
        // Liste
        String selected = state.getString("Selected");
        int hovered = row(mouseX, mouseY);
        for (int i = 0; i < ROWS && scroll + i < gases.size(); i++) {
            Entry e = gases.get(scroll + i);
            int top = guiTop + LIST_Y + i * ROW_H;
            if (e.key.equals(selected)) {
                drawRect(guiLeft + LIST_X + 3, top, guiLeft + LIST_X + LIST_W - 3, top + ROW_H, 0xFF2A4A2A);
            } else if (scroll + i == hovered && e.available()) {
                drawRect(guiLeft + LIST_X + 3, top, guiLeft + LIST_X + LIST_W - 3, top + ROW_H, 0xFF3A3A3A);
            }
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(I18n.format("milifi.liquefier.title"), 8, 6, 0x404040);
        String body = bodyName();
        fontRenderer.drawString(body, MAIN_W - 8 - fontRenderer.getStringWidth(body), 6, 0x606060);
        fontRenderer.drawString(I18n.format("milifi.liquefier.atmosphere"), LIST_X + 4, 6, 0x404040);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, INV_Y - 10, 0x404040);
        String selected = state.getString("Selected");
        for (int i = 0; i < ROWS && scroll + i < gases.size(); i++) {
            Entry e = gases.get(scroll + i);
            int y = LIST_Y + i * ROW_H + 2;
            boolean chosen = e.key.equals(selected);
            fontRenderer.drawString(e.formula(), LIST_X + 6, y, e.color(chosen));
            String share = share(e.share / total());
            fontRenderer.drawString(share, LIST_X + LIST_W - 6 - fontRenderer.getStringWidth(share), y,
                    e.available() ? 0xB0B0B0 : 0x6A6A6A);
        }
        if (gases.isEmpty()) {
            fontRenderer.drawSplitString(I18n.format("milifi.liquefier.no_atmosphere"), LIST_X + 6, LIST_Y + 2,
                    LIST_W - 12, 0x9A9A9A);
        } else if (gases.size() > ROWS) {
            String more = (scroll + 1) + "-" + Math.min(gases.size(), scroll + ROWS) + "/" + gases.size();
            fontRenderer.drawString(more, LIST_X + LIST_W - 4 - fontRenderer.getStringWidth(more), 6, 0x606060);
        }
        String[] lines = info();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (fontRenderer.getStringWidth(line) > MAIN_W - 14) {
                line = fontRenderer.trimStringToWidth(line, MAIN_W - 20) + "...";
            }
            fontRenderer.drawString(line, 8, 86 + i * 10, i == 0 ? 0x404040 : 0x606060);
        }
    }

    /** Drei Zeilen: was er macht, was es kostet, wie schnell - oder warum nicht. */
    String[] info() {
        String product = state.getString("Product");
        if (product.isEmpty()) {
            product = state.getString("Selected");
        }
        Entry e = entry(product);
        String what;
        if (product.isEmpty()) {
            what = "";
        } else {
            LiquefierGases.Gas gas = LiquefierGases.get(product);
            what = I18n.format(state.getBoolean("Piped") ? "milifi.liquefier.from_pipe" : "milifi.liquefier.from_air",
                    I18n.format("milifi.gas." + product), gas == null ? product : gas.formula);
        }
        // Gas aus dem Rohr ist schon getrennt: der Grundpreis. Sonst der Preis aus der Liste.
        double rfPerBucket = state.getBoolean("Piped") && !isAirInput() ? state.getDouble("Base")
                : e == null ? 0.0D : e.rfPerBucket;
        String cost = rfPerBucket > 0.0D ? I18n.format("milifi.liquefier.cost", MachineGuiDraw.number(rfPerBucket)) : "";
        String third;
        GasLiquefierHooks.Status status = status();
        switch (status) {
            case RUNNING:
                third = I18n.format("milifi.liquefier.rate", MachineGuiDraw.number(state.getDouble("Used")),
                        rate(state.getDouble("Produced")));
                break;
            case NO_ENERGY:
                third = TextFormatting.RED + I18n.format("milifi.liquefier.no_energy");
                break;
            default:
                third = TextFormatting.RED + I18n.format("milifi.liquefier.status." + status.name().toLowerCase());
        }
        return new String[] {what, cost, third};
    }

    private boolean isAirInput() {
        FluidStack in = fluid("GasTank");
        return in == null || in.getFluid() == null || "atmosphericgases".equals(in.getFluid().getName());
    }

    GasLiquefierHooks.Status status() {
        int s = state.getByte("Status");
        GasLiquefierHooks.Status[] all = GasLiquefierHooks.Status.values();
        return s >= 0 && s < all.length ? all[s] : GasLiquefierHooks.Status.IDLE;
    }

    Entry entry(String key) {
        for (Entry e : gases) {
            if (e.key.equals(key)) {
                return e;
            }
        }
        return null;
    }

    double total() {
        double sum = 0.0D;
        for (Entry e : gases) {
            sum += e.share;
        }
        return sum <= 0.0D ? 1.0D : sum;
    }

    String bodyName() {
        String body = state.getString("Body");
        if (body.startsWith("declared:")) {
            String name = body.substring("declared:".length());
            String key = "milifi.body." + name;
            return I18n.hasKey(key) ? I18n.format(key) : Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
        return body.isEmpty() ? "" : I18n.format("milifi.body." + body);
    }

    /** "78,084 %", "0,934 %", "18,2 ppm", "6e-18 %" - so genau, wie es Sinn hat. */
    static String share(double fraction) {
        double percent = fraction * 100.0D;
        if (percent >= 10.0D) {
            return String.format("%.2f %%", percent);
        }
        if (percent >= 0.1D) {
            return String.format("%.3f %%", percent);
        }
        if (percent >= 0.0001D) {
            return String.format("%.3g ppm", fraction * 1.0e6);
        }
        return String.format("%.1e %%", percent);
    }

    /** "13,3 mB/t", "0,0007 mB/t", "1 mB alle 3,2 h" */
    static String rate(double mbPerTick) {
        if (mbPerTick >= 0.01D) {
            return MachineGuiDraw.number(mbPerTick) + " mB/t";
        }
        if (mbPerTick <= 0.0D) {
            return "0 mB/t";
        }
        return I18n.format("milifi.liquefier.one_mb_every", MachineGuiDraw.duration(1.0D / mbPerTick));
    }

    static String output(String out) {
        if (out.startsWith("gas:")) {
            String name = out.substring(4);
            String shown = net.minecraftforge.fml.common.Loader.isModLoaded("mekanism") ? MekanismGases.localized(name)
                    : null;
            return I18n.format("milifi.liquefier.out_gas", shown == null ? name : shown);
        }
        Fluid fluid = FluidRegistry.getFluid(out.substring(out.indexOf(':') + 1));
        String name = fluid == null ? out : fluid.getLocalizedName(new FluidStack(fluid, 1000));
        return I18n.format(fluid != null && fluid.isGaseous() ? "milifi.liquefier.out_gaseous"
                : "milifi.liquefier.out_fluid", name);
    }

    FluidStack fluid(String key) {
        if (!state.hasKey(key)) {
            return key.equals("GasTank") ? te.gasTank.getFluid() : te.liquidTank.getFluid();
        }
        return FluidStack.loadFluidStackFromNBT(state.getCompoundTag(key));
    }

    static boolean inside(int x, int y, int[] area) {
        return x >= area[0] && x < area[0] + area[2] && y >= area[1] && y < area[1] + area[3];
    }
}
