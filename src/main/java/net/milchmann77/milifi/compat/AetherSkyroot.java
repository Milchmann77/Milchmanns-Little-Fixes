package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Die Skyroot-Werkzeuge von Aether II verhalten sich wie gewoehnliche
 * Holzwerkzeuge - ohne ihre Faehigkeit, Gegenstaende zu vervielfachen.
 *
 * Aether II gibt ihnen zwei solche Faehigkeiten:
 *
 * 1. Spitzhacke, Axt und Schaufel ("Doubles block drops"): Beim Abbauen ruft
 *    ItemToolListener den ItemSkyrootToolHandler, und der haengt die Drops noch
 *    (Glueck + 1) Mal an - ohne Glueck doppelt, mit Glueck III fuenffach, mit
 *    hoeherem Glueck entsprechend mehr. Ausgenommen sind nur Bloecke, die ein
 *    Spieler von Hand gesetzt hat. Was ein Kolben verschiebt oder eine Maschine
 *    direkt in die Welt setzt, gilt als natuerlich - so laesst sich ein
 *    Diamantblock beliebig oft vervielfachen.
 *
 * 2. Das Schwert ("Doubles drops") - und ebenso die drei Werkzeuge, wenn man mit
 *    ihnen zuschlaegt: ItemSkyrootSwordListener legt alles, was ein getoetetes
 *    Wesen fallen laesst, ein zweites Mal hin. Auch das Inventar eines
 *    getoeteten Spielers, denn dessen Drops kommen als PlayerDropsEvent - und
 *    das ist ein LivingDropsEvent.
 *
 * Die Werte (Abbaustufe 0, Haltbarkeit 59, Tempo 2, Verzauberbarkeit 15, beim
 * Schwert der Werkstoff WOOD) sind schon genau die von Holz. Es genuegt also,
 * die Faehigkeiten abzuschalten:
 *
 * - Aus ItemToolListener.handlers (je Werkstoff eine Faehigkeit) faellt die von
 *   Skyroot heraus. Damit sind die Mehrfach-Drops weg und die Zeile
 *   "Ability: Doubles block drops" im Tooltip; Abbautempo und alles andere
 *   laufen wie bei einem Werkzeug ohne Faehigkeit.
 * - ItemSkyrootSwordListener wird vom Event-Bus abgemeldet.
 * - Das Schwert bekommt die Faehigkeitsart NONE. Sie steuert nur den Tooltip,
 *   die Zeile "Ability: Doubles drops" verschwindet.
 *
 * Die anderen Werkzeuge von Aether II (Holystone, Zanite, Gravitite, Arkenium)
 * behalten ihre Faehigkeiten. Fehlt eine der Stellen - etwa in einer anderen
 * Version von Aether II -, steht es im Log, und der Rest gilt trotzdem.
 *
 * Erst in init: Dann hat Aether II seine Gegenstaende angelegt und seine
 * Listener angemeldet. Nur aufrufen, wenn Aether II geladen ist.
 */
public final class AetherSkyroot {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TOOL_LISTENER = "com.gildedgames.aether.common.events.listeners.items.ItemToolListener";
    static final String TOOL_HANDLER = "com.gildedgames.aether.common.items.tools.handlers.ItemSkyrootToolHandler";
    static final String SWORD_LISTENER = "com.gildedgames.aether.common.events.listeners.items.ItemSkyrootSwordListener";
    static final ResourceLocation SWORD = new ResourceLocation("aether", "skyroot_sword");

    private AetherSkyroot() {
    }

    public static void apply() {
        boolean tools = disableToolAbility(AetherSkyroot.class.getClassLoader());
        boolean drops = disableDropListener(MinecraftForge.EVENT_BUS);
        boolean tooltip = hideAbility(ForgeRegistries.ITEMS.getValue(SWORD));
        if (tools && drops && tooltip) {
            LOG.info("Aether II: Skyroot-Werkzeuge und -Schwert sind jetzt gewoehnliches Holz - keine Mehrfach-Drops, "
                    + "kein Faehigkeits-Tooltip.");
            return;
        }
        if (!tools) {
            LOG.warn("Aether II: Faehigkeit der Skyroot-Werkzeuge nicht gefunden - sie koennen weiter Bloecke vervielfachen.");
        }
        if (!drops) {
            LOG.warn("Aether II: ItemSkyrootSwordListener nicht gefunden - Skyroot-Schwert und -Werkzeuge koennen "
                    + "weiter Drops verdoppeln.");
        }
        if (!tooltip) {
            LOG.warn("Aether II: Faehigkeit des Skyroot-Schwerts nicht gefunden - der Tooltip bleibt.");
        }
    }

    /**
     * Nimmt die Skyroot-Faehigkeit aus ItemToolListener.handlers.
     * true, wenn sie dort stand und jetzt weg ist.
     */
    static boolean disableToolAbility(ClassLoader loader) {
        try {
            Class<?> listener = Class.forName(TOOL_LISTENER, true, loader);
            Field field = listener.getDeclaredField("handlers");
            field.setAccessible(true);
            Object handlers = field.get(null);
            if (!(handlers instanceof Map)) {
                return false;
            }
            boolean removed = false;
            // Nach der Klasse der Faehigkeit, nicht nach dem Schluessel (dem Namen des
            // Werkstoffs) - der Name koennte sich aendern, die Klasse kaum.
            for (Iterator<?> it = ((Map<?, ?>) handlers).values().iterator(); it.hasNext();) {
                Object handler = it.next();
                if (handler != null && TOOL_HANDLER.equals(handler.getClass().getName())) {
                    it.remove();
                    removed = true;
                }
            }
            return removed;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Aether II: Skyroot-Werkzeuge liessen sich nicht anpassen ({}).", String.valueOf(e));
            return false;
        }
    }

    /**
     * Meldet ItemSkyrootSwordListener vom Bus ab. Aether II meldet ihn als
     * Klasse an (@EventBusSubscriber); fuer den Fall, dass eine andere Version
     * ein Objekt anmeldet, zaehlt auch das.
     */
    static boolean disableDropListener(EventBus bus) {
        try {
            // Abmelden geht nur mit genau dem angemeldeten Schluessel - den gibt es
            // nur in der Liste des Busses, wie in WaterSkinCompat.
            Field field = EventBus.class.getDeclaredField("listeners");
            field.setAccessible(true);
            Map<?, ?> listeners = (Map<?, ?>) field.get(bus);
            int removed = 0;
            for (Object target : new ArrayList<Object>(listeners.keySet())) {
                Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
                if (SWORD_LISTENER.equals(type.getName())) {
                    bus.unregister(target);
                    removed++;
                }
            }
            return removed > 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Aether II: ItemSkyrootSwordListener liess sich nicht abmelden ({}).", String.valueOf(e));
            return false;
        }
    }

    /** Setzt die Faehigkeitsart (ItemAetherSword.abilityType) des Schwerts auf NONE. */
    static boolean hideAbility(Item sword) {
        if (sword == null) {
            return false;
        }
        try {
            for (Class<?> type = sword.getClass(); type != null && type != Item.class; type = type.getSuperclass()) {
                Field field;
                try {
                    field = type.getDeclaredField("abilityType");
                } catch (NoSuchFieldException e) {
                    continue;
                }
                Object none = null;
                Object[] constants = field.getType().getEnumConstants();
                for (Object constant : constants == null ? new Object[0] : constants) {
                    if ("NONE".equals(((Enum<?>) constant).name())) {
                        none = constant;
                    }
                }
                if (none == null) {
                    return false;
                }
                field.setAccessible(true);   // das Feld ist final - als Objektfeld laesst es sich so trotzdem setzen
                field.set(sword, none);
                return true;
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Aether II: Tooltip des Skyroot-Schwerts liess sich nicht anpassen ({}).", String.valueOf(e));
            return false;
        }
    }
}
