package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Was als Toilette gilt - und was davon nur die Blase nimmt.
 *
 * Es gibt zwei Listen. Eine fuer richtige Toiletten, an denen beides erledigt
 * wird, und eine fuer Urinale, an denen nur die Blase geleert wird. Passt ein
 * Block auf beide, gewinnt das Urinal: wer etwas ausdruecklich als Urinal
 * eintraegt, meint genau das.
 *
 * Dazu kommt als Osterei eine dritte Liste: Waschbecken. Die gehen wie ein
 * Urinal, bringen aber den versteckten Fortschritt "Waschbeckenpisser" (siehe
 * NeedsHandler). Sie stechen beide anderen Listen aus, und beim blossen
 * Hinsehen erscheint keine Anzeige - das Osterei soll man selbst finden.
 *
 * Jeder Eintrag muss den Block genau benennen, siehe MatchSpec:
 *
 *   props:blockprops{BlockType:320}   Block plus ein Feld in den Blockdaten
 *   modid:block:3                     Block mit dieser Metadatennummer
 *   modid:block                       jeder Zustand dieses Blocks
 *
 * Eine Suche nach Wortstuecken im Namen gibt es absichtlich nicht mehr: Mods
 * benennen ihre Deko frei, und "cocricot:toilet" ist eine reine Zierde ohne
 * Becken. Ein Eintrag ohne Doppelpunkt wird deshalb abgelehnt.
 * "/harndrang block" zeigt Namen und Daten des Blocks im Visier.
 */
public final class ToiletRegistry {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Was an dieser Stelle erledigt werden kann. */
    public enum Kind {
        /** Keine Toilette. */
        NONE,
        /** Nur die Blase - ein Urinal. */
        URINE_ONLY,
        /** Blase und Darm. */
        BOTH,
        /** Ein Waschbecken: geht wie ein Urinal, ist aber keines. */
        SINK;

        /** Ob hier nur die Blase geleert wird, im Stehen. */
        public boolean urineOnly() {
            return this == URINE_ONLY || this == SINK;
        }
    }

    private static final Rules TOILETS = new Rules("Toiletten");
    private static final Rules URINALS = new Rules("Urinale");
    private static final Rules SINKS = new Rules("Waschbecken");

    private static boolean loaded;

    private ToiletRegistry() {
    }

    /**
     * Sorgt dafuer, dass die Listen da sind.
     *
     * Der Server ruft reload() beim Start. Der Client hat diesen Moment nicht,
     * braucht die Liste aber fuer die Anzeige - deshalb laedt er beim ersten
     * Blick auf einen Block selbst nach.
     */
    public static void ensureLoaded() {
        if (!loaded) {
            reload();
        }
    }

    public static void reload() {
        loaded = true;
        TOILETS.load(Milchmann77ConfigHandler.bladderToilets);
        URINALS.load(Milchmann77ConfigHandler.bladderUrinals);
        SINKS.load(Milchmann77ConfigHandler.bladderSinks);
    }

    /** Was hier geht. Nie null. */
    public static Kind kindOf(World world, BlockPos pos) {
        ensureLoaded();

        // Die engste Aussage zuerst: Waschbecken, dann Urinal, dann Toilette.
        if (SINKS.matches(world, pos)) {
            return Kind.SINK;
        }
        if (URINALS.matches(world, pos)) {
            return Kind.URINE_ONLY;
        }
        if (TOILETS.matches(world, pos)) {
            return Kind.BOTH;
        }
        return Kind.NONE;
    }

    /**
     * Ob beim Hinsehen die Anzeige erscheinen soll. Waschbecken absichtlich
     * nicht: sonst verraet sich das Osterei schon, bevor jemand es probiert.
     */
    public static boolean isToilet(World world, BlockPos pos) {
        Kind kind = kindOf(world, pos);
        return kind != Kind.NONE && kind != Kind.SINK;
    }

    public static int toiletCount() {
        return TOILETS.size();
    }

    public static int urinalCount() {
        return URINALS.size();
    }

    public static int sinkCount() {
        return SINKS.size();
    }

    // ------------------------------------------------------------------

    private static final class Rules {

        private final String label;
        private final List<MatchSpec> specs = new ArrayList<MatchSpec>();

        Rules(String label) {
            this.label = label;
        }

        void load(String[] lines) {
            this.specs.clear();

            if (lines != null) {
                for (String line : lines) {
                    if (line == null || line.trim().isEmpty() || line.trim().startsWith("#")) {
                        continue;
                    }
                    String entry = line.trim();
                    if (entry.indexOf(':') < 0) {
                        LOG.warn("Notdurft: {}-Eintrag \"{}\" hat keinen Doppelpunkt. "
                                + "Seit 26w38 muss jeder Eintrag den Block genau benennen, "
                                + "z.B. props:blockprops{BlockType:320} - uebersprungen.",
                                this.label, entry);
                        continue;
                    }
                    MatchSpec spec = MatchSpec.parse(entry);
                    if (spec == null) {
                        LOG.warn("Notdurft: {}-Eintrag \"{}\" nicht lesbar - uebersprungen.",
                                this.label, entry);
                        continue;
                    }
                    this.specs.add(spec);
                }
            }

            // Die genauesten Regeln zuerst pruefen, dann sind seltene
            // Sonderfaelle nicht von einer allgemeineren Regel verdeckt.
            Collections.sort(this.specs, new Comparator<MatchSpec>() {
                @Override
                public int compare(MatchSpec a, MatchSpec b) {
                    return b.specificity() - a.specificity();
                }
            });

            LOG.info("Notdurft: {} - {} Eintraege.", this.label, this.specs.size());
        }

        boolean matches(World world, BlockPos pos) {
            for (MatchSpec spec : this.specs) {
                if (spec.matches(world, pos)) {
                    return true;
                }
            }
            return false;
        }

        int size() {
            return this.specs.size();
        }
    }
}
