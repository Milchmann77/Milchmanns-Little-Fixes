package net.milchmann77.milifi.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.LogManager;

import net.milchmann77.milifi.item.matter.MatterTier;
import net.milchmann77.milifi.item.matter.MatterToolType;
import net.minecraft.item.Item;
import net.minecraftforge.fml.common.Loader;

/**
 * Bumerangs aus Materie - die Bumerangs aus Reforged (Holz, Stein, Eisen,
 * Gold, Diamant) weitergefuehrt ueber Dunkle und Rote Materie bis zu den
 * zwoelf Materien aus ProjectEX.
 *
 * Es sind Reforgeds eigene Bumerangs mit staerkerem Werkstoff: Werfen,
 * Zurueckkommen, Treffen, Aufsammeln und der Zauber Zielsucher laufen
 * ueber Reforged (siehe ItemMatterBoomerang). Es gibt sie deshalb nur, wenn
 * Reforged geladen ist - und ProjectE, aus dessen Materie sie gebaut werden.
 *
 * Der Schaden
 *
 * Ein Bumerang aus Reforged trifft beim Wurf mit dem Angriffsschaden seines
 * Werkstoffs plus 5 (EntityBoomerang.getImpactDamage), der Diamantbumerang
 * also mit 3 + 5 = 8. Jeder Materie-Bumerang ist um so viel staerker als
 * der Diamantbumerang, wie das Schwert seiner Materie staerker ist als das
 * Diamantschwert:
 *
 *   Diamantschwert            7  (Faust 1 + Schwert 3 + Diamant 3)
 *   Schwert, Dunkle Materie  13  (Faust 1 + 12 aus ProjectE)   = +85,7 %
 *   Schwert, Rote Materie    17  (Faust 1 + 16 aus ProjectE)
 *   Magenta bis Fading   18-29  (Faust 1 + MatterToolType.SWORD)
 *
 *   Wurfschaden = 8 * Schwert / 7 - fuer Dunkle Materie also 14,86.
 *
 * Gezaehlt wird das ungeladene Schwert. Den Nahkampfschaden leitet Reforged
 * selbst aus dem Werkstoff ab (0,5 + Werkstoffschaden / 2).
 */
public final class MatterBoomerangs {

    /** Angriffsschaden des Diamantschwerts: Faust 1 + Schwert 3 + Diamant 3. */
    static final float DIAMOND_SWORD = 7.0F;

    /** Wurfschaden des Diamantbumerangs aus Reforged: Diamant 3 + 5. */
    static final float DIAMOND_BOOMERANG = 8.0F;

    /** So viel legt Reforged beim Wurf auf den Schaden des Werkstoffs. */
    static final float IMPACT_BONUS = 5.0F;

    /** Der Faustschlag, der zu jedem Waffenschaden dazukommt. */
    static final float FIST = 1.0F;

    /** Schwert aus Dunkler Materie, ungeladen (ProjectE: PEToolBase.DARKSWORD_BASE_ATTACK). */
    static final float DARK_SWORD = 12.0F;

    /** Schwert aus Roter Materie, ungeladen (ProjectE: PEToolBase.REDSWORD_BASE_ATTACK). */
    static final float RED_SWORD = 16.0F;

    /** Eine Stufe: wie ihre Materie in Namen heisst und wie stark ihr Schwert ist. */
    static final class Stage {

        /** dark_matter, red_matter, magenta ... fading */
        final String id;

        /** Angriffsschaden des Schwerts aus dieser Materie, Faust eingerechnet. */
        final float sword;

        Stage(String id, float sword) {
            this.id = id;
            this.sword = sword;
        }

        /** Wurfschaden - um so viel ueber dem Diamantbumerang wie das Schwert ueber dem Diamantschwert. */
        float impactDamage() {
            return DIAMOND_BOOMERANG * this.sword / DIAMOND_SWORD;
        }

        /** Der Schaden, den der Werkstoff tragen muss, damit Reforged beim Wurf auf impactDamage kommt. */
        float materialDamage() {
            return impactDamage() - IMPACT_BONUS;
        }
    }

    /** Alle Stufen in der Reihenfolge der Rezepte - jede baut auf der vorigen auf. */
    static final List<Stage> STAGES = stages();

    private static List<Item> items;

    private MatterBoomerangs() {
    }

    private static List<Stage> stages() {
        List<Stage> stages = new ArrayList<Stage>();
        stages.add(new Stage("dark_matter", FIST + DARK_SWORD));
        stages.add(new Stage("red_matter", FIST + RED_SWORD));
        for (MatterTier tier : MatterTier.values()) {
            stages.add(new Stage(tier.id(), FIST + MatterToolType.SWORD.damage(tier)));
        }
        return Collections.unmodifiableList(stages);
    }

    /**
     * Die Bumerangs, Stufe fuer Stufe - leer, wenn Reforged oder ProjectE
     * fehlt. Angelegt werden sie beim ersten Aufruf, und der kommt beim
     * Registrieren der Items (MilifiItems).
     */
    public static List<Item> all() {
        if (items == null) {
            items = build();
        }
        return items;
    }

    private static List<Item> build() {
        if (!Loader.isModLoaded("reforged") || !Loader.isModLoaded("projecte")) {
            LogManager.getLogger("milifi").info(
                    "Reforged oder ProjectE fehlt - die Materie-Bumerangs werden nicht registriert.");
            return Collections.emptyList();
        }
        // Erst hier wird ItemMatterBoomerang geladen und mit ihm Reforged.
        // Ohne Reforged darf das nie geschehen: es fehlte die Oberklasse.
        return Collections.unmodifiableList(ItemMatterBoomerang.createAll());
    }

    /** EMC fuer die Bumerangs, wie fuer die Materie-Werkzeuge - siehe BoomerangEmc. */
    public static void registerEmc() {
        if (!all().isEmpty()) {
            BoomerangEmc.register();
        }
    }
}
