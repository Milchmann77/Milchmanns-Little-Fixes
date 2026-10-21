package net.milchmann77.milifi.item.matter;

/**
 * Die Materiestufen nach der Roten Materie, in der Reihenfolge von ProjectEX.
 *
 * Die Metadaten von projectex:matter sind genau diese Reihenfolge (ordinal),
 * siehe EnumMatter in ProjectEX. Die Farben sind die haeufigste Farbe der
 * jeweiligen Materie-Textur von ProjectEX, damit Griff und Kopf der Werkzeuge
 * zu den Materie-Items im Inventar passen.
 *
 * Die Werkzeuge erben von denen der Roten Materie aus ProjectE. Jede Stufe
 * legt eine Ladung, ein Achtel Abbautempo und einen Punkt Schaden auf die
 * Rote Materie drauf: Magenta eins, Pink zwei und so weiter bis Fading mit
 * zwoelf. Die Ruestung legt je Stufe beim Schutz den Schritt von Dunkler zu
 * Roter Materie drauf, siehe MatterArmor.
 */
public enum MatterTier {

    MAGENTA("magenta", 0xBA00A4),
    PINK("pink", 0xEA66BB),
    PURPLE("purple", 0x7F00BA),
    VIOLET("violet", 0x5A00BA),
    BLUE("blue", 0x0070BA),
    CYAN("cyan", 0x00C6C6),
    GREEN("green", 0x17EE00),
    LIME("lime", 0xC6EE00),
    YELLOW("yellow", 0xFFE200),
    ORANGE("orange", 0xFF8000),
    WHITE("white", 0xFFFFFF),
    FADING("fading", 0x4D4D4D);

    /** Rote Materie aus ProjectE - der Griff der ersten Stufe. */
    public static final int RED_MATTER_COLOR = 0x9A0707;

    private final String id;
    private final int color;

    MatterTier(String id, int color) {
        this.id = id;
        this.color = color;
    }

    /** Kleingeschrieben wie bei ProjectEX, Teil der Registry-Namen. */
    public String id() {
        return this.id;
    }

    /** Farbe des Werkzeugkopfs. */
    public int color() {
        return this.color;
    }

    /** Farbe des Griffs - die der vorigen Materie, so wie im Rezept. */
    public int handleColor() {
        MatterTier before = previous();
        return before == null ? RED_MATTER_COLOR : before.color;
    }

    /** Die Stufe davor, oder null bei Magenta (davor kommt Rote Materie aus ProjectE). */
    public MatterTier previous() {
        return ordinal() == 0 ? null : values()[ordinal() - 1];
    }

    /** Abstand zur Roten Materie in Stufen: 1 bei Magenta, 12 bei Fading. */
    public int stepsAboveRed() {
        return 1 + ordinal();
    }

    /** Abbautempo im Verhaeltnis zur Roten Materie: je Stufe ein Achtel mehr. */
    public float speedFactor() {
        return 1.0F + 0.125F * stepsAboveRed();
    }
}
