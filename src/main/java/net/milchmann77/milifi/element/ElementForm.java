package net.milchmann77.milifi.element;

/**
 * In welcher Form milifi ein Element anbietet. Die Vorsilbe ist die im OreDict:
 * ingot + Scandium = ingotScandium.
 */
public enum ElementForm {
    ORE("ore"),
    INGOT("ingot"),
    DUST("dust"),
    BLOCK("block");

    /** Vorsilbe im OreDict, zugleich Teil der Registry-Namen und Sprachschluessel. */
    public final String prefix;

    ElementForm(String prefix) {
        this.prefix = prefix;
    }

    /** Gibt es das Element in dieser Form? */
    public boolean has(Element e) {
        switch (this) {
            case ORE:
                return e.hasOre();
            case INGOT:
                return e.hasIngot();
            case DUST:
                return e.hasDust();
            default:
                return e.hasBlock();
        }
    }
}
