package net.milchmann77.milifi.client.config;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Texte des Einstellungsmenues aus den Sprachdateien, mit dem englischen Namen aus @Name
 * als Rueckfall, wenn ein Schluessel fehlt.
 */
@SideOnly(Side.CLIENT)
final class ConfigTexts {

    private static final String PREFIX = "milifi.config.";

    private ConfigTexts() {
    }

    static String gui(String key, Object... args) {
        return I18n.format(PREFIX + "gui." + key, args);
    }

    static String label(ConfigEntry e) {
        return or(PREFIX + e.key, e.name);
    }

    /** Kurze Beschreibung in der eigenen Sprache, oder null (dann zeigt das Menue den englischen Kommentar). */
    static String summary(ConfigEntry e) {
        String key = PREFIX + e.key + ".desc";
        return I18n.hasKey(key) ? I18n.format(key) : null;
    }

    static String category(String id) {
        return or(PREFIX + "cat." + id, id);
    }

    static String categoryDesc(String id) {
        String key = PREFIX + "cat." + id + ".desc";
        return I18n.hasKey(key) ? I18n.format(key) : null;
    }

    static String section(String id) {
        return id.isEmpty() ? "" : or(PREFIX + "sec." + id, id);
    }

    /** Anzeigename eines Auswahlwerts (CHOICE oder ENUM). */
    static String choice(ConfigEntry e, Object value) {
        if (value instanceof Enum) {
            Enum<?> constant = (Enum<?>) value;
            return or(PREFIX + "enum." + constant.getDeclaringClass().getSimpleName() + "." + constant.name(),
                    constant.name());
        }
        String raw = String.valueOf(value);
        return or(PREFIX + "choice." + e.key + "." + raw, raw);
    }

    /** Ein Wert lesbar fuer den Tooltip ("Standard: ..."). */
    static String value(ConfigEntry e, Object value) {
        switch (e.kind) {
            case BOOL:
                return gui(Boolean.TRUE.equals(value) ? "on" : "off");
            case CHOICE:
            case ENUM:
                return choice(e, value);
            case STRING:
                return ((String) value).isEmpty() ? gui("empty") : "\"" + value + "\"";
            case STRING_LIST:
                return ((String[]) value).length == 0 ? gui("empty") : e.format(value);
            case INT_LIST:
                return ((int[]) value).length == 0 ? gui("empty") : e.format(value);
            default:
                return e.format(value);
        }
    }

    /** Spielt Minecraft gerade auf Englisch? Dann ist der Kommentar selbst die Beschreibung. */
    static boolean english() {
        try {
            String code = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
            return code == null || code.toLowerCase(Locale.ROOT).startsWith("en");
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static String or(String key, String fallback) {
        return I18n.hasKey(key) ? I18n.format(key) : fallback;
    }
}
