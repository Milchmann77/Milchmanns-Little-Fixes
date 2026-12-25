package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Ortsnamen auf der Karte (OpenStreetCraft in JourneyMap) ohne Fragezeichen, seit 25.12.2026.
 * <p>
 * Der Kartenserver von Terra++ (cloud.daporkchop.net), von dem OpenStreetCraft seine Orte und Strassen hat, liefert nur
 * Latin-1: Jeder Buchstabe, den es dort nicht gibt - Arabisch, Tifinagh, Chinesisch, Kyrillisch, aber auch das polnische
 * L mit Strich -, steht schon in den Daten als "?". Daran aendert keine Schriftart etwas. OpenStreetMap kennt die
 * meisten Orte aber in mehreren Sprachen; OpenStreetCraft nimmt davon nur die eigene, Englisch, int_name und Deutsch.
 * <p>
 * milifi sieht sich den Namen an, den OpenStreetCraft gewaehlt hat (Haken: core/PlaceNameTransformer). Stehen
 * Fragezeichen darin:
 * <ol>
 * <li>Woerter, von denen gar kein Buchstabe uebrig ist, fallen weg ("Tafraouten ????????" wird "Tafraouten").</li>
 * <li>Ist dann nichts uebrig oder ein Wort beschaedigt ("Zdu?ska Wola"), gilt der erste heile Name aus einer anderen
 * Angabe: Umschriften in lateinische Buchstaben, dann andere Sprachen, dann official_name und alt_name.</li>
 * <li>Gibt es keinen, bleibt das Beschaedigte stehen, solange es noch lesbar ist; sonst hat der Ort keinen Namen.</li>
 * </ol>
 */
public final class PlaceNames {

    /** name:de, name:ja-Latn, name:zh_pinyin - aber nicht name:etymology, name:prefix oder name:1938-1945. */
    private static final Pattern LANGUAGE = Pattern.compile("name:(?!ipa$)[a-z]{2,3}(?:[-_][A-Za-z0-9]+)*");
    /** Umschriften in lateinische Buchstaben. */
    private static final Pattern LATIN = Pattern.compile("name:.*[-_](?:Latn|latn|rm|pinyin|romanized)(?:[-_].*)?");
    /** Sprachen mit lateinischer Schrift, die gern den oertlichen Namen uebernehmen; der Rest in der Reihenfolge der Daten. */
    private static final String[] LANGUAGES = {"fr", "es", "pt", "it", "nl", "no", "nb", "da", "sv", "fi", "pl", "cs",
            "sk", "hr", "sl", "hu", "ro", "tr", "vi", "id"};
    private static final String[] OTHERS = {"official_name", "alt_name", "loc_name", "short_name", "old_name"};

    private PlaceNames() {
    }

    /**
     * Aus OsmDaten.besterName, vor jedem return.
     *
     * @param name der gewaehlte Name
     * @param tags die Angaben des Orts in OpenStreetMap
     */
    @Nullable
    public static String clean(@Nullable String name, @Nullable JsonObject tags) {
        if (name == null || !damaged(name)) {
            return name;
        }
        String rest = readable(name);
        if (rest != null && !damaged(rest)) {
            return rest;
        }
        String other = tags == null ? null : other(tags);
        return other != null ? other : rest;
    }

    /** Fragezeichen oder das Ersatzzeichen fuer Unlesbares. */
    static boolean damaged(String text) {
        return text.indexOf('?') >= 0 || text.indexOf('\uFFFD') >= 0;
    }

    /** Ohne die Woerter, die nur noch aus Fragezeichen bestehen; {@code null}, wenn nichts Lesbares uebrig bleibt. */
    @Nullable
    static String readable(String name) {
        List<String> words = new ArrayList<String>();
        for (String word : name.trim().split("\\s+")) {
            if (letters(word) > 0 || !damaged(word)) {
                words.add(word);
            }
        }
        // was zwischen zwei Namen stand (Schraegstrich, Bindestrich, Punkt), steht jetzt am Rand oder doppelt
        for (int i = words.size() - 1; i >= 0; i--) {
            if (!anything(words.get(i)) && (i == 0 || i == words.size() - 1 || !anything(words.get(i - 1)))) {
                words.remove(i);
            }
        }
        while (!words.isEmpty() && !anything(words.get(0))) {
            words.remove(0);
        }
        String rest = String.join(" ", words);
        if (rest.length() > 2 && rest.charAt(0) == '(' && rest.indexOf(')') == rest.length() - 1) {
            rest = rest.substring(1, rest.length() - 1); // der Name in Klammern ist jetzt der einzige
        }
        int letters = letters(rest);
        int lost = 0;
        for (int i = 0; i < rest.length(); i++) {
            if (rest.charAt(i) == '?' || rest.charAt(i) == '\uFFFD') {
                lost++;
            }
        }
        return letters > lost ? rest : null;
    }

    private static int letters(String text) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    private static boolean anything(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (Character.isLetterOrDigit(word.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** Der erste heile Name aus den anderen Angaben. */
    @Nullable
    private static String other(JsonObject tags) {
        for (Map.Entry<String, JsonElement> tag : tags.entrySet()) {
            if (LATIN.matcher(tag.getKey()).matches()) {
                String name = usable(tag.getValue());
                if (name != null) {
                    return name;
                }
            }
        }
        for (String language : LANGUAGES) {
            String name = usable(tags.get("name:" + language));
            if (name != null) {
                return name;
            }
        }
        for (Map.Entry<String, JsonElement> tag : tags.entrySet()) {
            if (LANGUAGE.matcher(tag.getKey()).matches()) {
                String name = usable(tag.getValue());
                if (name != null) {
                    return name;
                }
            }
        }
        for (String key : OTHERS) {
            String name = usable(tags.get(key));
            if (name != null) {
                return name;
            }
        }
        return null;
    }

    /** Der Text, wenn er heil ist und Buchstaben hat; bei mehreren Namen (mit Strichpunkt getrennt) der erste. */
    @Nullable
    private static String usable(@Nullable JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        String text = value.getAsString();
        int end = text.indexOf(';');
        text = (end < 0 ? text : text.substring(0, end)).trim();
        return damaged(text) || letters(text) == 0 ? null : text;
    }
}
