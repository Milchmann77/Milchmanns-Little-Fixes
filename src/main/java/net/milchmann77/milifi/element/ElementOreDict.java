package net.milchmann77.milifi.element;

import java.util.Locale;

/**
 * Liest aus einem OreDict-Namen das Element heraus: "ingotScandium" ist
 * Scandium als Barren, "oreNetherCopper" Kupfer als Erz, "quicksilver"
 * Quecksilber. Fuer Tooltips, Strahlung und die Suche nach dem, was es schon gibt.
 *
 * Nur der genaue Name zaehlt - "blockGlassUranium" oder "dustUraniumDepleted"
 * sind kein Uran.
 */
public final class ElementOreDict {

    /** Vorsilben fuer ein Element in fester Form, die laengeren vor ihren Anfaengen. */
    static final String[] PREFIXES = {
            "crushedPurified", "dustDirty", "dustSmall", "dustTiny", "oreNether", "oreEnd", "plateDense",
            "crushed", "crystal", "cluster", "nugget", "ingot", "block", "plate", "clump", "shard",
            "dust", "gear", "wire", "foil", "stick", "rod", "gem", "ore", "item"};

    /** Blosse Namen, die etwas anderes meinen als das Element: "lead" ist die Leine. */
    static final java.util.Set<String> NOT_ELEMENTS = java.util.Collections.singleton("lead");

    private ElementOreDict() {
    }

    /** Ein Element in einer Form, wie sie ein OreDict-Name nennt. */
    public static final class Match {
        public final Element element;

        /** Die Vorsilbe, "" bei einem blossen Namen wie quicksilver. */
        public final String prefix;

        Match(Element element, String prefix) {
            this.element = element;
            this.prefix = prefix;
        }

        /** Ein Speicherblock - neunmal so viel wie ein Barren. Erze zaehlen nicht dazu. */
        public boolean isStorageBlock() {
            return "block".equals(prefix);
        }

        /** Ein Erz: ore, oreNether, oreEnd. */
        public boolean isOre() {
            return prefix.startsWith("ore");
        }
    }

    /** Das Element hinter dem Namen, sonst null. */
    public static Match parse(String oreName) {
        if (oreName == null || oreName.isEmpty()) {
            return null;
        }
        for (String prefix : PREFIXES) {
            if (oreName.length() > prefix.length() && oreName.startsWith(prefix)
                    && Character.isUpperCase(oreName.charAt(prefix.length()))) {
                Element e = Element.byOreName(oreName.substring(prefix.length()));
                if (e != null) {
                    return new Match(e, prefix);
                }
            }
        }
        // Ganz kleingeschrieben, ohne Vorsilbe: "quicksilver" (Thaumcraft). Nicht aber
        // "lead": so tragen manche Mods die Leine (minecraft:lead) ein - Blei heisst
        // im OreDict nie einfach so.
        if (oreName.equals(oreName.toLowerCase(Locale.ROOT)) && Character.isLetter(oreName.charAt(0))
                && !NOT_ELEMENTS.contains(oreName)) {
            Element e = Element.byOreName(Character.toUpperCase(oreName.charAt(0)) + oreName.substring(1));
            if (e != null) {
                return new Match(e, "");
            }
        }
        return null;
    }

    /**
     * Das Element hinter dem Namen einer Fluessigkeit: hydrogen, liquidhydrogen,
     * liquid_oxygen, helium3, chlorine_gas. Sonst null.
     */
    public static Element fluid(String fluidName) {
        if (fluidName == null) {
            return null;
        }
        String name = fluidName.toLowerCase(Locale.ROOT);
        int colon = name.indexOf(':');
        if (colon >= 0) {
            name = name.substring(colon + 1);
        }
        name = name.replace("_", "").replace("-", "").replace(".", "");
        for (String prefix : new String[] {"liquified", "liquefied", "gaseous", "liquid", "molten", "fluid"}) {
            if (name.startsWith(prefix) && name.length() > prefix.length()) {
                name = name.substring(prefix.length());
                break;
            }
        }
        for (String suffix : new String[] {"fluid", "liquid", "gas"}) {
            if (name.endsWith(suffix) && name.length() > suffix.length()) {
                name = name.substring(0, name.length() - suffix.length());
                break;
            }
        }
        while (!name.isEmpty() && Character.isDigit(name.charAt(name.length() - 1))) {
            name = name.substring(0, name.length() - 1);   // helium3
        }
        if (name.isEmpty()) {
            return null;
        }
        return Element.byOreName(Character.toUpperCase(name.charAt(0)) + name.substring(1));
    }
}
