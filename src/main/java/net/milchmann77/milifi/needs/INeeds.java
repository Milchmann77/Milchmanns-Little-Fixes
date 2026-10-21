package net.milchmann77.milifi.needs;

import javax.annotation.Nullable;

import net.minecraft.util.math.BlockPos;

/**
 * Die Notdurft eines Spielers: Blase und Darm, beide in Millibucket.
 *
 * Neben den beiden Staenden gibt es je einen Vorrat. Gegessen und getrunken
 * wird in den Vorrat, und von dort sickert es langsam in den eigentlichen
 * Stand nach - das ist die Verdauung. Ohne diesen Umweg wuerde eine einzige
 * grosse Mahlzeit den Darm sofort ueber die Grenze druecken.
 *
 * Die Obergrenzen stehen in der Config, nicht hier - so wirkt eine Aenderung
 * sofort und nicht erst beim naechsten Weltstart.
 */
public interface INeeds {

    // ---------------- Blase ----------------

    int getUrine();

    void setUrine(int milliBuckets);

    int addUrine(int milliBuckets);

    // ---------------- Darm ----------------

    int getFeces();

    void setFeces(int milliBuckets);

    int addFeces(int milliBuckets);

    // ---------------- Vorrat, noch nicht verdaut ----------------

    int getPendingUrine();

    void addPendingUrine(int milliBuckets);

    int getPendingFeces();

    void addPendingFeces(int milliBuckets);

    /**
     * Laesst Verdautes nachruecken.
     *
     * Das Tempo hat zwei Teile: ein Grundtempo und einen Anteil dessen, was
     * noch unterwegs ist. Wer mehrere Mahlzeiten hintereinander hatte, verdaut
     * dadurch schneller, und je leerer der Vorrat wird, desto ruhiger geht es
     * zu.
     *
     * @param perTick      Grundtempo in mB pro Tick, meist ein Bruchteil
     * @param sharePerTick zusaetzlich dieser Anteil des Vorrats pro Tick
     * @param ticks        wie viele Ticks seit dem letzten Aufruf vergangen sind
     */
    void digest(double perTick, double sharePerTick, int ticks);

    // ---------------- Laufendes Geschaeft ----------------

    /** Die Toilette oder das Urinal, an dem gerade etwas laeuft. Sonst null. */
    @Nullable
    BlockPos getActivePos();

    boolean isActiveUrinal();

    void setActive(@Nullable BlockPos pos, boolean urinal);

    // ---------------- Fluechtiges ----------------

    /**
     * Ob die Warnung fuer die aktuelle Fuellung schon herausgegangen ist.
     * Wird nicht gespeichert - nach dem Einloggen warnt es eben noch einmal.
     */
    boolean isWarned(boolean bowel);

    void setWarned(boolean bowel, boolean warned);

    /**
     * Welches Geraeusch gerade zu hoeren ist, siehe NeedsSync.SOUND_NONE,
     * SOUND_PEE und SOUND_POOP. Wird nicht gespeichert.
     */
    int getSound();

    void setSound(int sound);

    /** Was zuletzt zum Client geschickt wurde, damit nur Aenderungen gehen. */
    boolean needsSync(int urine, int feces, int pendingUrine, int pendingFeces, boolean busy);

    void markSynced(int urine, int feces, int pendingUrine, int pendingFeces, boolean busy);
}
