package net.milchmann77.milifi.atm;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import net.milchmann77.milifi.init.MilifiCoins;
import net.milchmann77.milifi.item.ItemCrypto;

/**
 * Die Konten am Geldautomaten, als kurzer Schluessel - so stehen sie im
 * Spielstand und gehen uebers Netz:
 *
 *   emc     der EMC-Stand von ProjectE (1 EMC = 1 Euro)
 *   fe      das Konto von ForgeEssentials - nur auf einem richtigen Server
 *   eur     ein Euro-Konto von milifi, nur wenn es weder EMC noch
 *           ForgeEssentials gibt (oder noch etwas darauf liegt)
 *   c:BTC   je Kryptowaehrung eines
 *
 * EMC und ForgeEssentials kennen nur ganze Zahlen. Was ein Tausch dort an
 * Nachkommastellen ergibt, verwahrt milifi unter demselben Schluessel - der
 * Kontostand ist beides zusammen.
 */
public final class AtmAccount {

    public static final String EMC = "emc";
    public static final String FE = "fe";
    public static final String EUR = "eur";
    public static final String CRYPTO = "c:";

    private AtmAccount() {
    }

    public static String crypto(String symbol) {
        return CRYPTO + symbol.toUpperCase(Locale.ROOT);
    }

    public static boolean isCrypto(String key) {
        return key != null && key.startsWith(CRYPTO) && key.length() > CRYPTO.length();
    }

    /** Euro-Konten: dorthin gehen Muenzen, von dort kommen sie. */
    public static boolean isEuro(String key) {
        return EMC.equals(key) || FE.equals(key) || EUR.equals(key);
    }

    /** "BTC" aus "c:BTC", sonst null. */
    @Nullable
    public static String symbol(String key) {
        return isCrypto(key) ? key.substring(CRYPTO.length()) : null;
    }

    /** Kuerzel -> Muenze, beim ersten Gebrauch aus MilifiCoins (ueber 800 Muenzen - nicht jedes Mal suchen). */
    private static volatile Map<String, ItemCrypto> bySymbol;

    /** Die Muenze zu einem Krypto-Konto, null, wenn es sie nicht (mehr) gibt. */
    @Nullable
    public static ItemCrypto coin(String key) {
        String symbol = symbol(key);
        if (symbol == null) {
            return null;
        }
        Map<String, ItemCrypto> map = bySymbol;
        if (map == null) {
            map = new HashMap<String, ItemCrypto>();
            for (ItemCrypto coin : MilifiCoins.all()) {
                map.put(coin.getSymbol(), coin);
            }
            bySymbol = map;
        }
        return map.get(symbol);
    }

    /** Ein Schluessel, den es geben kann - alles andere vom Client wird abgelehnt. */
    public static boolean known(String key) {
        return EMC.equals(key) || FE.equals(key) || EUR.equals(key) || coin(key) != null;
    }

    /** Nachkommastellen, die das Konto bei Ein- und Auszahlung als Gegenstand kennt. */
    public static int itemScale(String key) {
        return isEuro(key) ? 2 : 0;
    }
}
