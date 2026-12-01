package net.milchmann77.milifi.compat.gc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import micdoodle8.mods.galacticraft.api.galaxies.CelestialBody;
import micdoodle8.mods.galacticraft.api.world.EnumAtmosphericGas;
import micdoodle8.mods.galacticraft.api.world.IGalacticraftWorldProvider;
import net.minecraft.world.World;

/**
 * Woraus die Luft der Himmelskoerper besteht - fuer den Gasverfluessiger
 * (GasLiquefierHooks). Volumenanteile, wie die Quellen sie angeben; gerechnet
 * wird im Spiel nur mit dem Verhaeltnis zum haeufigsten Gas, darum ist egal,
 * ob die Summe genau 1 ist.
 *
 * Quellen:
 *   Erde      trockene Luft nach de.wikipedia "Luft" (N2, O2, Ar, Ne, He, Kr,
 *             H2, Xe, Rn), CO2 422 ppm und CH4 1,92 ppm (NOAA, Jahresmittel
 *             2024 bzw. 2023), N2O 336 ppb, CO 0,1 ppm; Wasserdampf 0,4 % als
 *             Mittel der ganzen Atmosphaere (am Boden 1 bis 4 %)
 *   Mars, Venus, Merkur, Mond, Jupiter, Saturn, Uranus, Neptun
 *             NASA Planetary Fact Sheets (NSSDCA, D. R. Williams); Mars mit
 *             den Messungen von Curiosity (SAM). Der Mond in Teilchen je cm3
 *             in der Nacht (Ne-20 und Ne-22, Ar-40 und Ar-36 zusammengezaehlt).
 *   Titan     Huygens GCMS am Boden (Niemann u. a. 2010): N2, CH4 5,65 %,
 *             H2 0,099 %, Ar 34 ppm; CO und Ethan/Ethen aus der Stratosphaere
 *             (Cassini CIRS)
 *   Pluto     New Horizons: CH4 0,3 % (Young u. a. 2018), CO 515 ppm
 *             (Lellouch u. a. 2017), Rest N2
 *   Triton    N2 mit Spuren von CH4 und CO (Voyager 2, Lellouch u. a. 2010) -
 *             die Anteile der Spuren nur ungefaehr
 *   Io        SO2, dazu SO (3-10 %) und NaCl (um 0,3 %, Lellouch 2007)
 *   Europa, Ganymed   duenne O2-Exosphaere (Hall u. a. 1995/1998)
 *   Kallisto  O2 etwa hundertmal so viel wie CO2 (Cunningham u. a. 2015)
 *   Rhea      O2 und CO2 etwa 5 : 2 (Teolis u. a. 2010)
 *   Enceladus Fontaenen nach Cassini INMS (Waite u. a. 2017): H2O, CO2, CH4,
 *             NH3, H2 - jeweils die Mitte der Messbereiche
 *   Ceres     Wasserdampf (Herschel, Kueppers u. a. 2014)
 *
 * Annahmen, wo es keine echten Daten gibt:
 *   erdaehnliche Welten (Aether, Twilight Forest, Lost Cities, Betweenlands
 *             ...): Erdluft
 *   Nether    vulkanisches Gas ohne Wasser (Wasser verdampft dort): CO2, SO2,
 *             CO, H2, HCl, H2S im Verhaeltnis des Gipfelgases des Kilauea
 *             (Gerlach 1993)
 *   End, Phobos, Deimos, Oberon, Titania, Iapetus, Miranda, Eris, Haumea,
 *             Kuiperguertel, Asteroiden, Raumstationen: keine Luft
 *   erfundene Planeten (More Planets, GalaxySpace, Exoplaneten ...): die
 *             Gase, die ihre Mod angibt (Galacticraft: atmosphereComponent),
 *             jedes gleich haeufig
 */
public final class Atmospheres {

    /** Ein Bestandteil: Gas (Schluessel aus LiquefierGases) und sein Anteil. */
    public static final class Part {
        public final String gas;
        public final double share;

        Part(String gas, double share) {
            this.gas = gas;
            this.share = share;
        }
    }

    /** Eine Atmosphaere: woher die Werte kommen (Sprachschluessel) und ihre Teile, das haeufigste zuerst. */
    public static final class Atmosphere {
        public final String body;
        public final List<Part> parts;
        /** Werte gemessen (true) oder angenommen (false). */
        public final boolean measured;

        Atmosphere(String body, List<Part> parts, boolean measured) {
            this.body = body;
            List<Part> sorted = new ArrayList<Part>(parts);
            Collections.sort(sorted, (a, b) -> Double.compare(b.share, a.share));
            this.parts = Collections.unmodifiableList(sorted);
            this.measured = measured;
        }

        /** Der Anteil des haeufigsten Gases. */
        public double maxShare() {
            return parts.isEmpty() ? 0.0D : parts.get(0).share;
        }

        public boolean isEmpty() {
            return parts.isEmpty();
        }
    }

    private static final Map<String, Atmosphere> BODIES = new HashMap<String, Atmosphere>();
    /** Dimension (Name des DimensionType, wie in der Dimensionsliste des Modpacks) -> Himmelskoerper. */
    private static final Map<String, String> DIMENSIONS = new HashMap<String, String>();

    static final String EARTH = "earth";
    static final String NONE = "none";
    static final String DECLARED = "declared";

    static {
        body(EARTH, true,
                "nitrogen", 0.78084, "oxygen", 0.20942, "argon", 0.00934, "water", 0.004,
                "carbondioxide", 422e-6, "neon", 18.18e-6, "helium", 5.24e-6, "methane", 1.92e-6,
                "krypton", 1.14e-6, "hydrogen", 0.55e-6, "nitrousoxide", 0.336e-6, "carbonmonoxide", 0.1e-6,
                "xenon", 0.087e-6, "radon", 6e-20);
        body("mars", true,
                "carbondioxide", 0.951, "nitrogen", 0.0259, "argon", 0.0194, "oxygen", 0.0016,
                "carbonmonoxide", 0.0006, "water", 210e-6, "nitricoxide", 100e-6, "neon", 2.5e-6,
                "krypton", 0.3e-6, "xenon", 0.08e-6);
        body("venus", true,
                "carbondioxide", 0.965, "nitrogen", 0.035, "sulfurdioxide", 150e-6, "argon", 70e-6,
                "water", 20e-6, "carbonmonoxide", 17e-6, "helium", 12e-6, "neon", 7e-6);
        body("mercury", true,
                "oxygen", 0.42, "sodium", 0.29, "hydrogen", 0.22, "helium", 0.06, "potassium", 0.005);
        // Teilchen je cm3 in der Nacht
        body("moon", true,
                "neon", 45000, "helium", 40000, "hydrogen", 35000, "argon", 32000,
                "methane", 1000, "ammonia", 1000, "carbondioxide", 1000);
        body("jupiter", true,
                "hydrogen", 0.898, "helium", 0.102, "methane", 3000e-6, "ammonia", 260e-6,
                "hydrogendeuteride", 28e-6, "ethane", 5.8e-6, "water", 4e-6);
        body("saturn", true,
                "hydrogen", 0.963, "helium", 0.0325, "methane", 4500e-6, "ammonia", 125e-6,
                "hydrogendeuteride", 110e-6, "ethane", 7e-6);
        body("uranus", true,
                "hydrogen", 0.825, "helium", 0.152, "methane", 0.023, "hydrogendeuteride", 148e-6);
        body("neptune", true,
                "hydrogen", 0.80, "helium", 0.19, "methane", 0.015, "hydrogendeuteride", 192e-6, "ethane", 1.5e-6);
        body("titan", true,
                "nitrogen", 0.942, "methane", 0.0565, "hydrogen", 0.00099, "carbonmonoxide", 47e-6,
                "argon", 34.1e-6, "ethane", 10e-6, "ethene", 0.15e-6);
        body("pluto", true,
                "nitrogen", 1.0 - 0.003 - 515e-6, "methane", 0.003, "carbonmonoxide", 515e-6);
        body("triton", true,
                "nitrogen", 0.9997, "methane", 2e-4, "carbonmonoxide", 1e-4);
        body("io", true,
                "sulfurdioxide", 0.90, "sulfurmonoxide", 0.06, "sodiumchloride", 0.003);
        body("europa", true, "oxygen", 1.0);
        body("ganymede", true, "oxygen", 1.0);
        body("callisto", true, "oxygen", 1.0, "carbondioxide", 0.01);
        body("rhea", true, "oxygen", 5.0, "carbondioxide", 2.0);
        body("enceladus", true,
                "water", 0.975, "hydrogen", 0.009, "ammonia", 0.0085, "carbondioxide", 0.0055, "methane", 0.002);
        body("ceres", true, "water", 1.0);
        // Annahme: Gipfelgas des Kilauea ohne Wasser (Mol-%)
        body("nether", false,
                "carbondioxide", 48.9, "sulfurdioxide", 11.8, "carbonmonoxide", 1.51, "hydrogen", 0.49,
                "hydrogenchloride", 0.08, "hydrogensulfide", 0.04);
        body(NONE, false);

        // Die Dimensionen aus Revelation++ (Name des DimensionType)
        dims(EARTH, "overworld", "Aether", "limbo", "private_pockets", "public_pockets", "dungeon_pockets",
                "lostcities", "simplevoidworld", "betweenlands", "tartarus", "MINING_WORLD", "SPHERE_WORLD",
                "Wyvern Skylands", "Deep Dark", "ExtraUtils2_Quarry_Dim", "Spectre", "Storage Cell", "twilight_forest");
        dims("nether", "Nether", "the_nether");
        dims(NONE, "the_end", "planet.asteroids", "planet.Eris", "planet.haumea", "planet.kuiperbelt",
                "moon.deimosEP", "moon.phobosEP", "moon.phobos", "moon.oberonEP", "moon.titaniaEP", "moon.iapetusEP",
                "moon.miranda");
        dims("mercury", "planet.MercuryEP", "planet.mercury");
        dims("ceres", "planet.CeresEP", "planet.ceres");
        dims("jupiter", "planet.JupiterEP");
        dims("saturn", "planet.SaturnEP");
        dims("uranus", "planet.UranusEP");
        dims("neptune", "planet.NeptuneEP");
        dims("pluto", "planet.PlutoEP", "planet.pluto");
        dims("mars", "planet.mars");
        dims("venus", "planet.venus");
        dims("moon", "moon.moon");
        dims("triton", "moon.tritonEP", "moon.triton");
        dims("europa", "moon.europaEP", "moon.europa");
        dims("io", "moon.ioEP", "moon.io");
        dims("callisto", "moon.callistoEP", "moon.callisto");
        dims("ganymede", "moon.ganymedeEP", "moon.ganymede");
        dims("rhea", "moon.rheaEP");
        dims("titan", "moon.titanEP", "moon.titan");
        dims("enceladus", "moon.enceladus");
    }

    private Atmospheres() {
    }

    private static void body(String key, boolean measured, Object... pairs) {
        List<Part> parts = new ArrayList<Part>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            parts.add(new Part((String) pairs[i], ((Number) pairs[i + 1]).doubleValue()));
        }
        BODIES.put(key, new Atmosphere(key, parts, measured));
    }

    private static void dims(String body, String... names) {
        for (String name : names) {
            DIMENSIONS.put(name, body);
        }
    }

    /** Die Luft dieser Welt. */
    public static Atmosphere of(World world) {
        String dimension = world.provider.getDimensionType().getName();
        String body = DIMENSIONS.get(dimension);
        if (body != null) {
            return BODIES.get(body);
        }
        if (world.provider instanceof IGalacticraftWorldProvider) {
            return declared((IGalacticraftWorldProvider) world.provider);
        }
        if (world.provider.isNether()) {
            return BODIES.get("nether");
        }
        return BODIES.get(EARTH);
    }

    private static final Map<String, Atmosphere> DECLARED_CACHE = new LinkedHashMap<String, Atmosphere>();

    /** Erfundene Welten: die Gase, die ihre Mod angibt, jedes gleich haeufig. */
    static Atmosphere declared(IGalacticraftWorldProvider provider) {
        CelestialBody body = provider.getCelestialBody();
        String name = body == null ? "space" : body.getName();
        Atmosphere known = DECLARED_CACHE.get(name);
        if (known != null) {
            return known;
        }
        List<Part> parts = new ArrayList<Part>();
        if (body != null && body.atmosphere != null && body.atmosphere.composition != null) {
            for (EnumAtmosphericGas gas : body.atmosphere.composition) {
                String key = gcGas(gas);
                if (key != null) {
                    parts.add(new Part(key, 1.0D));
                }
            }
        }
        Atmosphere atmosphere = new Atmosphere(DECLARED + ":" + name, parts, false);
        DECLARED_CACHE.put(name, atmosphere);
        return atmosphere;
    }

    static String gcGas(EnumAtmosphericGas gas) {
        switch (gas) {
            case NITROGEN:
                return "nitrogen";
            case OXYGEN:
                return "oxygen";
            case CO2:
                return "carbondioxide";
            case WATER:
                return "water";
            case METHANE:
                return "methane";
            case HYDROGEN:
                return "hydrogen";
            case HELIUM:
                return "helium";
            case ARGON:
                return "argon";
            default:
                return null;
        }
    }
}
