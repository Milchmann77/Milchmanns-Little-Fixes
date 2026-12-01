package net.milchmann77.milifi.wallet;

/**
 * Betraege in Cent lesen und schreiben - ohne Minecraft, damit es auf beiden
 * Seiten und im Test gleich laeuft.
 *
 * Geschrieben wird mit den Trennzeichen, die die Sprachdatei vorgibt
 * (deutsch: 12.345,67). Gelesen wird grosszuegig: "12345,67", "12.345,67",
 * "12345.67", "12,345.67", auch mit Leerzeichen und Euro-Zeichen. Das letzte
 * Trennzeichen mit ein oder zwei Ziffern dahinter trennt die Cent ab, alle
 * anderen gliedern nur die Tausender. Mit genau drei Ziffern dahinter ist es
 * auch nur ein Tausendertrenner - "12.345" sind zwoelftausend Euro, nicht zwoelf.
 */
public final class WalletMoney {

    /** Mehr Ziffern vor dem Komma nimmt das Feld nicht an - so bleibt alles weit unter Long.MAX_VALUE. */
    static final int MAX_EURO_DIGITS = 13;

    private WalletMoney() {
    }

    /** Ein Betrag mit Tausendertrennern und zwei Nachkommastellen, ohne Waehrungszeichen. */
    public static String format(long cents, char thousands, char decimal) {
        if (cents < 0) {
            return "-" + format(cents == Long.MIN_VALUE ? Long.MAX_VALUE : -cents, thousands, decimal);
        }
        long rest = cents % 100;
        return group(cents / 100, thousands) + decimal + (rest < 10 ? "0" : "") + rest;
    }

    /** Eine ganze Zahl mit Tausendertrennern: 1234567 wird 1.234.567. */
    public static String group(long n, char thousands) {
        String digits = Long.toString(n);
        StringBuilder out = new StringBuilder();
        int first = digits.length() % 3;
        if (first == 0) {
            first = 3;
        }
        out.append(digits, 0, first);
        for (int i = first; i < digits.length(); i += 3) {
            out.append(thousands).append(digits, i, i + 3);
        }
        return out.toString();
    }

    /** Darf das Zeichen ins Betragsfeld? Ziffern, Punkt, Komma, Leerzeichen, Euro-Zeichen. */
    public static boolean allowed(char c) {
        return (c >= '0' && c <= '9') || c == '.' || c == ',' || c == ' ' || c == '\u20ac';
    }

    /** Der Betrag in Cent, -1, wenn sich daraus keiner lesen laesst. */
    public static long parse(String text) {
        if (text == null) {
            return -1;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!allowed(c) && c != '\u00a0') {
                return -1;
            }
            if ((c >= '0' && c <= '9') || c == '.' || c == ',') {
                sb.append(c);
            }
        }
        String s = sb.toString();
        if (s.replace(".", "").replace(",", "").isEmpty()) {
            return -1;   // keine einzige Ziffer
        }
        int last = Math.max(s.lastIndexOf('.'), s.lastIndexOf(','));
        String euros = s;
        String cents = "";
        if (last >= 0) {
            int after = s.length() - last - 1;
            if (after <= 2) {
                euros = s.substring(0, last);
                cents = s.substring(last + 1);
            } else if (after != 3) {
                return -1;   // "12,3456" - zu viele Nachkommastellen
            }
        }
        euros = euros.replace(".", "").replace(",", "");
        if (euros.isEmpty()) {
            euros = "0";     // ",50"
        }
        if (euros.length() > MAX_EURO_DIGITS) {
            return -1;
        }
        long value = Long.parseLong(euros) * 100;
        if (cents.length() == 1) {
            value += (cents.charAt(0) - '0') * 10;
        } else if (cents.length() == 2) {
            value += Long.parseLong(cents);
        }
        return value;
    }
}
