package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

/**
 * Welche Musik wo spielt - die Regeln aus der Config.
 *
 * Eine Zeile ist TYPEN=musik. Die Typen sind die Biomtypen aus Forges
 * BiomeDictionary (SNOWY, SANDY, HOT, FOREST, OCEAN ...), durch Kommas oder
 * Plus getrennt; das Biom muss alle haben. Ein Typ mit ! davor darf es nicht
 * haben. * passt auf jedes Biom. Die erste passende Zeile gewinnt.
 *
 * Die Musik ist ein Name aus sounds.json: "snow" heisst milifi:music.snow, ein
 * voller Name wie minecraft:music.game geht auch. "keep" heisst: bei der Musik
 * bleiben, die gerade laeuft - gut fuer Fluesse, die sonst mitten im Wald die
 * Musik wechseln wuerden. Laeuft noch nichts, gilt die naechste passende Zeile.
 *
 * Passt keine Zeile, gibt pick null zurueck - dann spielt Minecraft seine eigene
 * Musik.
 *
 * Die Klasse kennt Minecraft nicht; die Typen kommen als Namen herein.
 */
public final class BiomeMusicRules {

    /** Bei der laufenden Musik bleiben. */
    public static final String KEEP = "keep";

    private static final Pattern TYPE = Pattern.compile("[A-Z0-9_]+");
    private static final Pattern MUSIC = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    private static final class Rule {

        final Set<String> need;
        final Set<String> without;
        final String music;

        Rule(Set<String> need, Set<String> without, String music) {
            this.need = need;
            this.without = without;
            this.music = music;
        }

        boolean matches(Collection<String> types) {
            if (!types.containsAll(this.need)) {
                return false;
            }
            for (String type : this.without) {
                if (types.contains(type)) {
                    return false;
                }
            }
            return true;
        }
    }

    private final List<Rule> rules;

    private BiomeMusicRules(List<Rule> rules) {
        this.rules = rules;
    }

    /**
     * Liest die Zeilen. Leere Zeilen und solche mit # davor zaehlen nicht; was
     * sich nicht lesen laesst, faellt weg und steht danach in problems.
     */
    public static BiomeMusicRules parse(@Nullable String[] lines, List<String> problems) {
        List<Rule> rules = new ArrayList<Rule>();
        if (lines != null) {
            for (String raw : lines) {
                Rule rule = parseLine(raw, problems);
                if (rule != null) {
                    rules.add(rule);
                }
            }
        }
        return new BiomeMusicRules(rules);
    }

    @Nullable
    private static Rule parseLine(@Nullable String raw, List<String> problems) {
        String line = raw == null ? "" : raw.trim();
        if (line.isEmpty() || line.startsWith("#")) {
            return null;
        }
        int eq = line.indexOf('=');
        if (eq < 0) {
            problems.add("\"" + line + "\": ohne = weiss ich nicht, welche Musik gemeint ist - uebersprungen.");
            return null;
        }
        String left = line.substring(0, eq).trim();
        String music = line.substring(eq + 1).trim();
        if (!MUSIC.matcher(music).matches()) {
            problems.add("\"" + line + "\": \"" + music + "\" ist kein Musikname (nur Kleinbuchstaben, "
                    + "Ziffern und _ . - /) - uebersprungen.");
            return null;
        }
        Set<String> need = new HashSet<String>();
        Set<String> without = new HashSet<String>();
        if (!left.equals("*")) {
            for (String part : left.split("[,+]")) {
                String token = part.trim().toUpperCase(Locale.ROOT);
                boolean not = token.startsWith("!");
                if (not) {
                    token = token.substring(1).trim();
                }
                if (!TYPE.matcher(token).matches()) {
                    problems.add("\"" + line + "\": \"" + part.trim() + "\" ist kein Biomtyp - uebersprungen.");
                    return null;
                }
                (not ? without : need).add(token);
            }
        }
        return new Rule(Collections.unmodifiableSet(need), Collections.unmodifiableSet(without), music);
    }

    /**
     * Die Musik fuer ein Biom mit diesen Typen.
     *
     * @param types   die Biomtypen, in Grossbuchstaben
     * @param current die Musik, die gerade laeuft (fuer keep), oder null
     * @return der Musikname, oder null, wenn keine Zeile passt
     */
    @Nullable
    public String pick(Collection<String> types, @Nullable String current) {
        for (Rule rule : this.rules) {
            if (!rule.matches(types)) {
                continue;
            }
            if (!KEEP.equals(rule.music)) {
                return rule.music;
            }
            if (current != null) {
                return current;
            }
            // keep, aber es laeuft noch nichts: die naechste passende Zeile.
        }
        return null;
    }

    /** Wie viele Regeln gelten. */
    public int size() {
        return this.rules.size();
    }

    /** Alle Typen, die in den Regeln vorkommen - zum Abgleich mit den bekannten. */
    public Set<String> types() {
        Set<String> all = new HashSet<String>();
        for (Rule rule : this.rules) {
            all.addAll(rule.need);
            all.addAll(rule.without);
        }
        return all;
    }

    /** Der volle Name des Klangs: "snow" wird milifi:music.snow, volle Namen bleiben. */
    public static String location(String music) {
        return music.indexOf(':') >= 0 ? music : "milifi:music." + music;
    }
}
