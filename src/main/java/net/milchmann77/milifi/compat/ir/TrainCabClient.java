package net.milchmann77.milifi.compat.ir;

import java.util.Locale;

import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import cam72cam.immersiverailroading.util.Speed;
import cam72cam.mod.gui.container.IContainerBuilder;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client-Seite des Fuehrerstands (TrainCab): die Anzeige einer Elektrolok - ein dunkler Bildschirm
 * mit Stromquelle, Geschwindigkeit, Kilometerstand, Reichweite, Verbrauch oder Rueckspeisung,
 * Stromabnehmer und dem Akkubalken neben den beiden Akku-Plaetzen -, die Zeile mit dem
 * Kilometerstand im Tank-Fenster der Dieselloks und der Kilometerstand im Tooltip der Fahrzeug-Items.
 *
 * Gezeichnet wird im Hintergrund des Fensters (UMC ruft draw dort jedes Bild); die Items in den
 * Plaetzen kommen danach und liegen deshalb darueber.
 */
@SideOnly(Side.CLIENT)
public class TrainCabClient {

    // Farben (ARGB)
    static final int SCREEN = 0xFF14181D;
    static final int EDGE = 0xFF59636E;
    static final int LABEL = 0xFF9AA6B2;
    static final int VALUE = 0xFFFFFFFF;
    static final int DIM = 0xFF8A9096;
    static final int GREEN = 0xFF55FF55;
    static final int GOLD = 0xFFFFAA00;
    static final int AQUA = 0xFF55FFFF;
    static final int BAR = 0xFF262C33;
    static final int BAR_GREEN = 0xFF2E9E46;
    static final int BAR_YELLOW = 0xFFC9A227;
    static final int BAR_RED = 0xFFB83A2E;
    static final String LIGHTNING = "\u26a1 ";
    static final String UNKNOWN = "\u2026";

    /** Zeilenabstand der Werte (Pixel). */
    static final int LINE = 11;
    /** Linker Rand der Beschriftungen, rechter Rand der Werte (vom linken Rand des Fensters). */
    static final int LEFT = 12;
    static final int RIGHT = 182;
    /** Der Akkubalken rechts neben den beiden Plaetzen. */
    static final int BAR_LEFT = 49;
    static final int BAR_RIGHT = 182;
    /** Zeile des Kilometerstands im Tank-Fenster von IR: unter den Plaetzen, im Tank. */
    static final int DIESEL_LINE_Y = 57;

    // ------------------------------------------------------------------
    // Elektrolok
    // ------------------------------------------------------------------

    /** Der Bildschirm: dunkles Feld mit Rahmen ueber den leeren Plaetzen aus drawSlotRow. */
    public static void panel(IContainerBuilder builder, int top, int bottom) {
        try {
            GuiContainer gui = gui(builder);
            if (gui == null) {
                return;
            }
            int x0 = gui.getGuiLeft() + 7;
            int x1 = x0 + TrainCab.SLOTS_X * 18;
            int y0 = gui.getGuiTop() + top;
            int y1 = gui.getGuiTop() + bottom;
            Gui.drawRect(x0, y0, x1, y1, EDGE);
            Gui.drawRect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, SCREEN);
        } catch (RuntimeException e) {
            TickGuard.fail("Fuehrerstand (Anzeige)", e);
        } finally {
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    /** Die Werte und der Akkubalken; slotY = Zeile der beiden Akku-Plaetze. */
    public static void electric(IContainerBuilder builder, LocomotiveDiesel loco, int top, int slotY) {
        try {
            GuiContainer gui = gui(builder);
            if (gui == null) {
                return;
            }
            FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            int left = gui.getGuiLeft();
            int base = gui.getGuiTop();
            TrainCab.CabState s = TrainCab.CLIENT.get(loco.getId());
            TrainCab.CabState e = s != null && s.electric ? s : null;
            int y = base + top + 4;

            font.drawString(pick(status(e), font::getStringWidth, RIGHT - LEFT, font), left + LEFT, y, VALUE);
            y += LINE;
            row(font, I18n.format("milifi.cab.speed"), speed(loco), VALUE, left, y);
            y += LINE;
            row(font, I18n.format("milifi.cab.odometer"), odometer(s), VALUE, left, y);
            y += LINE;
            if (e == null) {
                row(font, I18n.format("milifi.cab.range"), UNKNOWN, DIM, left, y);
            } else if (e.capacity <= 0) {
                row(font, I18n.format("milifi.cab.range"), I18n.format("milifi.cab.range.none"), DIM, left, y);
            } else {
                row(font, I18n.format("milifi.cab.range"), e.range < 0 ? "\u2013" : "\u2248 " + distance(e.range),
                        e.has(ElectricTrains.RANGE_ESTIMATED) ? DIM : VALUE, left, y);
            }
            y += LINE;
            if (e != null && e.regen > 0) {
                row(font, I18n.format("milifi.cab.regen"), rf(e.regen), AQUA, left, y);
            } else if (e != null) {
                boolean limited = e.factor < 0.99f && e.has(ElectricTrains.TURNED_ON) && e.rf > 0;
                String value = rf(e.rf);
                if (limited) {
                    value += " \u00b7 " + I18n.format("milifi.cab.percent", number(e.factor * 100, 0));
                }
                row(font, I18n.format("milifi.cab.consumption"), value, limited ? GOLD : VALUE, left, y);
            } else {
                row(font, I18n.format("milifi.cab.consumption"), UNKNOWN, DIM, left, y);
            }
            y += LINE;
            pantograph(font, e, left, y);

            bar(font, e, left + BAR_LEFT, base + slotY + 4, left + BAR_RIGHT, base + slotY + 14);
            GlStateManager.color(1f, 1f, 1f, 1f);
            builder.drawCenteredString(name(loco), 0, 7);
        } catch (RuntimeException ex) {
            TickGuard.fail("Fuehrerstand (Anzeige)", ex);
        } finally {
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    /**
     * Erste Zeile: woher der Strom kommt - oder warum keiner da ist. Mehrere Formen, die laengste
     * zuerst; gezeichnet wird die erste, die passt (pick).
     */
    static String[] status(TrainCab.CabState s) {
        if (s == null) {
            return new String[] {TextFormatting.GRAY + LIGHTNING + I18n.format("milifi.cab.waiting")};
        }
        boolean available = s.has(ElectricTrains.AVAILABLE);
        if (!s.has(ElectricTrains.TURNED_ON)) {
            String off = TextFormatting.GRAY + LIGHTNING + I18n.format("milifi.cab.status.off");
            return available ? new String[] {off}
                    : new String[] {off + TextFormatting.RED + " \u00b7 " + I18n.format("milifi.cab.status.none"), off};
        }
        if (s.regen > 0) {
            String where = s.has(ElectricTrains.REGEN_WIRE) && s.has(ElectricTrains.REGEN_BATTERY) ? "both"
                    : s.has(ElectricTrains.REGEN_WIRE) ? "wire" : "battery";
            return new String[] {TextFormatting.AQUA + LIGHTNING + I18n.format("milifi.cab.status.regen." + where)};
        }
        if (!available) {
            String reason = I18n.format(reason(s));
            return new String[] {TextFormatting.RED + LIGHTNING + I18n.format("milifi.cab.status.none")
                    + TextFormatting.GRAY + " \u2013 " + reason, TextFormatting.RED + LIGHTNING + reason};
        }
        if (s.has(ElectricTrains.WIRE) && s.has(ElectricTrains.GRID)) {
            return new String[] {TextFormatting.GREEN + LIGHTNING + I18n.format("milifi.cab.status.wire")};
        }
        boolean low = s.capacity > 0 && s.stored * 5 < s.capacity;
        return new String[] {(low ? TextFormatting.GOLD : TextFormatting.YELLOW) + LIGHTNING
                + I18n.format("milifi.cab.status.battery")};
    }

    /** Die erste Form, die in max Pixel passt; sonst die letzte, gekuerzt. */
    static String pick(String[] forms, java.util.function.ToIntFunction<String> width, int max, FontRenderer font) {
        for (String form : forms) {
            if (width.applyAsInt(form) <= max) {
                return form;
            }
        }
        String last = forms[forms.length - 1];
        return font == null ? last : font.trimStringToWidth(last, max);
    }

    /** Warum kein Strom da ist (kurz, fuer die Anzeige). */
    static String reason(TrainCab.CabState s) {
        if (s.has(ElectricTrains.WIRE_SEEN) && s.has(ElectricTrains.HAS_PANTOGRAPH)
                && !s.has(ElectricTrains.PANTOGRAPH_UP)) {
            return "milifi.cab.reason.lowered";
        }
        if (s.has(ElectricTrains.WIRE)) {
            return "milifi.cab.reason.dead_wire";
        }
        if (s.has(ElectricTrains.BATTERY)) {
            return "milifi.cab.reason.empty_battery";
        }
        return "milifi.cab.reason.no_wire";
    }

    static void pantograph(FontRenderer font, TrainCab.CabState s, int left, int y) {
        String label = I18n.format("milifi.cab.pantograph");
        if (s == null) {
            row(font, label, UNKNOWN, DIM, left, y);
        } else if (!s.has(ElectricTrains.HAS_PANTOGRAPH)) {
            row(font, label, I18n.format("milifi.cab.pantograph.fixed"), DIM, left, y);
        } else if (s.has(ElectricTrains.PANTOGRAPH_UP)) {
            boolean wire = s.has(ElectricTrains.WIRE_SEEN);
            row(font, label, I18n.format(wire ? "milifi.cab.pantograph.up_wire" : "milifi.cab.pantograph.up"),
                    wire ? GREEN : VALUE, left, y);
        } else {
            boolean wire = s.has(ElectricTrains.WIRE_SEEN);
            row(font, label, I18n.format(wire ? "milifi.cab.pantograph.down_wire" : "milifi.cab.pantograph.down"),
                    wire ? GOLD : DIM, left, y);
        }
    }

    /** Akkustand als Balken mit Text darauf. */
    static void bar(FontRenderer font, TrainCab.CabState s, int x0, int y0, int x1, int y1) {
        Gui.drawRect(x0 - 1, y0 - 1, x1 + 1, y1 + 1, EDGE);
        Gui.drawRect(x0, y0, x1, y1, BAR);
        String text;
        int color = VALUE;
        if (s == null) {
            text = UNKNOWN;
            color = DIM;
        } else if (s.capacity <= 0) {
            text = I18n.format("milifi.cab.battery.none");
            color = DIM;
        } else {
            double share = ElectricTrains.share(s.stored, s.capacity);
            int fill = (int) Math.round((x1 - x0) * share);
            if (fill > 0) {
                Gui.drawRect(x0, y0, x0 + fill, y1, share >= 0.5 ? BAR_GREEN : share >= 0.2 ? BAR_YELLOW : BAR_RED);
            }
            String percent = I18n.format("milifi.cab.percent", number(Math.floor(share * 100), 0));
            text = I18n.format("milifi.cab.battery.value", percent, compact(s.stored), compact(s.capacity));
            if (font.getStringWidth(text) > x1 - x0 - 4) {
                text = percent;
            }
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
        text = font.trimStringToWidth(text, x1 - x0 - 2);
        font.drawStringWithShadow(text, (x0 + x1 - font.getStringWidth(text)) / 2, y0 + 1, color);
    }

    /** Beschriftung links, Wert rechtsbuendig; die Beschriftung wird gekuerzt, wenn es eng wird. */
    static void row(FontRenderer font, String label, String value, int color, int left, int y) {
        int valueWidth = font.getStringWidth(value);
        int room = RIGHT - LEFT - valueWidth - 6;
        if (room > 0) {
            font.drawString(font.trimStringToWidth(label, room), left + LEFT, y, LABEL);
        }
        font.drawString(value, left + RIGHT - valueWidth, y, color);
    }

    static String speed(LocomotiveDiesel loco) {
        Speed now = loco.getCurrentSpeed();
        double kmh = now == null ? 0 : Math.abs(now.metric());
        double max = 0;
        try {
            Speed top = loco.getDefinition().getMaxSpeed(loco.gauge);
            max = top == null ? 0 : Math.abs(top.metric());
        } catch (RuntimeException e) {
            max = 0;
        }
        return max > 0 ? I18n.format("milifi.cab.speed.value", number(kmh, 0), number(max, 0))
                : I18n.format("milifi.cab.speed.only", number(kmh, 0));
    }

    static String odometer(TrainCab.CabState s) {
        if (s == null) {
            return UNKNOWN;
        }
        return s.odometer < 0 ? I18n.format("milifi.cab.odometer.off") : km(s.odometer);
    }

    static String name(LocomotiveDiesel loco) {
        return loco.tag != null && !loco.tag.isEmpty() ? loco.tag : loco.getDefinition().name();
    }

    static GuiContainer gui(IContainerBuilder builder) {
        return builder instanceof GuiContainer ? (GuiContainer) builder : null;
    }

    // ------------------------------------------------------------------
    // Diesellok und Tooltip
    // ------------------------------------------------------------------

    /** Ende von IRs Tank-Fenster einer Diesellok: der Kilometerstand mitten im Tank, unter den Plaetzen. */
    public static void dieselLine(IContainerBuilder builder, LocomotiveDiesel loco) {
        try {
            TrainCab.CabState s = TrainCab.CLIENT.get(loco.getId());
            if (s != null && s.odometer < 0) {
                return;   // auf dem Server aus
            }
            builder.drawCenteredString(I18n.format("milifi.cab.diesel", s == null ? UNKNOWN : km(s.odometer)), 0,
                    DIESEL_LINE_Y);
        } catch (RuntimeException e) {
            TickGuard.fail("Fuehrerstand (Anzeige)", e);
        } finally {
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        if (!Milchmann77ConfigHandler.irOdometer) {
            return;
        }
        try {
            ItemStack stack = event.getItemStack();
            if (stack.isEmpty() || !Odometer.ROLLING_STOCK.equals(stack.getItem().getRegistryName())) {
                return;
            }
            double meters = Odometer.fromItem(stack);
            if (meters > 0) {
                event.getToolTip().add(TextFormatting.GRAY + I18n.format("milifi.cab.tooltip", km(meters)));
            }
        } catch (RuntimeException e) {
            TickGuard.fail("Tooltip Kilometerstand", e);
        }
    }

    // ------------------------------------------------------------------
    // Zahlen
    // ------------------------------------------------------------------

    /** Kilometerstand: Meter als km mit zwei Nachkommastellen. */
    static String km(double meters) {
        return number(meters / 1000.0, 2) + " km";
    }

    /**
     * Reichweite: unter 1 km in Metern, bis 100 km mit einer Nachkommastelle, darueber ganze km; ab 10 Millionen km
     * (oder unendlich, kreativer Wuerfel) das Zeichen fuer unendlich.
     */
    static String distance(double meters) {
        if (Double.isNaN(meters)) {
            return "\u2013";
        }
        if (meters >= FAR) {
            return INFINITE;
        }
        if (meters < 1000) {
            return number(meters, 0) + " m";
        }
        return meters < 100_000 ? number(meters / 1000.0, 1) + " km" : number(meters / 1000.0, 0) + " km";
    }

    static String rf(long value) {
        return number(value, 0) + " RF/t";
    }

    /** Ab hier zeigt die Reichweite "unendlich" (10 Millionen km). */
    static final double FAR = 1e10;
    /** Ab hier zeigt der Akkubalken "unendlich" (1000 E). */
    static final double HUGE = 1e21;
    static final String INFINITE = "\u221e";
    /** Vorsaetze nach M: Milliarden, Billionen, Billiarden, Trillionen. */
    private static final String[] UNITS = {"M", "G", "T", "P", "E"};

    /**
     * Kurz fuer den Akkubalken: bis 99.999 ganz, dann k (Tausend), M, G, T, P und E (10^18) mit zwei
     * Nachkommastellen; ab 1000 E (oder unendlich, kreativer Wuerfel von Mekanism) das Zeichen fuer unendlich.
     */
    static String compact(double value) {
        if (Double.isNaN(value)) {
            return "\u2013";
        }
        if (value >= HUGE) {
            return INFINITE;
        }
        if (value < 100_000) {
            return number(Math.floor(Math.max(0, value)), 0);
        }
        if (value < 1_000_000) {
            return number(Math.floor(value / 1e3), 0) + " k";
        }
        double scaled = value / 1e6;
        int unit = 0;
        // 999,999 M wuerde zu "1.000,00 M" gerundet - dann schon die naechste Einheit.
        while (unit < UNITS.length - 1 && Math.round(scaled * 100) >= 100_000) {
            scaled /= 1000;
            unit++;
        }
        return number(scaled, 2) + " " + UNITS[unit];
    }

    static String number(double value, int decimals) {
        char[] separators = separators();
        return number(value, decimals, separators[0], separators[1]);
    }

    /** Tausender- und Dezimaltrenner der eingestellten Sprache: Deutsch 1.234,5, Norwegisch 1 234,5, sonst 1,234.5. */
    static char[] separators() {
        try {
            String code = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
            if (code != null && code.startsWith("de")) {
                return new char[] {'.', ','};
            }
            if (code != null && (code.startsWith("no") || code.startsWith("nb") || code.startsWith("nn"))) {
                return new char[] {' ', ','};
            }
        } catch (RuntimeException e) {
            // Englisch
        }
        return new char[] {',', '.'};
    }

    /** Zahl mit Tausendertrennern und decimals Nachkommastellen (kaufmaennisch gerundet). */
    static String number(double value, int decimals, char thousands, char decimal) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "\u2013";
        }
        String plain = String.format(Locale.ROOT, "%." + Math.max(0, decimals) + "f", Math.abs(value));
        int dot = plain.indexOf('.');
        String whole = dot < 0 ? plain : plain.substring(0, dot);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < whole.length(); i++) {
            if (i > 0 && (whole.length() - i) % 3 == 0) {
                sb.append(thousands);
            }
            sb.append(whole.charAt(i));
        }
        if (dot >= 0) {
            sb.append(decimal).append(plain.substring(dot + 1));
        }
        boolean zero = plain.replace("0", "").replace(".", "").isEmpty();
        return value < 0 && !zero ? "-" + sb : sb.toString();
    }
}
