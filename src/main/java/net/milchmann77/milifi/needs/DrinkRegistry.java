package net.milchmann77.milifi.needs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;

/**
 * Welches Getraenk wie viele Millibucket bringt.
 *
 * Drei Quellen, in dieser Reihenfolge gefragt:
 *
 *   1. die eigene Liste aus der milifi-Config
 *   2. eine kleine eingebaute Liste
 *   3. drink_stats.json von ToughAsNails, falls vorhanden und erlaubt
 *
 * Die TAN-Datei wird direkt gelesen, nicht ueber deren API. Damit braucht die
 * Mod keine Abhaengigkeit, und wenn ToughAsNails fehlt, bleibt einfach die
 * eigene Liste uebrig.
 *
 * Die eingebaute Liste steht bewusst hier und nicht nur als Vorgabe in der
 * Config: in einer schon bestehenden Config-Datei behaelt Forge die alte Liste,
 * eine neue Vorgabe kaeme also nie an. Ueberschreiben laesst sich jeder Eintrag
 * trotzdem - die eigene Liste wird zuerst gefragt.
 */
public final class DrinkRegistry {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /**
     * Getraenke, die sonst niemand meldet.
     *
     * ToughAsNails fuehrt in drink_stats.json nur die Sachen anderer Mods; die
     * eigenen Flaschen wickelt es intern ab und taucht dort nicht auf.
     *
     * Die Saefte von ToughAsNails zaehlen wie alles aus drink_stats.json: so
     * viele Durstpunkte, wie sie loeschen, mal "Bladder thirst to millibuckets"
     * (juiceLines). Die Punkte stehen in TANs ItemFruitJuice.JuiceType:
     *
     *   0 Apfel 8, 1 Rote Bete 10, 2 Kaktus 9, 3 Karotte 8, 4 Chorusfrucht 12,
     *   5 Glitzernde Melone 16, 6 Goldener Apfel 20, 7 Goldene Karotte 14,
     *   8 Melone 8, 9 Kuerbis 7
     */
    private static final String[] BUILT_IN_LINES = new String[] {
        "toughasnails:purified_water_bottle:0=500",
        "toughasnails:water_bottle:0=250"
    };

    /** Durstpunkte der Saefte, falls ToughAsNails sie nicht selbst nennt (Metadaten 0 bis 9). */
    static final int[] JUICE_THIRST = {8, 10, 9, 8, 12, 16, 20, 14, 8, 7};

    private static final List<Rule> OWN = new ArrayList<Rule>();
    private static final List<Rule> BUILT_IN = new ArrayList<Rule>();
    private static final List<Rule> TAN = new ArrayList<Rule>();

    private static boolean tanFileFound;

    private DrinkRegistry() {
    }

    private static final class Rule {
        final MatchSpec spec;
        final int milliBuckets;

        Rule(MatchSpec spec, int milliBuckets) {
            this.spec = spec;
            this.milliBuckets = milliBuckets;
        }
    }

    private static final Comparator<Rule> BY_SPECIFICITY = new Comparator<Rule>() {
        @Override
        public int compare(Rule a, Rule b) {
            return b.spec.specificity() - a.spec.specificity();
        }
    };

    // ------------------------------------------------------------------
    // Laden
    // ------------------------------------------------------------------

    public static void reload() {
        OWN.clear();
        BUILT_IN.clear();
        TAN.clear();
        tanFileFound = false;

        load(Milchmann77ConfigHandler.bladderDrinks, OWN);
        load(BUILT_IN_LINES, BUILT_IN);
        load(juiceLines(), BUILT_IN);
        if (Milchmann77ConfigHandler.bladderUseToughAsNails) {
            loadToughAsNails();
        }

        Collections.sort(OWN, BY_SPECIFICITY);
        Collections.sort(BUILT_IN, BY_SPECIFICITY);
        Collections.sort(TAN, BY_SPECIFICITY);

        LOG.info("Harndrang: {} eigene Getraenke, {} eingebaute, {} aus ToughAsNails{}.",
                OWN.size(), BUILT_IN.size(), TAN.size(),
                Milchmann77ConfigHandler.bladderUseToughAsNails && !tanFileFound
                        ? " (drink_stats.json nicht gefunden)" : "");
    }

    /**
     * Die Saefte: fruit_juice:n = Durstpunkte * bladderThirstToMilliBuckets. Die
     * Punkte fragt milifi bei ToughAsNails selbst (JuiceType.getThirst, so wie
     * es sie beim Trinken vergibt), sonst JUICE_THIRST.
     */
    static String[] juiceLines() {
        int[] thirst = JUICE_THIRST.clone();
        try {
            Class<?> type = Class.forName("toughasnails.item.ItemFruitJuice$JuiceType");
            Object[] values = (Object[]) type.getMethod("values").invoke(null);
            java.lang.reflect.Method getThirst = type.getMethod("getThirst");
            thirst = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                thirst[i] = (Integer) getThirst.invoke(values[i]);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // Ohne ToughAsNails (oder anders gebaut): die bekannten Werte.
        }
        double factor = Milchmann77ConfigHandler.bladderThirstToMilliBuckets;
        String[] lines = new String[thirst.length];
        for (int i = 0; i < thirst.length; i++) {
            lines[i] = "toughasnails:fruit_juice:" + i + "=" + Math.max(0, (int) Math.round(thirst[i] * factor));
        }
        return lines;
    }

    private static void load(String[] lines, List<Rule> target) {
        if (lines == null) {
            return;
        }
        for (String line : lines) {
            if (line == null || line.trim().isEmpty() || line.trim().startsWith("#")) {
                continue;
            }
            int eq = line.lastIndexOf('=');
            if (eq < 0) {
                LOG.warn("Harndrang: kein '=' in der Getraenkezeile \"{}\" - uebersprungen.", line);
                continue;
            }
            MatchSpec spec = MatchSpec.parse(line.substring(0, eq));
            if (spec == null) {
                LOG.warn("Harndrang: Getraenkezeile \"{}\" nicht lesbar - uebersprungen.", line);
                continue;
            }
            int mb;
            try {
                mb = Integer.parseInt(line.substring(eq + 1).trim());
            } catch (NumberFormatException e) {
                LOG.warn("Harndrang: \"{}\" ist keine Zahl in \"{}\" - uebersprungen.",
                        line.substring(eq + 1).trim(), line);
                continue;
            }
            target.add(new Rule(spec, mb));
        }
    }

    private static void loadToughAsNails() {
        File file = new File(Loader.instance().getConfigDir(), "toughasnails/drink_stats.json");
        if (!file.isFile()) {
            return;
        }
        tanFileFound = true;

        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(file), StandardCharsets.UTF_8));
            JsonElement root = new JsonParser().parse(reader);
            if (!root.isJsonArray()) {
                LOG.warn("Harndrang: drink_stats.json ist keine Liste - wird ignoriert.");
                return;
            }
            JsonArray array = root.getAsJsonArray();
            double factor = Milchmann77ConfigHandler.bladderThirstToMilliBuckets;

            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                if (!entry.has("item") || !entry.get("item").isJsonObject()) {
                    continue;
                }
                JsonObject item = entry.getAsJsonObject("item");
                if (!item.has("name")) {
                    continue;
                }

                StringBuilder text = new StringBuilder(item.get("name").getAsString());
                text.append(':').append(item.has("metadata") ? item.get("metadata").getAsInt() : 0);
                if (item.has("nbt")) {
                    text.append(item.get("nbt").getAsString());
                }

                MatchSpec spec = MatchSpec.parse(text.toString());
                if (spec == null) {
                    continue;
                }

                double thirst = entry.has("thirst") ? entry.get("thirst").getAsDouble() : 0.0D;
                if (thirst <= 0.0D) {
                    continue;
                }
                TAN.add(new Rule(spec, Math.max(1, (int) Math.round(thirst * factor))));
            }
        } catch (Exception e) {
            LOG.warn("Harndrang: drink_stats.json liess sich nicht lesen ({}). "
                    + "Es gilt nur die eigene Liste.", e.toString());
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Exception ignored) {
                    // beim Schliessen ist nichts mehr zu retten
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Abfrage
    // ------------------------------------------------------------------

    /** Millibucket fuer dieses Item, oder 0 wenn es kein Getraenk ist. */
    public static int amountFor(ItemStack stack) {
        int own = firstMatch(OWN, stack);
        if (own > 0) {
            return own;
        }
        int builtIn = firstMatch(BUILT_IN, stack);
        if (builtIn > 0) {
            return builtIn;
        }
        return firstMatch(TAN, stack);
    }

    private static int firstMatch(List<Rule> rules, ItemStack stack) {
        for (Rule rule : rules) {
            if (rule.spec.matches(stack)) {
                return rule.milliBuckets;
            }
        }
        return 0;
    }

    public static int ownCount() {
        return OWN.size();
    }

    public static int builtInCount() {
        return BUILT_IN.size();
    }

    public static int toughAsNailsCount() {
        return TAN.size();
    }

    public static boolean isToughAsNailsFileFound() {
        return tanFileFound;
    }
}
