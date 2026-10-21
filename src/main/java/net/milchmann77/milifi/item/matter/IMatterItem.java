package net.milchmann77.milifi.item.matter;

/**
 * Alles aus den Materien von ProjectEX, Werkzeug wie Ruestung.
 *
 * Werkzeuge und Ruestung erben von verschiedenen Klassen aus ProjectE. Was
 * fuer alle gleich laeuft - Farbe und Modell -, fragt deshalb dieses
 * Interface statt der Klasse.
 */
public interface IMatterItem {

    /** Die Materiestufe, aus der das Teil gemacht ist. */
    MatterTier getTier();

    /**
     * Das gemeinsame Modell aller Stufen, z.B. matter_pickaxe oder
     * matter_helmet. Die Farbe kommt erst beim Zeichnen dazu.
     */
    String getModelName();
}
