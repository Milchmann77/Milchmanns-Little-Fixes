package net.milchmann77.milifi.element;

import static net.milchmann77.milifi.element.ElementByproducts.Machine.PULVERIZER;
import static net.milchmann77.milifi.element.ElementByproducts.Machine.SMELTER;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Elemente, die es in echt nicht als eigenes Erz gibt, sondern nur als
 * Nebenprodukt bei der Verarbeitung anderer Erze - Rhenium aus Molybdaenerz,
 * Hafnium aus Zirkon, Cadmium aus Zinkerz.
 *
 * Wie bei den Erzen von Thermal Expansion: jedes Erz hat ein verwandtes Metall,
 * das als Zweitausgabe herausfaellt - im Pulverizer als Staub (bei TE 10 %), im
 * Induction Smelter mit Zinnober als Zuschlag als Barren (bei TE 100 %). Der
 * Tectonic Initiator (Petrotheum) im Pulverizer und der Pyro-Concentrator
 * (Pyrotheum) im Induction Smelter erhoehen bei Erzen die Ausbeute und die
 * Chance auf die Zweitausgabe.
 *
 * Jedes Erz hat damit zwei Plaetze: einen im Pulverizer, einen im Smelter. Die
 * Nebenprodukte bekommen sie nach Geologie - Seltene Erden aus Bastnaesit,
 * Monazit und Karbonatit, Platinmetalle aus Chromit (UG2-Riff), Thallium aus
 * Manganknollen. Ist ein Platz schon vergeben - Thermal Expansion haengt an
 * seine eigenen Erze schon Metalle an, Kupfer gibt Gold -, geht das Nebenprodukt
 * an den naechsten Wirt seiner Liste und zuletzt an ein Erz mit freiem Platz.
 * Die Wirte sind OreDict-Namen: "Cerium" heisst oreCerium, egal aus welcher Mod.
 *
 * Wie oft es herausfaellt, haengt an der Haeufigkeit des Nebenprodukts in der
 * Erdkruste, siehe chance().
 */
public final class ElementByproducts {

    public enum Machine {
        PULVERIZER, SMELTER
    }

    /** Ein Platz fuer ein Nebenprodukt: welches Erz, in welcher Maschine. */
    public static final class Slot {
        /** OreDict-Name ohne Vorsilbe: "Cerium" fuer oreCerium */
        public final String host;
        public final Machine machine;

        Slot(String host, Machine machine) {
            this.host = host;
            this.machine = machine;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Slot && ((Slot) o).host.equals(host) && ((Slot) o).machine == machine;
        }

        @Override
        public int hashCode() {
            return host.hashCode() * 31 + machine.hashCode();
        }

        @Override
        public String toString() {
            return "ore" + host + (machine == PULVERIZER ? " (Pulverizer)" : " (Induction Smelter)");
        }
    }

    /** Je Nebenprodukt die Wirte, der passendste zuerst. Die Reihenfolge entscheidet bei Streit. */
    static final Map<Element, List<Slot>> CANDIDATES = new LinkedHashMap<Element, List<Slot>>();

    /** Erze, die geologisch zu nichts Besonderem gehoeren - Plaetze fuer den Rest. */
    static final List<Slot> FALLBACK = Collections.unmodifiableList(Arrays.asList(
            p("Beryllium"), s("Beryllium"), p("Potassium"), s("Potassium"), s("Vanadium"), s("Cesium"),
            s("Manganese"), p("Boron"), s("Boron")));

    static {
        // Seltene Erden: Bastnaesit (Cer), Karbonatit (Barium, Calcium, Strontium),
        // Phosphorit, Zirkon, Pyrochlor (Niob), Tantalit.
        add(Element.LANTHANUM, p("Cerium"));
        add(Element.NEODYMIUM, s("Cerium"));
        add(Element.PRASEODYMIUM, p("Barium"), p("Thorium"));
        add(Element.SAMARIUM, s("Barium"), s("Thorium"));
        add(Element.EUROPIUM, p("Calcium"), p("Barium"));
        add(Element.GADOLINIUM, s("Calcium"), s("Barium"));
        add(Element.TERBIUM, p("Strontium"), p("Calcium"));
        add(Element.DYSPROSIUM, s("Strontium"), s("Calcium"));
        add(Element.YTTRIUM, p("Phosphorus"), s("Zirconium"));
        add(Element.HOLMIUM, p("Niobium"));
        add(Element.ERBIUM, s("Niobium"));
        add(Element.THULIUM, p("Tantalum"));
        add(Element.YTTERBIUM, s("Tantalum"));
        add(Element.LUTETIUM, s("Zirconium"));
        add(Element.HAFNIUM, p("Zirconium"));
        add(Element.SCANDIUM, p("Vanadium"), p("Beryllium"));
        // Zerfallsreihen von Thorium und Uran.
        add(Element.ACTINIUM, p("Thorium"), p("Uranium"));
        add(Element.PROTACTINIUM, s("Thorium"), s("Uranium"));
        add(Element.RADIUM, p("Uranium"), p("Thorium"));
        add(Element.POLONIUM, s("Uranium"), s("Thorium"));
        // Molybdaenglanz und Sulfide.
        add(Element.RHENIUM, p("Molybdenum"));
        add(Element.TELLURIUM, s("Molybdenum"), p("Sulfur"));
        add(Element.SELENIUM, p("Sulfur"), s("Molybdenum"));
        add(Element.ARSENIC, p("Antimony"));
        add(Element.BISMUTH, s("Antimony"), p("Lead"));
        // Platinmetalle aus Chromit.
        add(Element.RUTHENIUM, p("Chromium"), p("Platinum"));
        add(Element.RHODIUM, s("Chromium"), s("Platinum"));
        add(Element.PALLADIUM, p("Platinum"), s("Nickel"), p("Chromium"));
        add(Element.OSMIUM, s("Platinum"), s("Chromium"));
        add(Element.IRIDIUM, s("Platinum"), p("Osmium"));
        // Pollucit, Kalisalz, Chilesalpeter (Iod).
        add(Element.RUBIDIUM, p("Cesium"), p("Potassium"));
        add(Element.IODINE, p("Saltpeter"), p("Potassium"));
        // Zinkerz - und die Borgruppe (Gallium, Indium) aus dem Borerz.
        add(Element.CADMIUM, p("Zinc"));
        add(Element.GERMANIUM, s("Zinc"));
        add(Element.GALLIUM, p("Boron"), p("Aluminum"), p("Zinc"));
        add(Element.INDIUM, s("Boron"), s("Zinc"), p("Tin"));
        // Manganknollen.
        add(Element.THALLIUM, p("Manganese"), s("Lead"));
        add(Element.COBALT, p("Nickel"), s("Manganese"));
    }

    private ElementByproducts() {
    }

    private static Slot p(String host) {
        return new Slot(host, PULVERIZER);
    }

    private static Slot s(String host) {
        return new Slot(host, SMELTER);
    }

    private static void add(Element byproduct, Slot... hosts) {
        CANDIDATES.put(byproduct, Collections.unmodifiableList(Arrays.asList(hosts)));
    }

    /** Die Wirte eines Nebenprodukts, der passendste zuerst - leer, wenn es keins ist. */
    public static List<Slot> candidates(Element byproduct) {
        List<Slot> slots = CANDIDATES.get(byproduct);
        return slots != null ? slots : Collections.<Slot>emptyList();
    }

    /**
     * Verteilt die Nebenprodukte auf die Plaetze. Zuerst bekommt jedes, der Reihe
     * nach, den ersten freien Platz seiner Liste; was dann noch keinen hat, einen
     * freien aus FALLBACK.
     *
     * @param needed die Nebenprodukte, die einen Platz brauchen
     * @param free   ob ein Platz zu haben ist (Erz da, Maschine passt, nicht belegt)
     * @return Nebenprodukt -> Platz; wer keinen bekommt, fehlt darin
     */
    public static Map<Element, Slot> assign(Collection<Element> needed, Predicate<Slot> free) {
        Set<Element> todo = new HashSet<Element>(needed);
        Map<Element, Slot> plan = new EnumMap<Element, Slot>(Element.class);
        Set<Slot> taken = new HashSet<Slot>();
        for (Map.Entry<Element, List<Slot>> entry : CANDIDATES.entrySet()) {
            if (!todo.contains(entry.getKey())) {
                continue;
            }
            for (Slot slot : entry.getValue()) {
                if (!taken.contains(slot) && free.test(slot)) {
                    plan.put(entry.getKey(), slot);
                    taken.add(slot);
                    break;
                }
            }
        }
        List<Element> rest = new ArrayList<Element>();
        for (Element e : Element.values()) {
            if (todo.contains(e) && !plan.containsKey(e)) {
                rest.add(e);
            }
        }
        for (Element e : rest) {
            for (Slot slot : FALLBACK) {
                if (!taken.contains(slot) && free.test(slot)) {
                    plan.put(e, slot);
                    taken.add(slot);
                    break;
                }
            }
        }
        return plan;
    }

    /**
     * Chance auf das Nebenprodukt in Prozent. Thermal Expansion gibt einem Erz
     * sein verwandtes Metall im Pulverizer zu 10 %, im Induction Smelter mit
     * Zinnober zu 100 %. Seltene Nebenprodukte fallen seltener:
     *
     *   Haeufigkeit in der Kruste   Pulverizer   Smelter + Zinnober
     *   ab 10 ppm                   10 %         100 %
     *   1 bis 10 ppm                 8 %          75 %
     *   0,1 bis 1 ppm                5 %          50 %
     *   0,01 bis 0,1 ppm             3 %          25 %
     *   darunter                     1 %          10 %
     *
     * Tectonic Initiator und Pyro-Concentrator erhoehen das noch.
     */
    public static int chance(Element byproduct, Machine machine) {
        double ppm = byproduct.ppm;
        boolean pulverizer = machine == PULVERIZER;
        if (ppm >= 10) {
            return pulverizer ? 10 : 100;
        }
        if (ppm >= 1) {
            return pulverizer ? 8 : 75;
        }
        if (ppm >= 0.1) {
            return pulverizer ? 5 : 50;
        }
        if (ppm >= 0.01) {
            return pulverizer ? 3 : 25;
        }
        return pulverizer ? 1 : 10;
    }
}
