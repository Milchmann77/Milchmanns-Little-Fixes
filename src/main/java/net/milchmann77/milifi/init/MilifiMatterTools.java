package net.milchmann77.milifi.init;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.LogManager;

import net.milchmann77.milifi.item.matter.MatterArmor;
import net.milchmann77.milifi.item.matter.MatterTier;
import net.milchmann77.milifi.item.matter.MatterToolFactory;
import net.minecraft.item.Item;
import net.minecraftforge.fml.common.Loader;

/**
 * Die Werkzeuge und Ruestungen aus den Materien von ProjectEX.
 *
 * Sie erben von den Werkzeug- und Ruestungsklassen aus ProjectE und gibt es
 * deshalb nur, wenn ProjectE geladen ist. Ohne ProjectE bleibt die Liste
 * leer, und keine der Klassen wird je angefasst - ihre Oberklassen fehlen
 * dann.
 *
 * Jede Stufe bringt alle neun Werkzeugtypen und die vier Ruestungsteile.
 * Welche Stufen im Spiel sind, steht in TIERS - inzwischen alle zwoelf, von
 * Magenta bis Fading. Rezepte und Sprachzeilen gibt es fuer jede davon.
 *
 * Modelle gibt es nur eines je Werkzeugtyp und Ruestungsteil, nicht je Stufe:
 * die Bilder sind Graustufen-Vorlagen, die Farbe setzt MatterToolColors beim
 * Zeichnen. Zugeordnet werden sie in MilifiModels.
 */
public final class MilifiMatterTools {

    /** Wie viele Stufen registriert werden, von Magenta an gezaehlt. */
    private static final int TIERS = 12;

    private static final List<Item> ITEMS = build();

    private MilifiMatterTools() {
    }

    private static List<Item> build() {
        List<Item> items = new ArrayList<Item>();
        if (!Loader.isModLoaded("projecte")) {
            LogManager.getLogger("milifi").info(
                    "ProjectE fehlt - die Materie-Werkzeuge und -Ruestungen werden nicht registriert.");
            return Collections.unmodifiableList(items);
        }
        MatterTier[] tiers = MatterTier.values();
        for (int i = 0; i < Math.min(TIERS, tiers.length); i++) {
            items.addAll(MatterToolFactory.create(tiers[i]));
            items.addAll(MatterArmor.create(tiers[i]));
        }
        return Collections.unmodifiableList(items);
    }

    /** Alles in fester Reihenfolge: Stufe fuer Stufe, erst die Werkzeuge, dann die Ruestung. */
    public static List<Item> all() {
        return ITEMS;
    }

    /** Dasselbe als Feld - so will es ItemColors. */
    public static Item[] array() {
        return ITEMS.toArray(new Item[ITEMS.size()]);
    }
}
