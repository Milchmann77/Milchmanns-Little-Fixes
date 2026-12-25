package net.milchmann77.milifi.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Die Standardwerte aller Einstellungen, so wie sie in Milchmann77ConfigHandler stehen.
 *
 * Forge liest die Config-Datei gleich nach dem Erzeugen der Mod-Klasse in die Felder ein
 * (FMLModContainer.constructMod -> ConfigManager.sync). Danach weiss niemand mehr, was im
 * Code stand. Darum merkt sich capture() die Werte vorher - aufgerufen aus dem statischen
 * Block von Milifi, der laeuft, bevor Forge die Datei einliest. Das Einstellungsmenue
 * (client/config) braucht sie fuer "Auf Standard zuruecksetzen".
 */
public final class ConfigDefaults {

    private static final Map<String, Object> DEFAULTS = new HashMap<String, Object>();
    private static boolean captured;

    private ConfigDefaults() {
    }

    /** Merkt sich die aktuellen Werte aller oeffentlichen statischen Felder. Nur der erste Aufruf zaehlt. */
    public static synchronized void capture() {
        if (captured) {
            return;
        }
        captured = true;
        for (Field field : Milchmann77ConfigHandler.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) {
                continue;
            }
            try {
                DEFAULTS.put(field.getName(), copy(field.get(null)));
            } catch (IllegalAccessException e) {
                // oeffentlich und statisch - kommt nicht vor
            }
        }
    }

    /** Ob fuer dieses Feld ein Standardwert bekannt ist. */
    public static synchronized boolean has(String field) {
        return DEFAULTS.containsKey(field);
    }

    /** Der Standardwert (Felder und Listen als Kopie) oder null, wenn er unbekannt ist. */
    public static synchronized Object get(String field) {
        return copy(DEFAULTS.get(field));
    }

    /** Kopiert Listen, damit niemand den gemerkten Wert veraendert. */
    public static Object copy(Object value) {
        if (value instanceof String[]) {
            return ((String[]) value).clone();
        }
        if (value instanceof int[]) {
            return ((int[]) value).clone();
        }
        return value;
    }
}
