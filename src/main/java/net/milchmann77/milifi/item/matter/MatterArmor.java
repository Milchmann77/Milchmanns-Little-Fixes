package net.milchmann77.milifi.item.matter;

import java.util.ArrayList;
import java.util.List;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.item.Item;

/**
 * Baut die Materie-Ruestungen und rechnet ihren Schutz hoch.
 *
 * Die Ruestung erbt von der Ruestung aus Roter Materie in ProjectE und
 * verhaelt sich deshalb genau so: keine Abnutzung, Schutz nach Anteilen mit
 * Obergrenze je Treffer, der Helm faengt Stuerze ab. Die Stufen heben nur die
 * Obergrenzen an.
 *
 * WICHTIG: Wie bei den Werkzeugen nur anfassen, wenn ProjectE geladen ist.
 */
public final class MatterArmor {

    /**
     * Obergrenze je Treffer bei Roter Materie und wie viel sie gegenueber der
     * Dunklen Materie drauflegt. Jede Stufe legt diesen Schritt noch einmal
     * drauf - so wie bei den Werkzeugen jede Stufe eine Ladung.
     *
     * Rot    Schritt   Fall (Werte aus ProjectE, Dunkel -> Rot)
     */
    private static final int[][] STEPS = {
        {500, 150},  // Explosionen, jedes Teil:   350 -> 500
        {10, 5},     // Stuerze, nur der Helm:       5 -> 10
        {250, 150},  // sonst Helm und Stiefel:    100 -> 250
        {350, 200},  // sonst Brust und Beine:     150 -> 350
    };

    private MatterArmor() {
    }

    /** Die vier Teile einer Stufe: Helm, Brustpanzer, Beinschutz, Stiefel. */
    public static List<Item> create(MatterTier tier) {
        List<Item> pieces = new ArrayList<Item>(4);
        for (MatterArmorPiece piece : MatterArmorPiece.values()) {
            pieces.add(new ItemMatterArmor(tier, piece));
        }
        return pieces;
    }

    /**
     * Die Obergrenze der Stufe zu der, die ProjectE fuer Rote Materie
     * vorsieht. Einen Fall, den es hier nicht gibt, laesst sie, wie er ist.
     */
    static int raise(int redMax, MatterTier tier) {
        for (int[] step : STEPS) {
            if (step[0] == redMax) {
                return redMax + step[1] * tier.stepsAboveRed();
            }
        }
        return redMax;
    }

    /** Das Bild der getragenen Ruestung: _layer_2 fuer den Beinschutz, sonst _layer_1. */
    static String texture(MatterTier tier, boolean legs) {
        return Milchmann77Constants.MODID + ":textures/models/armor/matter_" + tier.id()
                + "_layer_" + (legs ? 2 : 1) + ".png";
    }
}
