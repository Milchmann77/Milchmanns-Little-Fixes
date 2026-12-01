package net.milchmann77.milifi.element;

import static net.milchmann77.milifi.element.Element.Kind.METAL;
import static net.milchmann77.milifi.element.Element.Kind.NONMETAL;
import static net.milchmann77.milifi.element.Element.Origin.ATMOSPHERE;
import static net.milchmann77.milifi.element.Element.Origin.BYPRODUCT;
import static net.milchmann77.milifi.element.Element.Origin.ORE;
import static net.milchmann77.milifi.element.Element.Origin.SYNTHETIC;
import static net.milchmann77.milifi.element.Element.Origin.UNSOURCED;
import static net.milchmann77.milifi.element.Element.Origin.VANILLA;
import static net.milchmann77.milifi.element.Element.Phase.GAS;
import static net.milchmann77.milifi.element.Element.Phase.LIQUID;
import static net.milchmann77.milifi.element.Element.Phase.SOLID;
import static net.milchmann77.milifi.element.Element.Radiation.EXTREME;
import static net.milchmann77.milifi.element.Element.Radiation.MEDIUM;
import static net.milchmann77.milifi.element.Element.Radiation.NONE;
import static net.milchmann77.milifi.element.Element.Radiation.STRONG;
import static net.milchmann77.milifi.element.Element.Radiation.WEAK;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Das Periodensystem - alle 118 Elemente mit dem, was milifi von ihnen wissen muss,
 * dazu das noch unbekannte Element 119 (Ununennium), das der Oganesson-Brennstab erbruetet.
 *
 * Spalten: Ordnungszahl, Symbol, Name im OreDict (englisch, wie "ingotScandium"),
 * deutscher Name (fuer die Sprachdateien, siehe python/elemente.py), Zustand bei
 * Raumtemperatur, Metall oder Nichtmetall, Haeufigkeit in der Erdkruste,
 * Herkunft im Spiel, Strahlung und Farbe.
 *
 * Haeufigkeit: ppm (mg/kg) der kontinentalen Erdkruste nach dem CRC Handbook of
 * Chemistry and Physics, 97. Auflage. Bei Np, Pu und allem dahinter steht 0 -
 * in der Kruste nur Spuren oder gar nichts.
 *
 * Farbe: die Jmol-Farben der Elemente (ab Ds, wofuer Jmol keine hat, weiter im
 * selben Rot). Die Bilder der Barren, Staeube, Bloecke und Erze sind graue
 * Vorlagen, die zur Laufzeit damit eingefaerbt werden.
 *
 * Herkunft:
 *   VANILLA    gibt es immer (Eisen, Gold, Kohlenstoff) - milifi fuegt es nie hinzu
 *   ORE        kommt in echt als Erz vor - milifi laesst es als Erz entstehen
 *   BYPRODUCT  nur Nebenprodukt anderer Erze - siehe ElementByproducts
 *   SYNTHETIC  nur kuenstlich - erbruetet mit den Brennstaeben fuer IC2 (compat/ic2/FuelRods)
 *   ATMOSPHERE aus der Luft (spaeter: Luftzerleger)
 *   UNSOURCED  noch ohne Quelle im Spiel
 *
 * Gase und Fluessigkeiten gibt es nur als Fluessigkeit, nie als Erz.
 */
public enum Element {

    HYDROGEN     (  1, "H",  "Hydrogen",      "Wasserstoff",    GAS,    NONMETAL, 1400,     UNSOURCED,  NONE,    0xFFFFFF),
    HELIUM       (  2, "He", "Helium",        "Helium",         GAS,    NONMETAL, 0.008,    UNSOURCED,  NONE,    0xD9FFFF),
    LITHIUM      (  3, "Li", "Lithium",       "Lithium",        SOLID,  METAL,    20,       ORE,        NONE,    0xCC80FF),
    BERYLLIUM    (  4, "Be", "Beryllium",     "Beryllium",      SOLID,  METAL,    2.8,      ORE,        NONE,    0xC2FF00),
    BORON        (  5, "B",  "Boron",         "Bor",            SOLID,  METAL,    10,       ORE,        NONE,    0xFFB5B5),
    CARBON       (  6, "C",  "Carbon",        "Kohlenstoff",    SOLID,  NONMETAL, 200,      VANILLA,    NONE,    0x909090),
    NITROGEN     (  7, "N",  "Nitrogen",      "Stickstoff",     GAS,    NONMETAL, 19,       ATMOSPHERE, NONE,    0x3050F8),
    OXYGEN       (  8, "O",  "Oxygen",        "Sauerstoff",     GAS,    NONMETAL, 461000,   ATMOSPHERE, NONE,    0xFF0D0D),
    FLUORINE     (  9, "F",  "Fluorine",      "Fluor",          GAS,    NONMETAL, 585,      UNSOURCED,  NONE,    0x90E050),
    NEON         ( 10, "Ne", "Neon",          "Neon",           GAS,    NONMETAL, 0.005,    ATMOSPHERE, NONE,    0xB3E3F5),
    SODIUM       ( 11, "Na", "Sodium",        "Natrium",        SOLID,  METAL,    23600,    ORE,        NONE,    0xAB5CF2),
    MAGNESIUM    ( 12, "Mg", "Magnesium",     "Magnesium",      SOLID,  METAL,    23300,    ORE,        NONE,    0x8AFF00),
    ALUMINUM     ( 13, "Al", "Aluminum",      "Aluminium",      SOLID,  METAL,    82300,    ORE,        NONE,    0xBFA6A6),
    SILICON      ( 14, "Si", "Silicon",       "Silicium",       SOLID,  METAL,    282000,   UNSOURCED,  NONE,    0xF0C8A0),
    PHOSPHORUS   ( 15, "P",  "Phosphorus",    "Phosphor",       SOLID,  NONMETAL, 1050,     ORE,        NONE,    0xFF8000),
    SULFUR       ( 16, "S",  "Sulfur",        "Schwefel",       SOLID,  NONMETAL, 350,      ORE,        NONE,    0xFFFF30),
    CHLORINE     ( 17, "Cl", "Chlorine",      "Chlor",          GAS,    NONMETAL, 145,      UNSOURCED,  NONE,    0x1FF01F),
    ARGON        ( 18, "Ar", "Argon",         "Argon",          GAS,    NONMETAL, 3.5,      ATMOSPHERE, NONE,    0x80D1E3),
    POTASSIUM    ( 19, "K",  "Potassium",     "Kalium",         SOLID,  METAL,    20900,    ORE,        NONE,    0x8F40D4),
    CALCIUM      ( 20, "Ca", "Calcium",       "Calcium",        SOLID,  METAL,    41500,    ORE,        NONE,    0x3DFF00),
    SCANDIUM     ( 21, "Sc", "Scandium",      "Scandium",       SOLID,  METAL,    22,       BYPRODUCT,  NONE,    0xE6E6E6),
    TITANIUM     ( 22, "Ti", "Titanium",      "Titan",          SOLID,  METAL,    5650,     ORE,        NONE,    0xBFC2C7),
    VANADIUM     ( 23, "V",  "Vanadium",      "Vanadium",       SOLID,  METAL,    120,      ORE,        NONE,    0xA6A6AB),
    CHROMIUM     ( 24, "Cr", "Chromium",      "Chrom",          SOLID,  METAL,    102,      ORE,        NONE,    0x8A99C7),
    MANGANESE    ( 25, "Mn", "Manganese",     "Mangan",         SOLID,  METAL,    950,      ORE,        NONE,    0x9C7AC7),
    IRON         ( 26, "Fe", "Iron",          "Eisen",          SOLID,  METAL,    56300,    VANILLA,    NONE,    0xE06633),
    COBALT       ( 27, "Co", "Cobalt",        "Cobalt",         SOLID,  METAL,    25,       BYPRODUCT,  NONE,    0xF090A0),
    NICKEL       ( 28, "Ni", "Nickel",        "Nickel",         SOLID,  METAL,    84,       ORE,        NONE,    0x50D050),
    COPPER       ( 29, "Cu", "Copper",        "Kupfer",         SOLID,  METAL,    60,       ORE,        NONE,    0xC88033),
    ZINC         ( 30, "Zn", "Zinc",          "Zink",           SOLID,  METAL,    70,       ORE,        NONE,    0x7D80B0),
    GALLIUM      ( 31, "Ga", "Gallium",       "Gallium",        SOLID,  METAL,    19,       BYPRODUCT,  NONE,    0xC28F8F),
    GERMANIUM    ( 32, "Ge", "Germanium",     "Germanium",      SOLID,  METAL,    1.5,      BYPRODUCT,  NONE,    0x668F8F),
    ARSENIC      ( 33, "As", "Arsenic",       "Arsen",          SOLID,  METAL,    1.8,      BYPRODUCT,  NONE,    0xBD80E3),
    SELENIUM     ( 34, "Se", "Selenium",      "Selen",          SOLID,  NONMETAL, 0.05,     BYPRODUCT,  NONE,    0xFFA100),
    BROMINE      ( 35, "Br", "Bromine",       "Brom",           LIQUID, NONMETAL, 2.4,      UNSOURCED,  NONE,    0xA62929),
    KRYPTON      ( 36, "Kr", "Krypton",       "Krypton",        GAS,    NONMETAL, 0.0001,   ATMOSPHERE, NONE,    0x5CB8D1),
    RUBIDIUM     ( 37, "Rb", "Rubidium",      "Rubidium",       SOLID,  METAL,    90,       BYPRODUCT,  NONE,    0x702EB0),
    STRONTIUM    ( 38, "Sr", "Strontium",     "Strontium",      SOLID,  METAL,    370,      ORE,        NONE,    0x00FF00),
    YTTRIUM      ( 39, "Y",  "Yttrium",       "Yttrium",        SOLID,  METAL,    33,       BYPRODUCT,  NONE,    0x94FFFF),
    ZIRCONIUM    ( 40, "Zr", "Zirconium",     "Zirconium",      SOLID,  METAL,    165,      ORE,        NONE,    0x94E0E0),
    NIOBIUM      ( 41, "Nb", "Niobium",       "Niob",           SOLID,  METAL,    20,       ORE,        NONE,    0x73C2C9),
    MOLYBDENUM   ( 42, "Mo", "Molybdenum",    "Molybd\u00e4n",  SOLID,  METAL,    1.2,      ORE,        NONE,    0x54B5B5),
    TECHNETIUM   ( 43, "Tc", "Technetium",    "Technetium",     SOLID,  METAL,    3E-15,    SYNTHETIC,  MEDIUM,  0x3B9E9E),
    RUTHENIUM    ( 44, "Ru", "Ruthenium",     "Ruthenium",      SOLID,  METAL,    0.001,    BYPRODUCT,  NONE,    0x248F8F),
    RHODIUM      ( 45, "Rh", "Rhodium",       "Rhodium",        SOLID,  METAL,    0.001,    BYPRODUCT,  NONE,    0x0A7D8C),
    PALLADIUM    ( 46, "Pd", "Palladium",     "Palladium",      SOLID,  METAL,    0.015,    BYPRODUCT,  NONE,    0x006985),
    SILVER       ( 47, "Ag", "Silver",        "Silber",         SOLID,  METAL,    0.075,    ORE,        NONE,    0xC0C0C0),
    CADMIUM      ( 48, "Cd", "Cadmium",       "Cadmium",        SOLID,  METAL,    0.15,     BYPRODUCT,  NONE,    0xFFD98F),
    INDIUM       ( 49, "In", "Indium",        "Indium",         SOLID,  METAL,    0.25,     BYPRODUCT,  NONE,    0xA67573),
    TIN          ( 50, "Sn", "Tin",           "Zinn",           SOLID,  METAL,    2.3,      ORE,        NONE,    0x668080),
    ANTIMONY     ( 51, "Sb", "Antimony",      "Antimon",        SOLID,  METAL,    0.2,      ORE,        NONE,    0x9E63B5),
    TELLURIUM    ( 52, "Te", "Tellurium",     "Tellur",         SOLID,  METAL,    0.001,    BYPRODUCT,  NONE,    0xD47A00),
    IODINE       ( 53, "I",  "Iodine",        "Iod",            SOLID,  NONMETAL, 0.45,     BYPRODUCT,  NONE,    0x940094),
    XENON        ( 54, "Xe", "Xenon",         "Xenon",          GAS,    NONMETAL, 3E-5,     ATMOSPHERE, NONE,    0x429EB0),
    CESIUM       ( 55, "Cs", "Cesium",        "Caesium",        SOLID,  METAL,    3.0,      ORE,        NONE,    0x57178F),
    BARIUM       ( 56, "Ba", "Barium",        "Barium",         SOLID,  METAL,    425,      ORE,        NONE,    0x00C900),
    LANTHANUM    ( 57, "La", "Lanthanum",     "Lanthan",        SOLID,  METAL,    39,       BYPRODUCT,  NONE,    0x70D4FF),
    CERIUM       ( 58, "Ce", "Cerium",        "Cer",            SOLID,  METAL,    66.5,     ORE,        NONE,    0xFFFFC7),
    PRASEODYMIUM ( 59, "Pr", "Praseodymium",  "Praseodym",      SOLID,  METAL,    9.2,      BYPRODUCT,  NONE,    0xD9FFC7),
    NEODYMIUM    ( 60, "Nd", "Neodymium",     "Neodym",         SOLID,  METAL,    41.5,     BYPRODUCT,  NONE,    0xC7FFC7),
    PROMETHIUM   ( 61, "Pm", "Promethium",    "Promethium",     SOLID,  METAL,    2E-23,    SYNTHETIC,  STRONG,  0xA3FFC7),
    SAMARIUM     ( 62, "Sm", "Samarium",      "Samarium",       SOLID,  METAL,    7.05,     BYPRODUCT,  NONE,    0x8FFFC7),
    EUROPIUM     ( 63, "Eu", "Europium",      "Europium",       SOLID,  METAL,    2.0,      BYPRODUCT,  NONE,    0x61FFC7),
    GADOLINIUM   ( 64, "Gd", "Gadolinium",    "Gadolinium",     SOLID,  METAL,    6.2,      BYPRODUCT,  NONE,    0x45FFC7),
    TERBIUM      ( 65, "Tb", "Terbium",       "Terbium",        SOLID,  METAL,    1.2,      BYPRODUCT,  NONE,    0x30FFC7),
    DYSPROSIUM   ( 66, "Dy", "Dysprosium",    "Dysprosium",     SOLID,  METAL,    5.2,      BYPRODUCT,  NONE,    0x1FFFC7),
    HOLMIUM      ( 67, "Ho", "Holmium",       "Holmium",        SOLID,  METAL,    1.3,      BYPRODUCT,  NONE,    0x00FF9C),
    ERBIUM       ( 68, "Er", "Erbium",        "Erbium",         SOLID,  METAL,    3.5,      BYPRODUCT,  NONE,    0x00E675),
    THULIUM      ( 69, "Tm", "Thulium",       "Thulium",        SOLID,  METAL,    0.52,     BYPRODUCT,  NONE,    0x00D452),
    YTTERBIUM    ( 70, "Yb", "Ytterbium",     "Ytterbium",      SOLID,  METAL,    3.2,      BYPRODUCT,  NONE,    0x00BF38),
    LUTETIUM     ( 71, "Lu", "Lutetium",      "Lutetium",       SOLID,  METAL,    0.8,      BYPRODUCT,  NONE,    0x00AB24),
    HAFNIUM      ( 72, "Hf", "Hafnium",       "Hafnium",        SOLID,  METAL,    3.0,      BYPRODUCT,  NONE,    0x4DC2FF),
    TANTALUM     ( 73, "Ta", "Tantalum",      "Tantal",         SOLID,  METAL,    2.0,      ORE,        NONE,    0x4DA6FF),
    TUNGSTEN     ( 74, "W",  "Tungsten",      "Wolfram",        SOLID,  METAL,    1.25,     ORE,        NONE,    0x2194D6),
    RHENIUM      ( 75, "Re", "Rhenium",       "Rhenium",        SOLID,  METAL,    0.0007,   BYPRODUCT,  NONE,    0x267DAB),
    OSMIUM       ( 76, "Os", "Osmium",        "Osmium",         SOLID,  METAL,    0.0015,   BYPRODUCT,  NONE,    0x266696),
    IRIDIUM      ( 77, "Ir", "Iridium",       "Iridium",        SOLID,  METAL,    0.001,    BYPRODUCT,  NONE,    0x175487),
    PLATINUM     ( 78, "Pt", "Platinum",      "Platin",         SOLID,  METAL,    0.005,    ORE,        NONE,    0xD0D0E0),
    GOLD         ( 79, "Au", "Gold",          "Gold",           SOLID,  METAL,    0.004,    VANILLA,    NONE,    0xFFD123),
    MERCURY      ( 80, "Hg", "Mercury",       "Quecksilber",    LIQUID, METAL,    0.085,    UNSOURCED,  NONE,    0xB8B8D0),
    THALLIUM     ( 81, "Tl", "Thallium",      "Thallium",       SOLID,  METAL,    0.85,     BYPRODUCT,  NONE,    0xA6544D),
    LEAD         ( 82, "Pb", "Lead",          "Blei",           SOLID,  METAL,    14,       ORE,        NONE,    0x575961),
    BISMUTH      ( 83, "Bi", "Bismuth",       "Bismut",         SOLID,  METAL,    0.0085,   BYPRODUCT,  NONE,    0x9E4FB5),
    POLONIUM     ( 84, "Po", "Polonium",      "Polonium",       SOLID,  METAL,    2E-10,    BYPRODUCT,  STRONG,  0xAB5C00),
    ASTATINE     ( 85, "At", "Astatine",      "Astat",          SOLID,  NONMETAL, 3E-27,    SYNTHETIC,  EXTREME, 0x754F45),
    RADON        ( 86, "Rn", "Radon",         "Radon",          GAS,    NONMETAL, 4E-13,    ATMOSPHERE, EXTREME, 0x428296),
    FRANCIUM     ( 87, "Fr", "Francium",      "Francium",       SOLID,  METAL,    1E-24,    SYNTHETIC,  EXTREME, 0x420066),
    RADIUM       ( 88, "Ra", "Radium",        "Radium",         SOLID,  METAL,    9E-7,     BYPRODUCT,  STRONG,  0x007D00),
    ACTINIUM     ( 89, "Ac", "Actinium",      "Actinium",       SOLID,  METAL,    5.5E-10,  BYPRODUCT,  STRONG,  0x70ABFA),
    THORIUM      ( 90, "Th", "Thorium",       "Thorium",        SOLID,  METAL,    9.6,      ORE,        WEAK,    0x00BAFF),
    PROTACTINIUM ( 91, "Pa", "Protactinium",  "Protactinium",   SOLID,  METAL,    1.4E-6,   BYPRODUCT,  MEDIUM,  0x00A1FF),
    URANIUM      ( 92, "U",  "Uranium",       "Uran",           SOLID,  METAL,    2.7,      ORE,        WEAK,    0x008FFF),
    NEPTUNIUM    ( 93, "Np", "Neptunium",     "Neptunium",      SOLID,  METAL,    0,        SYNTHETIC,  MEDIUM,  0x0080FF),
    PLUTONIUM    ( 94, "Pu", "Plutonium",     "Plutonium",      SOLID,  METAL,    0,        SYNTHETIC,  MEDIUM,  0x006BFF),
    AMERICIUM    ( 95, "Am", "Americium",     "Americium",      SOLID,  METAL,    0,        SYNTHETIC,  STRONG,  0x545CF2),
    CURIUM       ( 96, "Cm", "Curium",        "Curium",         SOLID,  METAL,    0,        SYNTHETIC,  MEDIUM,  0x785CE3),
    BERKELIUM    ( 97, "Bk", "Berkelium",     "Berkelium",      SOLID,  METAL,    0,        SYNTHETIC,  STRONG,  0x8A4FE3),
    CALIFORNIUM  ( 98, "Cf", "Californium",   "Californium",    SOLID,  METAL,    0,        SYNTHETIC,  STRONG,  0xA136D4),
    EINSTEINIUM  ( 99, "Es", "Einsteinium",   "Einsteinium",    SOLID,  METAL,    0,        SYNTHETIC,  STRONG,  0xB31FD4),
    FERMIUM      (100, "Fm", "Fermium",       "Fermium",        SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xB31FBA),
    MENDELEVIUM  (101, "Md", "Mendelevium",   "Mendelevium",    SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xB30DA6),
    NOBELIUM     (102, "No", "Nobelium",      "Nobelium",       SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xBD0D87),
    LAWRENCIUM   (103, "Lr", "Lawrencium",    "Lawrencium",     SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xC70066),
    RUTHERFORDIUM(104, "Rf", "Rutherfordium", "Rutherfordium",  SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xCC0059),
    DUBNIUM      (105, "Db", "Dubnium",       "Dubnium",        SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xD1004F),
    SEABORGIUM   (106, "Sg", "Seaborgium",    "Seaborgium",     SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xD90045),
    BOHRIUM      (107, "Bh", "Bohrium",       "Bohrium",        SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xE00038),
    HASSIUM      (108, "Hs", "Hassium",       "Hassium",        SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xE6002E),
    MEITNERIUM   (109, "Mt", "Meitnerium",    "Meitnerium",     SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xEB0026),
    DARMSTADTIUM (110, "Ds", "Darmstadtium",  "Darmstadtium",   SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xF00022),
    ROENTGENIUM  (111, "Rg", "Roentgenium",   "Roentgenium",    SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xF2001E),
    COPERNICIUM  (112, "Cn", "Copernicium",   "Copernicium",    LIQUID, METAL,    0,        SYNTHETIC,  EXTREME, 0xF5001A),
    NIHONIUM     (113, "Nh", "Nihonium",      "Nihonium",       SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xF70016),
    FLEROVIUM    (114, "Fl", "Flerovium",     "Flerovium",      SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xF90012),
    MOSCOVIUM    (115, "Mc", "Moscovium",     "Moscovium",      SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xFB000E),
    LIVERMORIUM  (116, "Lv", "Livermorium",   "Livermorium",    SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xFC000A),
    TENNESSINE   (117, "Ts", "Tennessine",    "Tenness",        SOLID,  NONMETAL, 0,        SYNTHETIC,  EXTREME, 0xFE0006),
    OGANESSON    (118, "Og", "Oganesson",     "Oganesson",      GAS,    NONMETAL, 0,        SYNTHETIC,  EXTREME, 0xFF0002),
    // Noch unentdeckt: Platzhaltername Ununennium (Uue), erwartet ein Alkalimetall.
    // Im Spiel nur aus dem Oganesson-Brennstab (compat/ic2/FuelRods), Bild ein Fragezeichen.
    UNUNENNIUM   (119, "Uue", "Ununennium",   "Element 119",    SOLID,  METAL,    0,        SYNTHETIC,  EXTREME, 0xFF0000);

    /** Zustand bei Raumtemperatur. Gase und Fluessigkeiten gibt es nur als Fluessigkeit. */
    public enum Phase {
        SOLID, LIQUID, GAS
    }

    /** Metalle (auch Halbmetalle) bekommen Barren; Nichtmetalle nur Staub und Block. */
    public enum Kind {
        METAL, NONMETAL
    }

    public enum Origin {
        VANILLA, ORE, BYPRODUCT, SYNTHETIC, ATMOSPHERE, UNSOURCED
    }

    /**
     * Strahlung nach dem Prinzip von IC2: Dauer der Strahlenkrankheit in Sekunden
     * und deren Staerke (der Verstaerker des IC2-Effekts). Eingeteilt nach der
     * Halbwertszeit des langlebigsten Isotops - je kuerzer, desto staerker.
     */
    public enum Radiation {
        NONE(0, 0),
        /** ueber 100 Mio. Jahre (Th, U) - wie Uran-238 bei IC2 */
        WEAK(10, 90),
        /** 10 000 Jahre bis 100 Mio. Jahre - wie Uran bei IC2 */
        MEDIUM(60, 100),
        /** 1 bis 10 000 Jahre - wie Uran-235 und Plutonium bei IC2 */
        STRONG(150, 100),
        /** unter einem Jahr - wie MOX bei IC2 */
        EXTREME(300, 100);

        /** Dauer in Sekunden */
        public final int seconds;

        /** Verstaerker des IC2-Effekts: Schaden = Verstaerker / 100 + 0,5 je Treffer */
        public final int amplifier;

        Radiation(int seconds, int amplifier) {
            this.seconds = seconds;
            this.amplifier = amplifier;
        }
    }

    private static final Element[] BY_Z = values();
    private static final Map<String, Element> BY_SYMBOL = new HashMap<String, Element>();
    private static final Map<String, Element> BY_NAME = new HashMap<String, Element>();

    /** Andere Schreibweisen im OreDict. milifi traegt seine Sachen unter allen ein. */
    private static final Map<Element, List<String>> ALIASES = new HashMap<Element, List<String>>();

    static {
        alias(ALUMINUM, "Aluminium");
        alias(CESIUM, "Caesium");
        alias(SULFUR, "Sulphur");
        alias(PHOSPHORUS, "Phosphorous");
        alias(CHROMIUM, "Chrome");
        alias(TUNGSTEN, "Wolfram");
        alias(MERCURY, "Quicksilver");
        alias(CARBON, "Graphite");
        for (Element e : BY_Z) {
            BY_SYMBOL.put(e.symbol, e);
            for (String name : e.oreNames()) {
                BY_NAME.put(name, e);
            }
        }
    }

    private static void alias(Element e, String name) {
        List<String> names = new ArrayList<String>();
        names.add(e.oreName);
        names.add(name);
        ALIASES.put(e, Collections.unmodifiableList(names));
    }

    public final int z;
    public final String symbol;

    /** Name im OreDict, englisch: ingot + Scandium */
    public final String oreName;

    /** Deutscher Name - nur fuer die Erzeugung der Sprachdateien. */
    public final String german;

    public final Phase phase;
    public final Kind kind;

    /** Haeufigkeit in der Erdkruste in ppm (CRC) */
    public final double ppm;

    public final Origin origin;
    public final Radiation radiation;

    /** RGB */
    public final int color;

    Element(int z, String symbol, String oreName, String german, Phase phase, Kind kind, double ppm,
            Origin origin, Radiation radiation, int color) {
        this.z = z;
        this.symbol = symbol;
        this.oreName = oreName;
        this.german = german;
        this.phase = phase;
        this.kind = kind;
        this.ppm = ppm;
        this.origin = origin;
        this.radiation = radiation;
        this.color = color;
    }

    /** Kleingeschrieben: Schluessel in den Sprachdateien und Name der Fluessigkeit. */
    public String key() {
        return oreName.toLowerCase(Locale.ROOT);
    }

    /** Alle Schreibweisen im OreDict, die gaengige zuerst. */
    public List<String> oreNames() {
        List<String> names = ALIASES.get(this);
        return names != null ? names : Collections.singletonList(oreName);
    }

    /** Kann milifi es hinzufuegen? Eisen, Gold und Kohlenstoff gibt es immer. */
    public boolean addable() {
        return origin != VANILLA;
    }

    public boolean isFluid() {
        return phase != SOLID;
    }

    public boolean hasIngot() {
        return addable() && phase == SOLID && kind == METAL;
    }

    public boolean hasDust() {
        return addable() && phase == SOLID;
    }

    public boolean hasBlock() {
        return addable() && phase == SOLID;
    }

    public boolean hasOre() {
        return addable() && phase == SOLID && origin == ORE;
    }

    public boolean radioactive() {
        return radiation != NONE;
    }

    /** Ordnungszahl 1 bis 119, sonst null. */
    public static Element byZ(int z) {
        return z >= 1 && z <= BY_Z.length ? BY_Z[z - 1] : null;
    }

    public static Element bySymbol(String symbol) {
        return BY_SYMBOL.get(symbol);
    }

    /** Nach dem Namen im OreDict, auch nach den anderen Schreibweisen: "Aluminium", "Wolfram". */
    public static Element byOreName(String name) {
        return BY_NAME.get(name);
    }
}
