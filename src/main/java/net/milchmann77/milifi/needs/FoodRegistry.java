package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

/**
 * Wie viel Darmfuellung ein Nahrungsmittel bringt.
 *
 * Anders als bei den Getraenken braucht es hier keine fremde Datei: fast jedes
 * Essen im Spiel ist ein ItemFood und sagt selbst, wie viele Hungerpunkte es
 * auffuellt. Das rechnen wir um. Wer einzelne Sachen anders haben will, traegt
 * sie in der Config nach - die stechen dann.
 *
 * Dazwischen liegt eine kleine eingebaute Liste fuer Essen, das kein ItemFood
 * ist. Sie steht hier und nicht nur als Vorgabe in der Config, weil Forge in
 * einer bestehenden Config-Datei die alte Liste behaelt - eine neue Vorgabe
 * kaeme dort also nie an.
 */
public final class FoodRegistry {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /**
     * Essen, das sich nicht selbst meldet.
     *
     * IndustrialCrafts gefuellte Dose ist kein ItemFood. Sie bringt einen
     * Hungerpunkt und wird ohne Ess-Animation schon beim Rechtsklick
     * gegessen - wer mehrere in der Hand hat, gleich so viele, wie in den
     * Hunger passen. Das zaehlt NeedsHandler.onRightClickItem nach.
     */
    private static final String[] BUILT_IN_LINES = new String[] {
        "ic2:filled_tin_can:0=60"
    };

    private static final List<Rule> OWN = new ArrayList<Rule>();

    private FoodRegistry() {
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

    /**
     * Die eingebaute Liste. Sie steht im Code und aendert sich nie, deshalb
     * wird sie einmal gelesen und bleibt fest - auf Server und Client gleich,
     * auch ohne reload. Die Anzeige ueber der Hotbar fragt sie auf jedem
     * Client (siehe isBuiltIn). Steht hinter BY_SPECIFICITY, weil sie beim
     * Laden der Klasse damit sortiert wird.
     */
    private static final List<Rule> BUILT_IN = builtIn();

    private static List<Rule> builtIn() {
        List<Rule> rules = new ArrayList<Rule>();
        load(BUILT_IN_LINES, rules);
        Collections.sort(rules, BY_SPECIFICITY);
        return Collections.unmodifiableList(rules);
    }

    public static void reload() {
        OWN.clear();
        load(Milchmann77ConfigHandler.bowelFoods, OWN);
        Collections.sort(OWN, BY_SPECIFICITY);

        LOG.info("Notdurft: {} eigene Nahrungseintraege, {} eingebaute, "
                + "alles andere ueber ItemFood.", OWN.size(), BUILT_IN.size());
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
                LOG.warn("Notdurft: kein '=' in der Nahrungszeile \"{}\" - uebersprungen.", line);
                continue;
            }
            MatchSpec spec = MatchSpec.parse(line.substring(0, eq));
            if (spec == null) {
                LOG.warn("Notdurft: Nahrungszeile \"{}\" nicht lesbar - uebersprungen.", line);
                continue;
            }
            try {
                target.add(new Rule(spec, Integer.parseInt(line.substring(eq + 1).trim())));
            } catch (NumberFormatException e) {
                LOG.warn("Notdurft: \"{}\" ist keine Zahl in \"{}\" - uebersprungen.",
                        line.substring(eq + 1).trim(), line);
            }
        }
    }

    /**
     * Millibucket fuer dieses Essen, oder 0 wenn es keines ist.
     *
     * Zuerst die eigene Liste, dann die Hungerpunkte des Items mal dem Faktor
     * aus der Config.
     */
    public static int amountFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }

        int own = firstMatch(OWN, stack);
        if (own > 0) {
            return own;
        }
        int builtIn = firstMatch(BUILT_IN, stack);
        if (builtIn > 0) {
            return builtIn;
        }

        if (stack.getItem() instanceof ItemFood) {
            int points = ((ItemFood) stack.getItem()).getHealAmount(stack);
            if (points > 0) {
                return Math.max(1, (int) Math.round(
                        points * Milchmann77ConfigHandler.bowelPerFoodPoint));
            }
        }
        return 0;
    }

    /**
     * Steht das Item in der eingebauten Liste? Das ist Essen, das Minecraft
     * nicht als Essen kennt - IC2s gefuellte Dose hat keine Ess-Animation.
     * Gilt ohne reload, also auch auf einem Client, der nur mit einem Server
     * verbunden ist.
     */
    public static boolean isBuiltIn(ItemStack stack) {
        return stack != null && !stack.isEmpty() && firstMatch(BUILT_IN, stack) > 0;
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
}
