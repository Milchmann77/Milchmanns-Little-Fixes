package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Betraege am Geldautomaten - genau, als BigDecimal, ohne Minecraft.
 *
 * Gespeichert wird mit bis zu 18 Nachkommastellen (SCALE): so viele, wie die
 * kleinste Einheit von Ethereum hat. Geht ein Tausch nicht auf, wird auf der
 * 18. Stelle abgeschnitten - nie aufgerundet, damit beim Tauschen nichts
 * entsteht.
 *
 * Lesen ist grosszuegig wie bei der Geldboerse: "12.345,67", "12345.67",
 * "0,5", "1 000". Das Dezimalzeichen der Sprache trennt die Nachkommastellen;
 * steht nur das andere Zeichen einmal da und nicht genau drei Ziffern
 * dahinter ("0.5" im deutschen Spiel), gilt auch das als Komma.
 */
public final class AtmMoney {

    /** Nachkommastellen, die gespeichert werden. */
    public static final int SCALE = 18;

    /** Mehr Ziffern vor dem Komma nimmt das Feld nicht an. */
    static final int MAX_DIGITS = 24;

    /** Laengster Text, der ueber das Netz kommen darf. */
    static final int MAX_TEXT = 64;

    private AtmMoney() {
    }

    /** Ein Betrag aus dem Eingabefeld, null, wenn sich keiner lesen laesst (oder er nicht positiv ist). */
    public static BigDecimal parse(String text, char decimal, char thousands) {
        if (text == null || text.length() > MAX_TEXT) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.' || c == ',') {
                sb.append(c);
            } else if (c != ' ' && c != ' ' && c != '€') {
                return null;
            }
        }
        String s = sb.toString();
        if (s.replace(".", "").replace(",", "").isEmpty()) {
            return null;
        }
        String whole;
        String fraction = "";
        int dec = s.lastIndexOf(decimal);
        if (dec >= 0) {
            whole = s.substring(0, dec);
            fraction = s.substring(dec + 1);
            if (fraction.indexOf('.') >= 0 || fraction.indexOf(',') >= 0) {
                return null;
            }
        } else {
            int first = s.indexOf(thousands);
            int last = s.lastIndexOf(thousands);
            if (first >= 0 && first == last && s.length() - last - 1 != 3) {
                whole = s.substring(0, last);      // "0.5" im deutschen Spiel
                fraction = s.substring(last + 1);
            } else {
                whole = s;
            }
        }
        whole = whole.replace(String.valueOf(thousands), "");
        if (whole.indexOf('.') >= 0 || whole.indexOf(',') >= 0) {
            return null;
        }
        if (whole.isEmpty()) {
            whole = "0";
        }
        if (whole.length() > MAX_DIGITS || fraction.length() > SCALE) {
            return null;
        }
        BigDecimal value = new BigDecimal(whole + (fraction.isEmpty() ? "" : "." + fraction));
        return value.signum() > 0 ? value : null;
    }

    /** Ein Betrag, wie ihn der Client schickt (toPlainString) - streng geprueft. null: ungueltig. */
    public static BigDecimal strict(String plain) {
        if (plain == null || plain.isEmpty() || plain.length() > MAX_TEXT) {
            return null;
        }
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (!((c >= '0' && c <= '9') || c == '.')) {
                return null;
            }
        }
        try {
            BigDecimal value = new BigDecimal(plain);
            if (value.signum() <= 0 || value.scale() > SCALE || value.precision() - value.scale() > MAX_DIGITS) {
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Fuers Netz und den Spielstand: ohne Exponent, ohne ueberfluessige Nullen. */
    public static String plain(BigDecimal value) {
        if (value == null || value.signum() == 0) {
            return "0";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    /** Aus dem Spielstand - kaputt oder negativ ist 0. */
    public static BigDecimal read(String plain) {
        if (plain == null || plain.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal value = new BigDecimal(plain);
            return value.signum() < 0 ? BigDecimal.ZERO : value;
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** Auf die gespeicherten Stellen gekuerzt - immer abgeschnitten. */
    public static BigDecimal exact(BigDecimal value) {
        return value.setScale(Math.min(SCALE, Math.max(0, value.scale())), RoundingMode.DOWN);
    }

    /**
     * Was beim Tausch herauskommt: amount Einheiten zu rateFrom Euro, in
     * Einheiten zu rateTo Euro - auf 18 Stellen abgeschnitten.
     */
    public static BigDecimal exchange(BigDecimal amount, BigDecimal rateFrom, BigDecimal rateTo) {
        if (amount == null || rateFrom == null || rateTo == null || rateTo.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return amount.multiply(rateFrom).divide(rateTo, SCALE, RoundingMode.DOWN);
    }

    /** Der Euro-Wert in ganzen Cent, abgeschnitten. */
    public static long cents(BigDecimal euros) {
        BigDecimal c = euros.movePointRight(2).setScale(0, RoundingMode.DOWN);
        return c.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0 ? Long.MAX_VALUE : c.longValue();
    }

    /** Ganze Cent als Euro. */
    public static BigDecimal euros(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }

    /**
     * Ein Betrag mit Tausendertrennern: mindestens min, hoechstens max
     * Nachkommastellen, abgeschnitten. 12.345,6 mit min 2 wird 12.345,60.
     */
    public static String format(BigDecimal value, int min, int max, char thousands, char decimal) {
        if (value == null) {
            value = BigDecimal.ZERO;
        }
        boolean negative = value.signum() < 0;
        BigDecimal v = value.abs().setScale(max, RoundingMode.DOWN);
        String digits = v.toPlainString();
        String whole = digits;
        String fraction = "";
        int dot = digits.indexOf('.');
        if (dot >= 0) {
            whole = digits.substring(0, dot);
            fraction = digits.substring(dot + 1);
        }
        int keep = fraction.length();
        while (keep > min && fraction.charAt(keep - 1) == '0') {
            keep--;
        }
        fraction = fraction.substring(0, keep);
        StringBuilder out = new StringBuilder();
        if (negative) {
            out.append('-');
        }
        int first = whole.length() % 3;
        if (first == 0) {
            first = 3;
        }
        out.append(whole, 0, first);
        for (int i = first; i < whole.length(); i += 3) {
            out.append(thousands).append(whole, i, i + 3);
        }
        if (!fraction.isEmpty()) {
            out.append(decimal).append(fraction);
        }
        return out.toString();
    }

    /**
     * Fuer kleine Zahlen genug Stellen, dass etwas zu sehen ist: wenigstens
     * "digits" gueltige Ziffern, hoechstens SCALE Nachkommastellen.
     */
    public static int significantScale(BigDecimal value, int digits, int min) {
        if (value == null || value.signum() == 0) {
            return min;
        }
        BigDecimal abs = value.abs();
        int leading = abs.precision() - abs.scale();   // Ziffern vor dem Komma (negativ: fuehrende Nullen dahinter)
        int scale = digits - leading;
        return Math.max(min, Math.min(SCALE, scale));
    }
}
