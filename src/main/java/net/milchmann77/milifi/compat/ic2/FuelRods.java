package net.milchmann77.milifi.compat.ic2;

import static net.milchmann77.milifi.element.Element.ACTINIUM;
import static net.milchmann77.milifi.element.Element.AMERICIUM;
import static net.milchmann77.milifi.element.Element.ASTATINE;
import static net.milchmann77.milifi.element.Element.BERKELIUM;
import static net.milchmann77.milifi.element.Element.BOHRIUM;
import static net.milchmann77.milifi.element.Element.CALIFORNIUM;
import static net.milchmann77.milifi.element.Element.COPERNICIUM;
import static net.milchmann77.milifi.element.Element.CURIUM;
import static net.milchmann77.milifi.element.Element.DARMSTADTIUM;
import static net.milchmann77.milifi.element.Element.DUBNIUM;
import static net.milchmann77.milifi.element.Element.EINSTEINIUM;
import static net.milchmann77.milifi.element.Element.FERMIUM;
import static net.milchmann77.milifi.element.Element.FLEROVIUM;
import static net.milchmann77.milifi.element.Element.FRANCIUM;
import static net.milchmann77.milifi.element.Element.HASSIUM;
import static net.milchmann77.milifi.element.Element.LAWRENCIUM;
import static net.milchmann77.milifi.element.Element.LIVERMORIUM;
import static net.milchmann77.milifi.element.Element.MEITNERIUM;
import static net.milchmann77.milifi.element.Element.MENDELEVIUM;
import static net.milchmann77.milifi.element.Element.MOSCOVIUM;
import static net.milchmann77.milifi.element.Element.NEPTUNIUM;
import static net.milchmann77.milifi.element.Element.NIHONIUM;
import static net.milchmann77.milifi.element.Element.NOBELIUM;
import static net.milchmann77.milifi.element.Element.OGANESSON;
import static net.milchmann77.milifi.element.Element.UNUNENNIUM;
import static net.milchmann77.milifi.element.Element.PLUTONIUM;
import static net.milchmann77.milifi.element.Element.POLONIUM;
import static net.milchmann77.milifi.element.Element.PROMETHIUM;
import static net.milchmann77.milifi.element.Element.PROTACTINIUM;
import static net.milchmann77.milifi.element.Element.RADIUM;
import static net.milchmann77.milifi.element.Element.RADON;
import static net.milchmann77.milifi.element.Element.ROENTGENIUM;
import static net.milchmann77.milifi.element.Element.RUTHENIUM;
import static net.milchmann77.milifi.element.Element.RUTHERFORDIUM;
import static net.milchmann77.milifi.element.Element.SAMARIUM;
import static net.milchmann77.milifi.element.Element.SEABORGIUM;
import static net.milchmann77.milifi.element.Element.TECHNETIUM;
import static net.milchmann77.milifi.element.Element.TENNESSINE;
import static net.milchmann77.milifi.element.Element.THORIUM;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.milchmann77.milifi.element.Element;

/**
 * Die Brennstaebe der radioaktiven Elemente fuer den Reaktor von IC2 - die
 * Werte, fest im Code.
 *
 * Richtwert ist der Uranstab von IC2: 20 000 Reaktortakte (ItemReactorUranium,
 * ein Takt = eine Sekunde) und ein Puls = 5 EU/t, mal "nuclear" in der ic2.ini
 * (im Modpack 102,4, also 512 EU/t). Als Isotop des Urans zaehlt U-238; bei
 * allen Elementen das langlebigste Isotop, wie bei der Strahlung
 * (Element.Radiation).
 *
 * Energie: Ein Stab gibt ueber seine Haltbarkeit genau die Energie ab, die beim
 * Zerfall seines Materials frei wird - Zerfallsenergie je Atom (Q) mal Atome je
 * Masse (1 / A), wieder im Verhaeltnis zu Uran:
 *     Gesamtenergie = Uranstab * (Q / Q(U-238)) * (238 / A)
 *
 * Haltbarkeit: mindestens so lange wie der Uranstab, damit jeder Stab im
 * Reaktor zu gebrauchen ist - sonst braennten die meisten in einer Sekunde ab,
 * mit mehr Energie und Hitze, als sich abnehmen laesst. Zerfaellt ein Element
 * langsamer als U-238, haelt der Stab im Verhaeltnis der Halbwertszeiten
 * laenger (nur Thorium). Und keiner gibt mehr als MAX_OUTPUT je Puls ab - wer
 * mehr Energie hat, brennt entsprechend laenger:
 *     Haltbarkeit = max(20 000, 20 000 * T / T(U-238), Gesamtenergie / 3,2)
 *     Leistung (output, je Puls, Uran = 1) = Gesamtenergie / Haltbarkeit
 * Fast alle liegen so beim 0,03- bis 2,3-Fachen des Uranstabs. Nur die vier
 * Spaltungsstaebe (Lawrencium, Rutherfordium, Dubnium, Darmstadtium, je rund 40
 * Uranstaebe Energie) stossen an die Grenze und brennen 65 bis 73 Stunden.
 *
 * Hitze waechst mit der Energie: ein Stab macht die Hitze eines Uranstabs mal
 * output.
 *
 * Q ist die Energie des Zerfalls, nach den Zerfallsarten gewichtet
 * (Q-Werte nach AME2020, Halbwertszeiten nach NUBASE2020): Alpha um 4 bis 12
 * MeV, Spontanspaltung rund 200 MeV, Beta und Elektroneneinfang (EC) oft
 * nur Zehntel davon. Bei den superschweren Elementen sind die Halbwertszeiten
 * erst an wenigen Atomen gemessen und koennen sich noch aendern.
 *
 * product: was beim Wiederaufbereiten in der Thermal Centrifuge neu entsteht
 * (ein Kleines Haeufchen) - Neutroneneinfang mit anschliessendem Beta-Zerfall
 * macht aus dem Element meist das naechste. Ausnahmen, damit jedes kuenstliche
 * Element eine Quelle hat: Thorium liefert Technetium (Spaltprodukt des
 * erbrueteten U-233), Protactinium Neptunium (U-233 faengt weitere Neutronen
 * bis U-237, das zu Np-237 zerfaellt), Neptunium Promethium (Spaltprodukt).
 * Technetium und Promethium folgen wieder der Regel: Technetium liefert
 * Ruthenium (Tc-97 faengt ein Neutron, Tc-98 zerfaellt zu Ru-98), Promethium
 * Samarium (Pm-147, das Promethium aus dem Reaktor, zerfaellt zu Sm-147).
 * Oganesson, das letzte bekannte Element, erbruetet das noch unbekannte
 * Element 119 (Element.UNUNENNIUM) - und gibt wie alle anderen sein Oganesson
 * zurueck. Fuer Element 119 selbst gibt es (noch) keinen Stab.
 *
 * Uran hat schon den Stab von IC2 und kommt hier nicht vor.
 */
public final class FuelRods {

    /** Takte des Uranstabs von IC2 (ItemReactorUranium). */
    public static final int URANIUM_DURABILITY = 20000;

    /** EU/t je Puls bei IC2, vor dem Faktor "nuclear" aus der ic2.ini. */
    public static final float EU_PER_PULSE = 5.0F;

    /**
     * Hoechstens so viel Leistung je Puls (Uran = 1): Mit vier Reflektoren sind
     * das im Modpack 5 Pulse * 3,2 * 512 = 8 192 EU/t - so viel, wie der Reaktor
     * ueber IC2s Energienetz abgibt - und 15 * 4 * 3,2 = 192 Hitze/s, die sich
     * kuehlen lassen.
     */
    public static final double MAX_OUTPUT = 3.2;

    /** Richtwert U-238: Massenzahl, Halbwertszeit (s), Zerfallsenergie (MeV). */
    static final int URANIUM_ISOTOPE = 238;
    static final double URANIUM_HALF_LIFE = years(4.468e9);
    static final double URANIUM_DECAY_ENERGY = 4.270;

    private static final double YEAR = 365.2422 * 86400.0;

    /** Ein Brennstab. */
    public static final class Rod {
        public final Element element;
        /** Massenzahl des langlebigsten Isotops. */
        public final int isotope;
        /** Halbwertszeit in Sekunden. */
        public final double halfLife;
        /** Energie je Zerfall in MeV, nach Zerfallsarten gewichtet. */
        public final double decayEnergy;
        /** Zerfallsart(en), nur zur Anzeige. */
        public final String decay;
        /** Reaktortakte, bis der Stab aufgebraucht ist. */
        public final int durability;
        /** Leistung je Puls, der Uranstab hat 1 - zugleich der Faktor fuer die Hitze. */
        public final float output;
        /** Was beim Wiederaufbereiten neu entsteht, null: nichts. */
        public final Element product;

        Rod(Element element, int isotope, double halfLife, double decayEnergy, String decay, int durability,
            float output, Element product) {
            this.element = element;
            this.isotope = isotope;
            this.halfLife = halfLife;
            this.decayEnergy = decayEnergy;
            this.decay = decay;
            this.durability = durability;
            this.output = output;
            this.product = product;
        }

        /** EU/t eines einzelnen Stabs ohne Nachbarn. */
        public double euPerTick(float nuclear) {
            return this.output * EU_PER_PULSE * nuclear;
        }

        /** Hitze je Takt eines einzelnen Stabs ohne Nachbarn (Uran: 4). */
        public double heatPerSecond() {
            return 4.0 * this.output;
        }

        /** Gas oder Fluessigkeit - als Zelle statt als Barren oder Staub. */
        public boolean fluid() {
            return this.element.phase != Element.Phase.SOLID;
        }

        /**
         * Gibt der aufgebrauchte Stab sein Element zurueck? Alle - seit es
         * Element 119 gibt, auch Oganesson.
         */
        public boolean returnsElement() {
            return true;
        }

        /** Plutonium: Bei IC2 ist UUU/PPP/UUU schon MOX - darum umgekehrt. */
        public boolean inverted() {
            return this.element == PLUTONIUM;
        }
    }

    // Element, Isotop, Halbwertszeit, Q (MeV), Zerfall, Haltbarkeit, output, Folgeelement - EU/t bei nuclear = 102,4
    private static final Rod[] RODS = {
        rod(TECHNETIUM,     97, years(4.21e6),    0.320,  "EC",          20000, 0.1839F,  RUTHENIUM),     //    94
        rod(PROMETHIUM,    145, years(17.7),      0.164,  "EC",          20000, 0.06304F, SAMARIUM),      //    32
        rod(POLONIUM,      209, years(124),       4.979,  "Alpha",       20000, 1.328F,   ASTATINE),      //   680
        rod(ASTATINE,      210, hours(8.1),       3.98,   "EC",          20000, 1.056F,   RADON),         //   541
        rod(RADON,         222, days(3.8235),     5.590,  "Alpha",       20000, 1.403F,   FRANCIUM),      //   718
        rod(FRANCIUM,      223, minutes(22.0),    1.149,  "Beta",        20000, 0.2872F,  RADIUM),        //   147
        rod(RADIUM,        226, years(1600),      4.871,  "Alpha",       20000, 1.201F,   ACTINIUM),      //   615
        rod(ACTINIUM,      227, years(21.772),    0.114,  "Beta/Alpha",  20000, 0.02799F, THORIUM),       //    14
        rod(THORIUM,       232, years(1.40e10),   4.082,  "Alpha",       62668, 0.313F,   TECHNETIUM),    //   160
        rod(PROTACTINIUM,  231, years(32760),     5.150,  "Alpha",       20000, 1.243F,   NEPTUNIUM),     //   636
        rod(NEPTUNIUM,     237, years(2.144e6),   4.958,  "Alpha",       20000, 1.166F,   PROMETHIUM),    //   597
        rod(PLUTONIUM,     244, years(8.13e7),    4.90,   "Alpha/SF",    20000, 1.119F,   AMERICIUM),     //   573
        rod(AMERICIUM,     243, years(7350),      5.439,  "Alpha",       20000, 1.248F,   CURIUM),        //   639
        rod(CURIUM,        247, years(1.56e7),    5.353,  "Alpha",       20000, 1.208F,   BERKELIUM),     //   618
        rod(BERKELIUM,     247, years(1380),      5.889,  "Alpha",       20000, 1.329F,   CALIFORNIUM),   //   680
        rod(CALIFORNIUM,   251, years(898),       6.176,  "Alpha",       20000, 1.371F,   EINSTEINIUM),   //   702
        rod(EINSTEINIUM,   252, days(471.7),      5.53,   "Alpha/EC",    20000, 1.223F,   FERMIUM),       //   626
        rod(FERMIUM,       257, days(100.5),      7.27,   "Alpha/SF",    20000, 1.577F,   MENDELEVIUM),   //   807
        rod(MENDELEVIUM,   258, days(51.59),      7.271,  "Alpha",       20000, 1.571F,   NOBELIUM),      //   804
        rod(NOBELIUM,      259, minutes(58),      6.5,    "Alpha/EC",    20000, 1.399F,   LAWRENCIUM),    //   716
        rod(LAWRENCIUM,    266, hours(11),        200.0,  "SF",         261926, 3.2F,     RUTHERFORDIUM), // 1.638
        rod(RUTHERFORDIUM, 267, minutes(48),      200.0,  "SF",         260945, 3.2F,     DUBNIUM),       // 1.638
        rod(DUBNIUM,       268, hours(16),        200.0,  "SF",         259971, 3.2F,     SEABORGIUM),    // 1.638
        rod(SEABORGIUM,    269, minutes(14),      8.7,    "Alpha",       20000, 1.803F,   BOHRIUM),       //   923
        rod(BOHRIUM,       270, minutes(2.4),     8.93,   "Alpha",       20000, 1.843F,   HASSIUM),       //   944
        rod(HASSIUM,       269, seconds(16),      9.37,   "Alpha",       20000, 1.941F,   MEITNERIUM),    //   994
        rod(MEITNERIUM,    278, seconds(4.5),     9.58,   "Alpha",       20000, 1.921F,   DARMSTADTIUM),  //   984
        rod(DARMSTADTIUM,  281, seconds(14),      188.5,  "SF/Alpha",   233687, 3.2F,     ROENTGENIUM),   // 1.638
        rod(ROENTGENIUM,   282, seconds(100),     9.16,   "Alpha",       20000, 1.81F,    COPERNICIUM),   //   927
        rod(COPERNICIUM,   285, seconds(30),      9.32,   "Alpha",       20000, 1.823F,   NIHONIUM),      //   933
        rod(NIHONIUM,      286, seconds(9.5),     9.79,   "Alpha",       20000, 1.908F,   FLEROVIUM),     //   977
        rod(FLEROVIUM,     289, seconds(1.9),     9.97,   "Alpha",       20000, 1.923F,   MOSCOVIUM),     //   985
        rod(MOSCOVIUM,     290, seconds(0.65),    10.41,  "Alpha",       20000, 2.001F,   LIVERMORIUM),   // 1.025
        rod(LIVERMORIUM,   293, seconds(0.057),   10.68,  "Alpha",       20000, 2.032F,   TENNESSINE),    // 1.040
        rod(TENNESSINE,    294, seconds(0.051),   11.18,  "Alpha",       20000, 2.12F,    OGANESSON),     // 1.085
        rod(OGANESSON,     294, seconds(0.00058), 11.87,  "Alpha",       20000, 2.25F,    UNUNENNIUM),    // 1.152
    };

    private static final Map<Element, Rod> BY_ELEMENT = new EnumMap<Element, Rod>(Element.class);
    private static final List<Rod> ALL;

    static {
        List<Rod> all = new ArrayList<Rod>();
        for (Rod rod : RODS) {
            BY_ELEMENT.put(rod.element, rod);
            all.add(rod);
        }
        ALL = Collections.unmodifiableList(all);
    }

    private FuelRods() {
    }

    /** Alle Brennstaebe nach Ordnungszahl. */
    public static List<Rod> all() {
        return ALL;
    }

    /** Der Brennstab eines Elements, null: keiner. */
    public static Rod of(Element e) {
        return e == null ? null : BY_ELEMENT.get(e);
    }

    /** Der Brennstab zu Metadaten (Ordnungszahl), null: keiner. */
    public static Rod byMeta(int meta) {
        return of(Element.byZ(meta));
    }

    /** Elemente, die als Kleines Haeufchen herauskommen (Gase und Fluessigkeiten als Zelle). */
    public static List<Element> smallPiles() {
        List<Element> piles = new ArrayList<Element>();
        for (Rod rod : RODS) {
            if (rod.product != null && rod.product.phase == Element.Phase.SOLID && !piles.contains(rod.product)) {
                piles.add(rod.product);
            }
        }
        Collections.sort(piles);
        return piles;
    }

    /** Die Rechnung hinter der Tabelle - fuer den Test, der sie nachrechnet. */
    static int durabilityFor(double halfLife, int isotope, double decayEnergy) {
        long byHalfLife = Math.round(URANIUM_DURABILITY * halfLife / URANIUM_HALF_LIFE);
        long byPower = (long) Math.ceil(energyFor(isotope, decayEnergy) / MAX_OUTPUT);
        return (int) Math.max(URANIUM_DURABILITY, Math.max(byHalfLife, byPower));
    }

    /** Gesamtenergie in Pulsen mal Takten - der Uranstab hat 20 000. */
    static double energyFor(int isotope, double decayEnergy) {
        return URANIUM_DURABILITY * (decayEnergy / URANIUM_DECAY_ENERGY) * ((double) URANIUM_ISOTOPE / isotope);
    }

    static double outputFor(int isotope, double decayEnergy, int durability) {
        return energyFor(isotope, decayEnergy) / durability;
    }

    private static Rod rod(Element e, int isotope, double halfLife, double decayEnergy, String decay, int durability,
                           float output, Element product) {
        return new Rod(e, isotope, halfLife, decayEnergy, decay, durability, output, product);
    }

    static double years(double y) {
        return y * YEAR;
    }

    static double days(double d) {
        return d * 86400.0;
    }

    static double hours(double h) {
        return h * 3600.0;
    }

    static double minutes(double m) {
        return m * 60.0;
    }

    static double seconds(double s) {
        return s;
    }
}
