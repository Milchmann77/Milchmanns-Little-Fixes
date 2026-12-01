package net.milchmann77.milifi.accelerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;

/**
 * Was der Schwerionenbeschleuniger aus zwei Elementen macht - nach dem Prinzip,
 * mit dem die schweren Elemente entdeckt wurden: Ein Kern wird mit einem anderen
 * beschossen, beide verschmelzen, die Ordnungszahlen addieren sich. So entstand
 * Moscovium aus Americium und Calcium (95 + 20 = 115), Oganesson aus
 * Californium und Calcium (98 + 20 = 118).
 *
 *   ein Element A + ein Element B  ->  zwei des Elements mit Z = Z(A) + Z(B)
 *
 * Americium + Neon, Californium + Stickstoff und Berkelium + Sauerstoff geben
 * also alle zwei Dubnium (105). Jede Kombination geht, solange die Summe hoechstens
 * 118 ist (Oganesson, das letzte bekannte Element) - auch Wasserstoff +
 * Wasserstoff = 2 Helium. Ein Element ist ein Barren oder Staub, bei Gasen und
 * Fluessigkeiten 1000 mB.
 *
 * Energie und Dauer haengen an den beiden Elementen:
 *
 * - Energie: die Coulomb-Barriere, die der beschossene Kern ueberwinden muss -
 *   je groesser beide Ladungen, desto mehr:
 *       V = 1,44 MeV fm * Z(A) * Z(B) / (1,4 fm * (A(A)^1/3 + A(B)^1/3))
 *   (A: Massenzahl - die gerundete Atommasse, bei kuenstlichen Elementen das
 *   langlebigste Isotop). Wasserstoff + Wasserstoff: 0,5 MeV, Americium +
 *   Neon: 109 MeV, Californium + Calcium: 207 MeV. Je MeV RF_PER_MEV.
 * - Dauer: BASE_TICKS * (1 + V / 50 MeV) - und fuer Produkte jenseits von
 *   Fermium (100) doppelt so lang je HARDER_EVERY Elemente: Je schwerer der
 *   neue Kern, desto seltener ueberlebt er den Zusammenstoss (in echt faellt der
 *   Wirkungsquerschnitt von Nanobarn auf Femtobarn).
 *
 * Wasserstoff + Wasserstoff: 10.300 RF in 10 Sekunden, Americium + Neon: 2,2
 * Mio. RF in 57 Sekunden, Californium + Calcium: 4,1 Mio. RF in knapp 7 Minuten.
 */
public final class IonFusion {

    /** Das schwerste Element, das es gibt. */
    public static final int MAX_Z = 118;

    /** RF je MeV Coulomb-Barriere. */
    public static final double RF_PER_MEV = 20000.0D;

    /** Grunddauer in Ticks. */
    public static final int BASE_TICKS = 200;

    /** Ab hier wird es schwer. */
    public static final int HARD_FROM = 100;

    /** Doppelt so lang je so viele Elemente ueber HARD_FROM. */
    public static final double HARDER_EVERY = 6.0D;

    /**
     * Massenzahlen 1 bis 118: gerundete Standard-Atommassen (IUPAC), bei
     * Elementen ohne stabiles Isotop die Massenzahl des langlebigsten.
     */
    static final int[] MASS = {0,
        1, 4, 7, 9, 11, 12, 14, 16, 19, 20,
        23, 24, 27, 28, 31, 32, 35, 40, 39, 40,
        45, 48, 51, 52, 55, 56, 59, 59, 64, 65,
        70, 73, 75, 79, 80, 84, 85, 88, 89, 91,
        93, 96, 97, 101, 103, 106, 108, 112, 115, 119,
        122, 128, 127, 131, 133, 137, 139, 140, 141, 144,
        145, 150, 152, 157, 159, 163, 165, 167, 169, 173,
        175, 178, 181, 184, 186, 190, 192, 195, 197, 201,
        204, 207, 209, 209, 210, 222, 223, 226, 227, 232,
        231, 238, 237, 244, 243, 247, 247, 251, 252, 257,
        258, 259, 266, 267, 268, 269, 270, 269, 278, 281,
        282, 285, 286, 289, 290, 293, 294, 294};

    /** Eine Verschmelzung: A + B -> 2 Produkt, mit Energie und Dauer. */
    public static final class Fusion {
        public final Element a;
        public final Element b;
        public final Element product;
        /** Coulomb-Barriere in MeV. */
        public final double barrier;
        /** Energie fuer einen Durchgang, in RF. */
        public final long energy;
        /** Dauer eines Durchgangs, in Ticks. */
        public final int ticks;

        Fusion(Element a, Element b, Element product, double barrier, long energy, int ticks) {
            this.a = a;
            this.b = b;
            this.product = product;
            this.barrier = barrier;
            this.energy = energy;
            this.ticks = ticks;
        }

        /** RF je Tick, aufgerundet. */
        public long perTick() {
            return (energy + ticks - 1) / ticks;
        }
    }

    private IonFusion() {
    }

    /** Massenzahl eines Elements. */
    public static int mass(Element e) {
        return e.z > 0 && e.z < MASS.length ? MASS[e.z] : Math.max(1, Math.round(e.z * 2.5F));
    }

    /** Die Coulomb-Barriere zweier Kerne in MeV. */
    public static double barrier(Element a, Element b) {
        double radii = Math.cbrt(mass(a)) + Math.cbrt(mass(b));
        return 1.44D * a.z * b.z / (1.4D * radii);
    }

    /** Was A und B ergeben - null, wenn die Summe ueber 118 liegt. */
    @Nullable
    public static Fusion of(@Nullable Element a, @Nullable Element b) {
        if (a == null || b == null || a.z + b.z > MAX_Z) {
            return null;
        }
        Element product = Element.byZ(a.z + b.z);
        if (product == null) {
            return null;
        }
        double barrier = barrier(a, b);
        long energy = Math.max(1L, Math.round(barrier * RF_PER_MEV));
        double harder = Math.pow(2.0D, Math.max(0, product.z - HARD_FROM) / HARDER_EVERY);
        int ticks = (int) Math.max(1L, Math.round(BASE_TICKS * (1.0D + barrier / 50.0D) * harder));
        return new Fusion(a, b, product, barrier, energy, ticks);
    }

    /** Alle Kombinationen, A nicht schwerer als B, nach Produkt und dann nach A. */
    public static List<Fusion> all() {
        List<Fusion> all = new ArrayList<Fusion>();
        for (int product = 2; product <= MAX_Z; product++) {
            for (int za = 1; za <= product / 2; za++) {
                Fusion f = of(Element.byZ(za), Element.byZ(product - za));
                if (f != null) {
                    all.add(f);
                }
            }
        }
        return Collections.unmodifiableList(all);
    }
}
