package net.milchmann77.milifi.client.config;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Arrays;

import net.milchmann77.milifi.config.ConfigDefaults;
import net.milchmann77.milifi.config.ConfigLayout;
import net.minecraftforge.common.config.Config;

/**
 * Eine Einstellung im Menue: das Feld in Milchmann77ConfigHandler mit allem, was Forge an
 * Anmerkungen dazu kennt (@Name, @Comment, Bereich, Neustart), dazu Symbol und Kategorie aus
 * ConfigLayout - und der Wert, so wie er gerade im Menue steht.
 *
 * saved ist der Wert beim Oeffnen bzw. nach dem letzten Speichern, pending der bearbeitete.
 * Geschrieben wird erst beim Speichern (ConfigModel.save).
 */
final class ConfigEntry {

    enum Kind { BOOL, INT, DOUBLE, FLOAT, STRING, CHOICE, ENUM, STRING_LIST, INT_LIST }

    /** "[Default: ...]" bzw. "[Range: a ~ b, Default: ...]" am Ende eines Kommentars - zeigt das Menue selbst. */
    private static final String DEFAULT_SUFFIX = "\\s*\\[(?:Range: [^\\]]*?, )?Default: [^\\]]*\\]\\s*$";

    final Field field;
    /** Feldname in Milchmann77ConfigHandler, Grundlage der Sprachschluessel. */
    final String key;
    /** Name in der Config-Datei (@Name oder der Feldname). */
    final String name;
    /** Englische Beschreibung (@Comment) ohne den Standardwert am Ende. */
    final String comment;
    final Kind kind;
    final boolean hasMin;
    final boolean hasMax;
    final double min;
    final double max;
    /** Wirkt erst nach einem Neustart von Minecraft. */
    final boolean restart;
    final String icon;
    final String category;
    final String section;
    /** CHOICE: erlaubte Texte, ENUM: Namen der Konstanten, sonst null. */
    final String[] choices;
    private final Object[] enumValues;
    /** Standardwert aus dem Code, null wenn unbekannt. */
    final Object def;

    Object saved;
    Object pending;
    /** Text im Eingabefeld, solange er vom Wert abweicht (auch ungueltig); sonst null. */
    String text;
    boolean invalid;

    private ConfigEntry(Field field, Kind kind, ConfigLayout.Entry layout, String category, String section) {
        this.field = field;
        this.key = field.getName();
        Config.Name n = field.getAnnotation(Config.Name.class);
        this.name = n != null && !n.value().isEmpty() ? n.value() : key;
        Config.Comment c = field.getAnnotation(Config.Comment.class);
        String joined = c == null ? "" : String.join("\n", c.value());
        this.comment = joined.replaceAll(DEFAULT_SUFFIX, "").trim();
        this.kind = kind;

        Config.RangeInt ri = field.getAnnotation(Config.RangeInt.class);
        Config.RangeDouble rd = field.getAnnotation(Config.RangeDouble.class);
        if (ri != null) {
            hasMin = ri.min() != Integer.MIN_VALUE;
            hasMax = ri.max() != Integer.MAX_VALUE;
            min = ri.min();
            max = ri.max();
        } else if (rd != null) {
            // Forge setzt fuer ein fehlendes min Double.MIN_VALUE (die kleinste positive Zahl) ein.
            hasMin = rd.min() != Double.MIN_VALUE && rd.min() != -Double.MAX_VALUE;
            hasMax = rd.max() != Double.MAX_VALUE;
            min = rd.min();
            max = rd.max();
        } else {
            hasMin = false;
            hasMax = false;
            min = 0;
            max = 0;
        }

        this.restart = field.isAnnotationPresent(Config.RequiresMcRestart.class)
                || field.isAnnotationPresent(Config.RequiresWorldRestart.class)
                || layout != null && layout.needsRestart();
        this.icon = layout != null ? layout.icon : ConfigLayout.OTHER_ICON;
        this.category = category;
        this.section = section;

        if (kind == Kind.ENUM) {
            enumValues = field.getType().getEnumConstants();
            choices = new String[enumValues.length];
            for (int i = 0; i < enumValues.length; i++) {
                choices[i] = ((Enum<?>) enumValues[i]).name();
            }
        } else {
            enumValues = null;
            choices = kind == Kind.CHOICE ? layout.choices() : null;
        }

        this.def = ConfigDefaults.has(key) ? ConfigDefaults.get(key) : null;
        this.saved = read();
        this.pending = ConfigDefaults.copy(saved);
    }

    /** Baut den Eintrag, oder null fuer Feldtypen, die das Menue nicht kennt. */
    static ConfigEntry create(Field field, ConfigLayout.Entry layout, String category, String section) {
        Class<?> type = field.getType();
        Kind kind;
        if (type == boolean.class) {
            kind = Kind.BOOL;
        } else if (type == int.class) {
            kind = Kind.INT;
        } else if (type == double.class) {
            kind = Kind.DOUBLE;
        } else if (type == float.class) {
            kind = Kind.FLOAT;
        } else if (type == String.class) {
            kind = layout != null && layout.choices() != null ? Kind.CHOICE : Kind.STRING;
        } else if (type == String[].class) {
            kind = Kind.STRING_LIST;
        } else if (type == int[].class) {
            kind = Kind.INT_LIST;
        } else if (type.isEnum()) {
            kind = Kind.ENUM;
        } else {
            return null;
        }
        return new ConfigEntry(field, kind, layout, category, section);
    }

    /** Aktueller Wert des Feldes (Listen als Kopie). */
    Object read() {
        try {
            return ConfigDefaults.copy(field.get(null));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Schreibt einen Wert ins Feld. */
    void write(Object value) {
        try {
            field.set(null, ConfigDefaults.copy(value));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    boolean isChanged() {
        return !same(pending, saved);
    }

    boolean isDefault() {
        return def == null || same(pending, def);
    }

    void resetToDefault() {
        if (def != null) {
            pending = ConfigDefaults.copy(def);
        }
        text = null;
        invalid = false;
    }

    void undo() {
        pending = ConfigDefaults.copy(saved);
        text = null;
        invalid = false;
    }

    /** Uebernimmt einen eingetippten Text: gueltig wird er der neue Wert, sonst bleibt der alte. */
    void edit(String typed) {
        Object value = parse(typed);
        text = typed;
        invalid = value == null;
        if (value != null) {
            pending = value;
        }
    }

    /** Text fuer ein Eingabefeld. */
    String editText() {
        return text != null ? text : format(pending);
    }

    boolean isTextKind() {
        return kind == Kind.INT || kind == Kind.DOUBLE || kind == Kind.FLOAT || kind == Kind.STRING;
    }

    boolean isListKind() {
        return kind == Kind.STRING_LIST || kind == Kind.INT_LIST;
    }

    /** Wechselt bei CHOICE und ENUM zum naechsten (dir 1) oder vorigen (dir -1) Wert. */
    void cycle(int dir) {
        if (choices == null || choices.length == 0) {
            return;
        }
        String current = kind == Kind.ENUM ? ((Enum<?>) pending).name() : String.valueOf(pending);
        int index = Arrays.asList(choices).indexOf(current);
        int next = index < 0 ? (dir > 0 ? 0 : choices.length - 1) : Math.floorMod(index + dir, choices.length);
        pending = kind == Kind.ENUM ? enumValues[next] : choices[next];
    }

    /** Text -> Wert fuer Zahlen und Texte; null, wenn der Text nicht passt oder ausserhalb des Bereichs liegt. */
    Object parse(String typed) {
        String t = typed.trim();
        switch (kind) {
            case STRING:
                return typed;
            case INT:
                return parseInt(t);
            case DOUBLE:
            case FLOAT:
                return parseDecimal(t);
            default:
                return null;
        }
    }

    /** Eine Zahl fuer INT und fuer die Elemente von INT_LIST. */
    Integer parseInt(String t) {
        try {
            long l = Long.parseLong(t.trim());
            if (l < Integer.MIN_VALUE || l > Integer.MAX_VALUE || !inRange(l)) {
                return null;
            }
            return Integer.valueOf((int) l);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Object parseDecimal(String t) {
        String s = t.replace(',', '.');
        if (s.isEmpty()) {
            return null;
        }
        try {
            double d = Double.parseDouble(s);
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return null;
            }
            if (kind == Kind.FLOAT) {
                if (Math.abs(d) > Float.MAX_VALUE) {
                    return null;
                }
                float f = (float) d;
                return inRange(f) ? Float.valueOf(f) : null;
            }
            return inRange(d) ? Double.valueOf(d) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    boolean inRange(double value) {
        return (!hasMin || value >= min) && (!hasMax || value <= max);
    }

    /** Wert -> Text, so wie er im Eingabefeld und im Tooltip steht. */
    String format(Object value) {
        if (value == null) {
            return "";
        }
        switch (kind) {
            case INT:
                return value.toString();
            case DOUBLE:
                return number(Double.toString((Double) value));
            case FLOAT:
                return number(Float.toString((Float) value));
            case STRING_LIST:
                return String.join(", ", (String[]) value);
            case INT_LIST: {
                StringBuilder sb = new StringBuilder();
                for (int v : (int[]) value) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append(v);
                }
                return sb.toString();
            }
            case ENUM:
                return ((Enum<?>) value).name();
            default:
                return String.valueOf(value);
        }
    }

    /** Zahl ohne ueberfluessige Nullen und ohne Exponent: 1.0 -> 1, 6.0E6 -> 6000000, 1.0E-6 -> 0.000001. */
    static String number(String javaText) {
        try {
            return new BigDecimal(javaText).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return javaText;
        }
    }

    /** Text des Bereichs fuer den Tooltip (Zahlen wie im Eingabefeld). */
    String rangeNumber(double value) {
        if (kind == Kind.INT || kind == Kind.INT_LIST) {
            return Long.toString((long) value);
        }
        return number(Double.toString(value));
    }

    static boolean same(Object a, Object b) {
        if (a instanceof String[] && b instanceof String[]) {
            return Arrays.equals((String[]) a, (String[]) b);
        }
        if (a instanceof int[] && b instanceof int[]) {
            return Arrays.equals((int[]) a, (int[]) b);
        }
        return a == null ? b == null : a.equals(b);
    }
}
