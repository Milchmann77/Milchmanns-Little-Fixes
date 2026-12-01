package net.milchmann77.milifi.chest;

/**
 * Die Truhen mit Strahlenschutz, nach dem Vorbild der Iron-Chests-Mod: groesser
 * als eine Holztruhe, aus Metall - und was darin liegt, strahlt nicht nach
 * aussen (util/IRadiationShielded).
 *
 *   Blei     54 Plaetze (9 x 6, wie die Eisentruhe), aus 8 Bleibarren um eine Holztruhe
 *   Wolfram  108 Plaetze (12 x 9, wie die Obsidiantruhe), aus 8 Wolframbarren um eine
 *            Bleitruhe - und explosionsfest
 *
 * Das Fenster ist so breit, wie die Truhe Spalten hat; ab 9 Reihen fehlt der
 * Titel, sonst passt es auf kleine Bildschirme nicht mehr (wie bei Iron Chests).
 */
public enum ChestType {

    LEAD("lead_chest", 9, 6, 5.0F, 30.0F, 1),
    TUNGSTEN("tungsten_chest", 12, 9, 25.0F, 6000.0F, 2);

    /** Name im Register und in den Texturen. */
    public final String id;
    public final int columns;
    public final int rows;
    public final float hardness;
    public final float resistance;
    /** Spitzhacke ab dieser Stufe (1 Stein, 2 Eisen). */
    public final int harvestLevel;

    ChestType(String id, int columns, int rows, float hardness, float resistance, int harvestLevel) {
        this.id = id;
        this.columns = columns;
        this.rows = rows;
        this.hardness = hardness;
        this.resistance = resistance;
        this.harvestLevel = harvestLevel;
    }

    public int size() {
        return columns * rows;
    }

    /** Mit Titel im Fenster - bis 6 Reihen. */
    public boolean titled() {
        return rows <= 6;
    }

    public int guiWidth() {
        return Math.max(columns, 9) * 18 + 14;
    }

    public int guiHeight() {
        return inventoryTop() + 58 + 18 + (titled() ? 7 : 6);
    }

    public int chestLeft() {
        return (guiWidth() - columns * 18) / 2 + 1;
    }

    public int chestTop() {
        return titled() ? 18 : 8;
    }

    /** Das Spielerinventar: wie bei Minecrafts grosser Truhe 13 Pixel unter der Truhe, ohne Titel 4. */
    public int inventoryTop() {
        return chestTop() + rows * 18 + (titled() ? 13 : 4);
    }

    public int inventoryLeft() {
        return (guiWidth() - 9 * 18) / 2 + 1;
    }
}
