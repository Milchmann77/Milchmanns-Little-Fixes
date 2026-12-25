package net.milchmann77.milifi.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zahlen fuer das Gleisbogenmessgeraet in der Schreibweise der Spielsprache: 312,4 auf Deutsch
 * und Norwegisch, 312.4 sonst. Ohne Tausendertrennzeichen - Radien und Geschwindigkeiten sind kurz.
 */
@SideOnly(Side.CLIENT)
public final class GaugeNumbers {

    private GaugeNumbers() {
    }

    /** value mit genau digits Nachkommastellen. */
    public static String decimal(double value, int digits) {
        StringBuilder pattern = new StringBuilder("0");
        if (digits > 0) {
            pattern.append('.');
            for (int i = 0; i < digits; i++) {
                pattern.append('0');
            }
        }
        DecimalFormat format = new DecimalFormat(pattern.toString(), DecimalFormatSymbols.getInstance(comma() ? Locale.GERMAN : Locale.ENGLISH));
        return format.format(value);
    }

    /** Dezimalkomma in der Spielsprache? */
    static boolean comma() {
        try {
            String code = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
            return code != null && (code.startsWith("de") || code.startsWith("no") || code.startsWith("nb") || code.startsWith("nn"));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
