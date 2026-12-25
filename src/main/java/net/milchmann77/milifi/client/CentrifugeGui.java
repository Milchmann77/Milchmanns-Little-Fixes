package net.milchmann77.milifi.client;

import java.lang.reflect.Field;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cofh.core.block.TileReconfigurable;
import cofh.core.gui.GuiContainerCore;
import cofh.core.gui.element.ElementBase;
import cofh.core.gui.element.ElementFluidTank;
import cofh.core.gui.element.ElementSimple;
import cofh.core.init.CoreProps;
import cofh.core.util.helpers.RenderHelper;
import cofh.thermalexpansion.gui.client.machine.GuiCentrifuge;
import cofh.thermalexpansion.init.TEProps;
import net.milchmann77.milifi.compat.te.CentrifugeAccess;
import net.minecraft.inventory.Slot;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Fenster des Zentrifugalseparators mit milifis Zusaetzen (compat/te/CentrifugeExtras), nach Thermals initGui
 * ergaenzt: Rahmen fuer die Ausgaben 6 und 7 als dritte Reihe unter den vier anderen, mit Thermals Farben fuer die
 * Seiten; Thermals Tank oben, der zweite darunter, beide 29 hoch, dazwischen ihre Raender. Ohne den Umbau der Maschine
 * bleibt es, wie es ist.
 */
@SideOnly(Side.CLIENT)
public final class CentrifugeGui {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Thermals Fenstertextur - von dort kommt der Rahmen eines Platzes (der Eingang bei 43/25). */
    private static final String TEXTURE = "thermalexpansion:textures/gui/machine/centrifuge.png";
    /** Die Ausgaben 6 und 7, wie core/CentrifugeTransformer sie anlegt. */
    private static final int[][] EXTRA_AT = {{107, 62}, {125, 62}};
    /** Thermals Tank: 16 x 60 bei 152/9. */
    private static final int TANK_X = 152;
    private static final int TANK_Y = 9;
    /** Zwei Tanks zu 29 und die zwei Zeilen ihrer Raender ergeben Thermals 60. */
    static final int TANK_HEIGHT = 29;
    /** Thermals Rahmen: dunkel oben und links, hell unten und rechts, grau in den Ecken. */
    static final int DARK = 0xFF373737;
    static final int LIGHT = 0xFFFFFFFF;
    static final int CORNER = 0xFF8B8B8B;
    /** Seitenarten, wie Thermal sie fuer die Ausgaben zeigt: Hauptausgabe, alle Ausgaben, alles. */
    static final int PRIMARY = 2;
    static final int[] ALL_OUTPUTS = {4, 8};

    private static Field elements;
    private static boolean warned;

    private CentrifugeGui() {
    }

    @SubscribeEvent
    public static void initGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.getGui() instanceof GuiCentrifuge)) {
            return;
        }
        GuiContainerCore gui = (GuiContainerCore) event.getGui();
        TileReconfigurable tile = tile(gui);
        List<ElementBase> list = tile == null ? null : elements(gui);
        if (list == null) {
            return;
        }
        for (ElementBase element : list) {
            if (element instanceof ElementFluidTank && element.getPosX() == TANK_X && element.getPosY() == TANK_Y) {
                ((ElementFluidTank) element).setSmall().setSize(16, TANK_HEIGHT);
            }
        }
        gui.addElement(new ElementFluidTank(gui, TANK_X, TANK_Y + TANK_HEIGHT + 2,
                ((CentrifugeAccess) tile).milifi$tank2()).setGauge(0).setAlwaysShow(true).setSmall()
                .setSize(16, TANK_HEIGHT));
        gui.addElement(new Divider(gui, TANK_X - 1, TANK_Y + TANK_HEIGHT));
        for (int[] at : EXTRA_AT) {
            gui.addElement(new ElementSimple(gui, at[0] - 1, at[1] - 1).setTextureOffsets(43, 25).setSize(18, 18)
                    .setTexture(TEXTURE, 256, 256));
        }
        gui.addElement(new Row(gui, tile, false));
        gui.addElement(new Row(gui, tile, true));
    }

    /** Die Maschine hinter dem Fenster - nur, wenn sie umgebaut ist. */
    private static TileReconfigurable tile(GuiContainerCore gui) {
        for (Slot slot : gui.inventorySlots.inventorySlots) {
            if (slot.inventory instanceof CentrifugeAccess && slot.inventory instanceof TileReconfigurable) {
                return (TileReconfigurable) slot.inventory;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<ElementBase> elements(GuiContainerCore gui) {
        try {
            if (elements == null) {
                Field field = GuiContainerCore.class.getDeclaredField("elements");
                field.setAccessible(true);
                elements = field;
            }
            return (List<ElementBase>) elements.get(gui);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                LOG.warn("Zentrifuge: Das Fenster von CoFH Core sieht anders aus als erwartet - ohne zweiten Tank.", e);
            }
            return null;
        }
    }

    /** Zwischen den Tanks: der untere Rand des oberen (hell) und der obere des unteren (dunkel), wie bei Thermal. */
    static final class Divider extends ElementBase {

        Divider(GuiContainerCore gui, int x, int y) {
            super(gui, x, y, 18, 2);
        }

        @Override
        public void drawBackground(int mouseX, int mouseY, float partialTick) {
            int x = this.posX;
            int y = this.posY;
            this.drawModalRect(x, y, x + 1, y + 1, CORNER);
            this.drawModalRect(x + 1, y, x + 18, y + 1, LIGHT);
            this.drawModalRect(x, y + 1, x + 17, y + 2, DARK);
            this.drawModalRect(x + 17, y + 1, x + 18, y + 2, CORNER);
        }

        @Override
        public void drawForeground(int mouseX, int mouseY) {
        }

        @Override
        public boolean intersectsWith(int mouseX, int mouseY) {
            return false;
        }
    }

    /**
     * Thermals Farbe fuer die Ausgaben 6 und 7, wenn eine Seite der Maschine so eingestellt ist: orange fuer alle
     * Ausgaben, rot fuer die Hauptausgabe - neben orange nur die untere Haelfte jedes Platzes. Gezeichnet mit der
     * unteren Haelfte von Thermals Bild fuer die Ausgaben 1 bis 4 (slots_4): So wird aus dem Block mit vier Plaetzen
     * einer mit sechs, mit Ring (CoFH: Rahmen um Plaetze an) oder ohne.
     */
    static final class Row extends ElementBase {

        private static final int RED = 1;
        private static final int ORANGE = 3;
        /** Thermals Ausgaben 1 bis 4 beginnen bei 107/26, eine Reihe ist 18 hoch. */
        private static final int QUAD_X = 107;
        private static final int QUAD_Y = 26;

        private final TileReconfigurable tile;
        private final boolean primary;

        Row(GuiContainerCore gui, TileReconfigurable tile, boolean primary) {
            super(gui, QUAD_X - 2, QUAD_Y + 35, 38, 19);
            this.tile = tile;
            this.primary = primary;
        }

        @Override
        public void drawBackground(int mouseX, int mouseY, float partialTick) {
            boolean all = this.tile.hasSideType(ALL_OUTPUTS[0]) || this.tile.hasSideType(ALL_OUTPUTS[1]);
            if (this.primary ? !this.tile.hasSideType(PRIMARY) : !all) {
                return;
            }
            int color = this.primary ? RED : ORANGE;
            int render = this.primary && all ? 84 : 0;
            RenderHelper.bindTexture(TEProps.textureGuiSlots4);
            if (CoreProps.enableGUISlotBorders) {
                // Thermal: 38 x 38 ab (4 + render, 4 + 42 * Farbe) bei 105/24 - hier ab der 19. Zeile bei 105/61
                this.gui.drawTexturedModalRect(QUAD_X - 2, QUAD_Y + 35, 4 + render, 4 + 42 * color + 19, 38, 19);
            } else {
                // Thermal: 34 x 34 ab (6 + render, 6 + 42 * Farbe) bei 107/26 - hier die zweite Reihe bei 107/62
                this.gui.drawTexturedModalRect(QUAD_X, QUAD_Y + 36, 6 + render, 6 + 42 * color + 18, 34, 16);
            }
        }

        @Override
        public void drawForeground(int mouseX, int mouseY) {
        }

        /** Wie Thermals Farben: nie unter der Maus - Klicks und Tooltips gehoeren den Plaetzen. */
        @Override
        public boolean intersectsWith(int mouseX, int mouseY) {
            return false;
        }
    }
}
