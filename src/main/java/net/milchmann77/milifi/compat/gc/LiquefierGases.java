package net.milchmann77.milifi.compat.gc;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Loader;

/**
 * Die Gase der Atmosphaeren und was der Gasverfluessiger aus ihnen macht.
 *
 * Wie es herauskommt, in dieser Reihenfolge (die erste, die es im Modpack gibt):
 *   1. als Fluessigkeit, die nicht gasfoermig ist - fluessiger Stickstoff,
 *      fluessiges Argon, Wasser, liquidethene ...
 *   2. als Mekanism-Gas
 *   3. als gasfoermige Fluessigkeit (Neon, Helium, Kohlenstoffdioxid ...)
 * Gibt es nichts davon (Kohlenmonoxid, Ammoniak ...), steht das Gas grau in der
 * Liste und laesst sich nicht waehlen.
 */
public final class LiquefierGases {

    /** Was herauskommt: eine Fluessigkeit oder ein Mekanism-Gas (nach Namen). */
    public static final class Output {
        @Nullable
        public final Fluid fluid;
        @Nullable
        public final String gas;

        Output(@Nullable Fluid fluid, @Nullable String gas) {
            this.fluid = fluid;
            this.gas = gas;
        }

        public boolean isGas() {
            return gas != null;
        }
    }

    /** Ein Gas: Formel fuer die Liste, Kandidaten fuer die Ausgabe. */
    public static final class Gas {
        public final String key;
        public final String formula;
        final String[] liquids;
        final String[] mekanism;
        final String[] gaseous;

        Gas(String key, String formula, String[] liquids, String[] mekanism, String[] gaseous) {
            this.key = key;
            this.formula = formula;
            this.liquids = liquids;
            this.mekanism = mekanism;
            this.gaseous = gaseous;
        }

        /** Sprachschluessel des Namens: milifi.gas.<key> */
        public String nameKey() {
            return "milifi.gas." + key;
        }
    }

    private static final Map<String, Gas> GASES = new HashMap<String, Gas>();
    private static final Map<String, Output> RESOLVED = new HashMap<String, Output>();
    private static final Output NOTHING = new Output(null, null);

    static {
        gas("nitrogen", "N2", a("liquidnitrogen", "nitrogen_fluid", "liquid_nitrogen"), a(), a("nitrogen"));
        gas("oxygen", "O2", a("liquidoxygen", "liquid_oxygen"), a("oxygen"), a("oxygen"));
        gas("argon", "Ar", a("liquidargon", "liquid_argon"), a(), a("argon"));
        gas("carbondioxide", "CO2", a("liquidcarbondioxide", "liquid_carbon_dioxide"), a("carbondioxide"),
                a("carbondioxide", "carbon_dioxide"));
        gas("water", "H2O", a("water"), a("water"), a("steam"));
        gas("neon", "Ne", a("liquidneon"), a(), a("neon"));
        gas("helium", "He", a("liquidhelium"), a("helium"), a("helium", "helium_gas"));
        gas("methane", "CH4", a("liquidmethane", "methane_fluid", "liquid_methane"), a("methane"), a("methane"));
        gas("krypton", "Kr", a("liquidkrypton"), a(), a("krypton"));
        gas("hydrogen", "H2", a("liquidhydrogen", "liquid_hydrogen"), a("hydrogen"), a("hydrogen", "ic2hydrogen"));
        gas("xenon", "Xe", a("liquidxenon"), a(), a("xenon"));
        gas("radon", "Rn", a("liquidradon"), a(), a("radon"));
        gas("sulfurdioxide", "SO2", a("liquidsulfurdioxide"), a("sulfurdioxide"), a("sulfurdioxide"));
        gas("sodium", "Na", a("liquidsodium"), a("sodium"), a());
        gas("potassium", "K", a("liquidpotassium"), a("potassium"), a());
        gas("ethane", "C2H6", a("liquidethane"), a("ethane"), a("ethane"));
        gas("ethene", "C2H4", a("liquidethene"), a("ethene"), a("ethene", "ethylene"));
        gas("hydrogenchloride", "HCl", a("liquidhydrogenchloride"), a("hydrogenchloride"), a("hydrogenchloride"));
        gas("hydrogendeuteride", "HD", a("liquiddeuterium"), a("deuterium"), a("deuterium"));
        gas("carbonmonoxide", "CO", a("liquidcarbonmonoxide"), a("carbonmonoxide"), a("carbonmonoxide"));
        gas("nitrousoxide", "N2O", a("liquidnitrousoxide"), a("nitrousoxide"), a("nitrousoxide"));
        gas("nitricoxide", "NO", a(), a("nitricoxide"), a("nitricoxide"));
        gas("ammonia", "NH3", a("liquidammonia", "ammonia"), a("ammonia"), a("ammonia_gas"));
        gas("hydrogensulfide", "H2S", a("liquidhydrogensulfide"), a("hydrogensulfide"), a("hydrogensulfide"));
        gas("sulfurmonoxide", "SO", a(), a(), a());
        gas("sodiumchloride", "NaCl", a(), a("brine"), a());
    }

    private LiquefierGases() {
    }

    private static String[] a(String... names) {
        return names;
    }

    private static void gas(String key, String formula, String[] liquids, String[] mekanism, String[] gaseous) {
        GASES.put(key, new Gas(key, formula, liquids, mekanism, gaseous));
    }

    @Nullable
    public static Gas get(String key) {
        return GASES.get(key);
    }

    /**
     * Was aus dem Gas wird - null, wenn es im Modpack nichts dafuer gibt.
     * Beim ersten Mal gesucht; dann stehen alle Fluessigkeiten und Gase fest.
     */
    @Nullable
    public static Output output(String key) {
        Output known = RESOLVED.get(key);
        if (known == null) {
            known = resolve(GASES.get(key));
            RESOLVED.put(key, known);
        }
        return known == NOTHING ? null : known;
    }

    private static Output resolve(@Nullable Gas gas) {
        if (gas == null) {
            return NOTHING;
        }
        for (String name : gas.liquids) {
            Fluid fluid = FluidRegistry.getFluid(name);
            if (fluid != null && !fluid.isGaseous()) {
                return new Output(fluid, null);
            }
        }
        if (Loader.isModLoaded("mekanism")) {
            for (String name : gas.mekanism) {
                if (MekanismGases.exists(name)) {
                    return new Output(null, name);
                }
            }
        }
        for (String name : gas.gaseous) {
            Fluid fluid = FluidRegistry.getFluid(name);
            if (fluid != null) {
                return new Output(fluid, null);
            }
        }
        return NOTHING;
    }

    /** Welches Gas eine Fluessigkeit ist, die per Rohr hereinkommt - null: keins der Liste. */
    @Nullable
    public static String gasOfFluid(@Nullable Fluid fluid) {
        if (fluid == null) {
            return null;
        }
        String name = fluid.getName();
        for (Gas gas : GASES.values()) {
            for (String[] names : new String[][] {gas.gaseous, gas.liquids}) {
                for (String candidate : names) {
                    if (candidate.equals(name)) {
                        return gas.key;
                    }
                }
            }
        }
        return null;
    }
}
