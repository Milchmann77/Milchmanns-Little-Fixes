package net.milchmann77.milifi.item.matter;

/**
 * Die neun Werkzeuge einer Materiestufe, mit den Werten ihres Vorbilds aus
 * Roter Materie in ProjectE.
 *
 * Ladungen: so viele hat das rote Werkzeug; jede Materiestufe legt eine
 * drauf. Bei ProjectE ist die Ladung zugleich die Reichweite - eine Ladung
 * mehr heisst beim Abbauen einen Block mehr nach jeder Seite.
 *
 * Schaden: so viel steht beim roten Werkzeug im Tooltip, ohne Ladung. Null
 * heisst, ProjectE setzt hier gar keinen eigenen Wert (Hacke, Schere).
 */
public enum MatterToolType {

    //            Id              Ladungen  Schaden
    PICKAXE      ("pickaxe",       3,        8),
    SHOVEL       ("shovel",        3,        6),
    AXE          ("axe",           3,        9),
    HOE          ("hoe",           3,        0),
    SWORD        ("sword",         3,       16),
    SHEARS       ("shears",        3,        0),
    HAMMER       ("hammer",        3,       13),
    KATAR        ("katar",         4,       23),
    MORNING_STAR ("morning_star",  4,       20);

    private final String id;
    private final int redCharges;
    private final int redDamage;

    MatterToolType(String id, int redCharges, int redDamage) {
        this.id = id;
        this.redCharges = redCharges;
        this.redDamage = redDamage;
    }

    /** Kleingeschrieben, Teil der Registry-Namen und der Modellnamen. */
    public String id() {
        return this.id;
    }

    /** Hoechste Ladung auf dieser Stufe. */
    public int charges(MatterTier tier) {
        return this.redCharges + tier.stepsAboveRed();
    }

    /**
     * Grundschaden auf dieser Stufe, ohne Ladung. Wo ProjectE keinen eigenen
     * Wert setzt (Hacke, Schere), setzen wir auch keinen.
     */
    public float damage(MatterTier tier) {
        return this.redDamage == 0 ? 0.0F : this.redDamage + tier.stepsAboveRed();
    }
}
