package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Map;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Water Skin wertet jedes Getraenk ein zweites Mal aus. Sein ThirstManager merkt
 * sich den Durst, nachdem ToughAsNails getrunken hat, setzt ihn nach allen anderen
 * Handlern darauf zurueck und rechnet dann mit eigenen, festen Werten neu:
 * <ul>
 * <li>Getraenke von ToughAsNails (Saefte, gereinigtes Wasser, Feldflasche) zaehlen
 * doppelt.</li>
 * <li>Die Feldflasche gilt dabei als ungefiltertes Wasser - mit 75 % Durst-Risiko,
 * obwohl in Revelation++ nur gereinigtes Wasser hineinpasst.</li>
 * <li>Bei allem anderen ersetzt er die Hydration von ToughAsNails durch einen
 * kleineren Wert und wuerfelt das Durst-Risiko ein zweites Mal.</li>
 * </ul>
 * Gebraucht wird von Water Skin nur die Anzeige der Hydration. Deshalb meldet milifi
 * den ThirstManager wieder vom Event-Bus ab; Anzeige und Synchronisierung bleiben.
 */
public final class WaterSkinCompat {

	private static final Logger LOG = LogManager.getLogger("milifi");
	private static final String THIRST_MANAGER = "blockynoob.waterskin.common.main.ThirstManager";

	private WaterSkinCompat() {
	}

	public static void disableDrinkHandler() {
		if (!Loader.isModLoaded("waterskin")) {
			return;
		}
		try {
			// Forge kennt kein Abmelden nach Klasse, nur nach Objekt - und das Objekt
			// hat Water Skin nirgends aufbewahrt. Also aus der Liste des Busses holen.
			Field field = EventBus.class.getDeclaredField("listeners");
			field.setAccessible(true);
			Map<?, ?> listeners = (Map<?, ?>) field.get(MinecraftForge.EVENT_BUS);
			int removed = 0;
			for (Object handler : new ArrayList<Object>(listeners.keySet())) {
				if (THIRST_MANAGER.equals(handler.getClass().getName())) {
					MinecraftForge.EVENT_BUS.unregister(handler);
					removed++;
				}
			}
			if (removed > 0) {
				LOG.info("Water Skin: Getraenke-Auswertung abgemeldet - Durst vergibt nur noch ToughAsNails, die Hydrationsanzeige bleibt.");
			} else {
				LOG.warn("Water Skin: ThirstManager nicht gefunden - Getraenke koennten doppelt zaehlen.");
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			LOG.warn("Water Skin: Getraenke-Auswertung liess sich nicht abmelden ({}) - Getraenke koennten doppelt zaehlen.", String.valueOf(e));
		}
	}
}
