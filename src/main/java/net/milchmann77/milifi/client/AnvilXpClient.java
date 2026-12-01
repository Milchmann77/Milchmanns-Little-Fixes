package net.milchmann77.milifi.client;

import java.text.NumberFormat;
import java.util.Locale;

import net.milchmann77.milifi.util.AnvilXp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;

/**
 * Die Kosten im Fenster des Ambosses in Punkten: Der AnvilXpTransformer setzt
 * costText an die Stelle von I18n.format("container.repair.cost", level) in
 * GuiRepair. Aus "Erfahrungskosten: 30" wird "Erfahrungskosten: 1.395 XP" (XP
 * wie bei /xp: Punkte, nicht Level - und kurz genug fuer das Fenster).
 * Rot wird es, wenn die Punkte nicht reichen - das entscheidet schon der
 * Ausgabeplatz (AnvilXp.affordableLevels).
 */
public final class AnvilXpClient {

    private AnvilXpClient() {
    }

    /** Statt I18n.format("container.repair.cost", level). */
    public static String costText(String key, Object... args) {
        return text("milifi.anvil.cost", key, args);
    }

    /** Dasselbe kurz, fuer das schmale Rezeptfeld in JEI ("Kosten: 1.395 XP"). */
    public static String shortCostText(String key, Object... args) {
        return text("milifi.anvil.cost.short", key, args);
    }

    /** Ender IO: statt Lang.GUI_VANILLA_REPAIR_COST.get(level) - abgeschaltet wie Ender IO selbst. */
    public static String langCostText(Object lang, Object... args) {
        int levels = levels(args);
        if (AnvilXp.enabled() && levels >= 0) {
            return I18n.format("milifi.anvil.cost", number(AnvilXp.pointsForLevels(levels)));
        }
        try {
            return (String) lang.getClass().getMethod("get", Object[].class).invoke(lang, new Object[] {args});
        } catch (ReflectiveOperationException | RuntimeException e) {
            return I18n.format("container.repair.cost", args);
        }
    }

    private static String text(String own, String key, Object... args) {
        int levels = levels(args);
        if (!AnvilXp.enabled() || levels < 0) {
            return I18n.format(key, args);
        }
        return I18n.format(own, number(AnvilXp.pointsForLevels(levels)));
    }

    /** Die Level aus den Argumenten - Minecraft gibt eine Zahl mit, JEI schon Text. -1: keine. */
    static int levels(Object[] args) {
        if (args == null || args.length != 1) {
            return -1;
        }
        if (args[0] instanceof Integer) {
            return Math.max(0, (Integer) args[0]);
        }
        if (args[0] instanceof String) {
            try {
                return Math.max(0, Integer.parseInt((String) args[0]));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /** 1.395 auf Deutsch, 1,395 auf Englisch - nach der Sprache des Spiels. */
    static String number(long value) {
        Locale locale = Locale.ENGLISH;
        try {
            String code = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
            if (code != null && code.startsWith("de")) {
                locale = Locale.GERMAN;
            }
        } catch (RuntimeException e) {
            // ohne Sprache: englisch
        }
        return NumberFormat.getIntegerInstance(locale).format(value);
    }
}
