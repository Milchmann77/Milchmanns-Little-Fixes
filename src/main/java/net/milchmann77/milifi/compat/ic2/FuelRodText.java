package net.milchmann77.milifi.compat.ic2;

import java.util.ArrayList;
import java.util.List;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.util.text.TextFormatting;

/**
 * Die Zeilen im Tooltip eines Brennstabs:
 *
 *   Haltbarkeit: 62.668/62.668
 *   Allein im Reaktor: 160 EU/t, 1,25 Hitze/s
 *   Gesamtenergie allein: 201 Mio. EU
 *   Th-232, Alpha, Halbwertszeit 14 Mrd. Jahre
 *
 * Die Haltbarkeit wie bei IC2 als verbleibend/gesamt. EU/t und Gesamtenergie
 * mit dem Faktor "nuclear" aus der ic2.ini - fuer einen Stab ohne Nachbarn;
 * Nachbarn pulsen ihn und machen mehr Energie und Hitze. Die Gesamtenergie ist
 * alles, was er ueber seine Haltbarkeit abgibt: EU/t mal 20 Ticks je Reaktortakt
 * mal Takte; ist er angebrochen, steht dahinter, was noch drin ist. Dieselbe
 * Zeile bekommen die Brennstaebe von IC2 (Ic2RodTooltip).
 */
@SuppressWarnings("deprecation")
public final class FuelRodText {

    private static final String KEY = Milchmann77Constants.MODID + ".nuclear.";

    private FuelRodText() {
    }

    public static List<String> lines(FuelRods.Rod rod, int used, float nuclear) {
        return lines(rod, 1, used, nuclear);
    }

    /**
     * Fuer einen Stab mit so vielen Zellen (1, 2, 4): Allein pulst er sich je
     * Takt Zellen * (1 + Zellen / 2) Mal - 1, 4, 12 -, und je Zelle macht er
     * die Hitze von 1 + Zellen / 2 Pulsen (4 * Dreieckszahl): 4, 24, 96 beim Uran.
     */
    public static List<String> lines(FuelRods.Rod rod, int cells, int used, float nuclear) {
        double pulses = Ic2RodTooltip.pulses(cells);
        int self = ItemFuelRod.selfPulses(cells);
        double heatFactor = cells * (self * self + self) / 2.0;
        List<String> lines = new ArrayList<String>();
        lines.add(TextFormatting.GRAY + translate("durability",
                String.format("%,d", Math.max(0, rod.durability - used)), String.format("%,d", rod.durability)));
        lines.add(TextFormatting.GRAY + translate("alone", number(rod.euPerTick(nuclear) * pulses),
                number(rod.heatPerSecond() * heatFactor)));
        lines.add(totalLine(totalEnergy(rod.output * pulses, rod.durability, nuclear),
                totalEnergy(rod.output * pulses, Math.max(0, rod.durability - used), nuclear)));
        lines.add(TextFormatting.DARK_GRAY + translate("isotope", rod.element.symbol, String.valueOf(rod.isotope),
                rod.decay, halfLife(rod.halfLife)));
        return lines;
    }

    /** Reaktortakt: so viele Ticks gibt der Reaktor die Leistung eines Takts ab. */
    static final int TICKS_PER_CYCLE = 20;

    /**
     * Was ein Stab allein ueber so viele Takte abgibt, in EU: Pulse je Takt mal
     * 5 EU/t mal "nuclear" mal 20 Ticks je Takt.
     */
    public static double totalEnergy(double pulses, int cycles, float nuclear) {
        return pulses * FuelRods.EU_PER_PULSE * nuclear * TICKS_PER_CYCLE * (double) cycles;
    }

    /** "Gesamtenergie allein: 201 Mio. EU" - angebrochen mit ", noch 150 Mio. EU". */
    public static String totalLine(double total, double left) {
        String text = translate("total", energy(total));
        if (left < total) {
            text += ", " + translate("left", energy(left));
        }
        return TextFormatting.GRAY + text;
    }

    /** "512.000", "201 Mio.", "8,58 Mrd." - grosse Zahlen auf drei Stellen. */
    public static String energy(double eu) {
        if (eu < 1e6) {
            return String.format("%,.0f", eu);
        }
        if (eu < 1e9) {
            return translate("million", significant(eu / 1e6));
        }
        if (eu < 1e12) {
            return translate("billion", significant(eu / 1e9));
        }
        return translate("trillion", significant(eu / 1e12));
    }

    /** Ganze Zahlen mit Tausenderpunkten, kleine mit bis zu zwei Stellen hinter dem Komma. */
    static String number(double value) {
        if (value >= 100.0) {
            return String.format("%,.0f", value);
        }
        String text = String.format("%.2f", value);
        // 1,25 bleibt, 4,00 wird 4, 0,50 wird 0,5
        while (text.contains(",") || text.contains(".")) {
            char last = text.charAt(text.length() - 1);
            if (last == '0') {
                text = text.substring(0, text.length() - 1);
            } else if (last == ',' || last == '.') {
                text = text.substring(0, text.length() - 1);
                break;
            } else {
                break;
            }
        }
        return text;
    }

    /** "14 Mrd. Jahre", "21,8 Jahre", "8,1 Stunden", "0,58 Millisekunden". */
    static String halfLife(double seconds) {
        double year = 365.2422 * 86400.0;
        if (seconds >= 1e9 * year) {
            return translate("time.billion_years", significant(seconds / (1e9 * year)));
        }
        if (seconds >= 1e6 * year) {
            return translate("time.million_years", significant(seconds / (1e6 * year)));
        }
        if (seconds >= year) {
            return translate("time.years", significant(seconds / year));
        }
        if (seconds >= 86400.0) {
            return translate("time.days", significant(seconds / 86400.0));
        }
        if (seconds >= 3600.0) {
            return translate("time.hours", significant(seconds / 3600.0));
        }
        if (seconds >= 60.0) {
            return translate("time.minutes", significant(seconds / 60.0));
        }
        if (seconds >= 1.0) {
            return translate("time.seconds", significant(seconds));
        }
        return translate("time.milliseconds", significant(seconds * 1000.0));
    }

    /** Drei geltende Stellen: 14, 4,21, 0,058 - grosse Zahlen ganz. */
    static String significant(double value) {
        if (value >= 1000.0) {
            return String.format("%,.0f", value);
        }
        int decimals = value >= 100.0 ? 0 : value >= 10.0 ? 1 : value >= 1.0 ? 2 : 3;
        String text = String.format("%." + decimals + "f", value);
        if (decimals > 0) {
            while (text.endsWith("0")) {
                text = text.substring(0, text.length() - 1);
            }
            if (text.endsWith(",") || text.endsWith(".")) {
                text = text.substring(0, text.length() - 1);
            }
        }
        return text;
    }

    static String translate(String key, Object... args) {
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(KEY + key, args);
    }
}
