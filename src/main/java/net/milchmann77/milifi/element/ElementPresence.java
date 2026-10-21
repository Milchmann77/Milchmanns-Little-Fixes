package net.milchmann77.milifi.element;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Was gibt es im Modpack schon? Ein Element gilt als vorhanden, sobald irgendeine
 * Mod etwas davon ins OreDict eingetragen hat (Barren, Staub, Erz, Block, Nugget,
 * Kristall ...), auch unter anderer Schreibweise (Aluminium, Caesium, Wolfram).
 * Gase und Fluessigkeiten auch, wenn es eine Fluessigkeit des Namens gibt
 * (hydrogen, liquidoxygen, helium3).
 *
 * Feste Elemente zaehlen nur mit Gegenstaenden: eine geschmolzene Fluessigkeit
 * allein (wie sie Tinkers' Construct fuer viele Metalle anlegt) macht noch keinen
 * Barren.
 */
public final class ElementPresence {

    private ElementPresence() {
    }

    /**
     * Die vorhandenen Elemente, jeweils mit dem Fund, an dem es zu erkennen war.
     *
     * @param oreNames      OreDict-Namen, unter denen etwas eingetragen ist
     * @param fluidNames    Namen der angemeldeten Fluessigkeiten
     * @param forcePresent  laut Config immer vorhanden
     * @param forceMissing  laut Config immer hinzufuegen
     */
    public static Map<Element, String> detect(Collection<String> oreNames, Collection<String> fluidNames,
                                              Set<Element> forcePresent, Set<Element> forceMissing) {
        Map<Element, String> present = new EnumMap<Element, String>(Element.class);
        for (String name : oreNames) {
            ElementOreDict.Match match = ElementOreDict.parse(name);
            if (match != null && !present.containsKey(match.element)) {
                present.put(match.element, name);
            }
        }
        for (String fluid : fluidNames) {
            Element e = ElementOreDict.fluid(fluid);
            if (e != null && e.isFluid() && !present.containsKey(e)) {
                present.put(e, "Fluessigkeit " + fluid);
            }
        }
        for (Element e : forcePresent) {
            present.put(e, "Config");
        }
        for (Element e : forceMissing) {
            present.remove(e);
        }
        for (Element e : Element.values()) {
            if (!e.addable()) {
                present.put(e, "Minecraft");
            }
        }
        return present;
    }
}
