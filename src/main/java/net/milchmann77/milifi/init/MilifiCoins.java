package net.milchmann77.milifi.init;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.item.ItemCrypto;

/**
 * Legt alle Krypto-Muenzen aus assets/milifi/coins.txt an.
 *
 * Aufbau einer Zeile:  KUERZEL|Name|Farbe   (z.B. BTC|Bitcoin|6)
 * Zeilen mit # am Anfang und Leerzeilen werden uebersprungen.
 *
 * Die Liste liegt im Mod-Jar und nicht im config-Ordner: Client und Server
 * muessen genau dieselben Items kennen, sonst lehnt Forge die Verbindung ab.
 * Fehlt die Datei, bricht der Start mit einer klaren Meldung ab - lieber das,
 * als dass alle Muenzen still aus den Welten verschwinden.
 */
public final class MilifiCoins {

	private static final Logger LOG = LogManager.getLogger("milifi");

	public static final String LIST = "/assets/" + Milchmann77Constants.MODID + "/coins.txt";

	private static final String COLOR_CODES = "0123456789abcdef";

	private static final List<ItemCrypto> COINS = load();

	private MilifiCoins() {
	}

	/** Alle Muenzen in der Reihenfolge der Liste. */
	public static List<ItemCrypto> all() {
		return COINS;
	}

	private static List<ItemCrypto> load() {
		InputStream stream = MilifiCoins.class.getResourceAsStream(LIST);
		if (stream == null) {
			throw new IllegalStateException("Die Muenzliste " + LIST + " fehlt im Mod-Jar.");
		}

		List<ItemCrypto> coins = new ArrayList<ItemCrypto>();
		Set<String> seen = new HashSet<String>();
		try (BufferedReader in = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
			String raw;
			int lineNo = 0;
			while ((raw = in.readLine()) != null) {
				lineNo++;
				String line = raw.trim();
				if (lineNo == 1 && line.startsWith("\uFEFF")) {
					line = line.substring(1).trim();     // BOM, z.B. vom Windows-Editor
				}
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}

				String[] parts = line.split("\\|", -1);
				if (parts.length != 3) {
					LOG.warn("coins.txt, Zeile {}: erwartet KUERZEL|Name|Farbe, gefunden \"{}\" - uebersprungen.",
							Integer.valueOf(lineNo), line);
					continue;
				}
				String symbol = parts[0].trim().toUpperCase(Locale.ROOT);
				String name = parts[1].trim();
				String colorText = parts[2].trim().toLowerCase(Locale.ROOT);

				if (!symbol.matches("[A-Z0-9]{1,16}")) {
					LOG.warn("coins.txt, Zeile {}: Kuerzel \"{}\" darf nur A-Z und 0-9 enthalten - uebersprungen.",
							Integer.valueOf(lineNo), symbol);
					continue;
				}
				if (!seen.add(symbol)) {
					LOG.warn("coins.txt, Zeile {}: {} steht doppelt in der Liste - uebersprungen.",
							Integer.valueOf(lineNo), symbol);
					continue;
				}
				char color = colorText.length() == 1 && COLOR_CODES.indexOf(colorText.charAt(0)) >= 0
						? colorText.charAt(0)
						: 'f';
				coins.add(new ItemCrypto(symbol, name.isEmpty() ? symbol : name, color));
			}
		} catch (IOException e) {
			throw new IllegalStateException("Die Muenzliste " + LIST + " ist nicht lesbar.", e);
		}

		LOG.info("Kryptowaehrungen: {} Muenzen aus {} angelegt.", Integer.valueOf(coins.size()), LIST);
		return Collections.unmodifiableList(coins);
	}
}
