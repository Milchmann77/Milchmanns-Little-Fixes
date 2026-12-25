package net.milchmann77.milifi.compat.te;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cofh.thermalexpansion.util.managers.machine.CentrifugeManager;
import cofh.thermalexpansion.util.managers.machine.FurnaceManager;
import cofh.thermalexpansion.util.managers.machine.PulverizerManager;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.ElementSetup;
import net.milchmann77.milifi.element.Minerals;
import net.milchmann77.milifi.element.Minerals.Mineral;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Mineralien im Zentrifugalseparator von Thermal Expansion in ihre Elemente zerlegen: ein Kristall (oder Staub) ist
 * eine Formeleinheit, je Atom eines festen Elements ein Staub (gibt es keinen, das Stueck oder der Kristall des
 * Modpacks: Silicium als itemSilicon), je Atom eines Gases 1000 mB. Anglesit PbSO4 gibt also 1 Blei- und
 * 1 Schwefelstaub und 4000 mB Sauerstoff.
 * <p>
 * Sauerstoff kommt in Thermals Tank, ein anderes Gas in milifis zweiten (CentrifugeExtras) - so wechseln Mineralien mit
 * und ohne Sauerstoff, ohne dass ein Tank im Weg ist. Bis zu sechs feste Elemente: vier auf Thermals Plaetzen, zwei auf
 * milifis. Elemente, die es im Modpack nur als Barren gibt (Magnesium), bekommen milifis Staub (ElementSetup.addDust),
 * dazu im Pulverizer Barren -> Staub und im Redstone Furnace Staub -> Barren.
 * <p>
 * Was schon ein Rezept in der Zentrifuge hat, bleibt, wie es ist. Fehlt ein Element (oder die Maschine ist nicht
 * umgebaut und das Rezept braucht mehr, als Thermal kann), faellt das Mineral weg - nie halb. Alles steht im Log. Erst
 * in milifis postInit, nach den Elementen. Nur laden, wenn Thermal Expansion da ist. Welche Mineralien es gibt und
 * woraus sie bestehen, steht in element/Minerals - die Kompressoren von Galacticraft setzen sie wieder zusammen.
 */
public final class CentrifugeMinerals {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So viel ist ein Atom eines Gases. */
    static final int GAS_UNIT = Minerals.GAS_UNIT;
    /** Energie je angefangene drei Atome (Thermals Grundwert fuer ein Rezept). */
    static final int ENERGY_PER_3_ATOMS = CentrifugeManager.DEFAULT_ENERGY;

    /** Energie fuer einen Durchgang: Thermals 2000 RF je angefangene drei Atome. */
    public static int energy(Mineral mineral) {
        return ENERGY_PER_3_ATOMS * Math.max(1, (mineral.atoms() + 2) / 3);
    }

    /** Was aus einem Mineral wird, fertig fuer die Zentrifuge. */
    public static final class Split {
        public final Mineral mineral;
        public final List<ItemStack> inputs;
        public final List<ItemStack> outputs;
        @Nullable
        public final FluidStack first;
        @Nullable
        public final FluidStack second;

        Split(Mineral mineral, List<ItemStack> inputs, List<ItemStack> outputs, @Nullable FluidStack first,
                @Nullable FluidStack second) {
            this.mineral = mineral;
            this.inputs = inputs;
            this.outputs = outputs;
            this.first = first;
            this.second = second;
        }
    }

    /** Die Mineralien, die es in dieser Partie gibt - fuer JEI. */
    private static final List<Split> REGISTERED = new ArrayList<>();

    private CentrifugeMinerals() {
    }

    public static List<Split> registered() {
        return Collections.unmodifiableList(REGISTERED);
    }

    /** postInit: alle Mineralien, die es gibt, als Rezepte. */
    public static void register() {
        REGISTERED.clear();
        // Die umgebaute Maschine hat die Plaetze 6 und 7 immer - die Seiten sollen sie auch dann kennen.
        boolean patched = CentrifugeExtras.patched();
        if (patched) {
            CentrifugeExtras.extendConfigs();
        }
        if (!Milchmann77ConfigHandler.centrifugeMinerals) {
            LOG.info("Zentrifuge: Mineralien zerlegen ist in der Config abgeschaltet.");
            return;
        }
        if (!patched) {
            LOG.warn("Zentrifuge: nicht umgebaut - nur Mineralien, die mit vier Ausgaben und einem Tank von 4000 mB "
                    + "auskommen.");
        }
        int recipes = 0;
        List<String> skipped = new ArrayList<>();
        for (Mineral mineral : Minerals.ALL) {
            List<ItemStack> inputs = Minerals.forms(mineral);
            if (inputs.isEmpty()) {
                skipped.add(mineral.name + " (nicht im Modpack)");
                continue;
            }
            Split split = split(mineral, inputs);
            if (split == null) {
                skipped.add(mineral.name + " (Element fehlt)");
                continue;
            }
            List<ItemStack> used = new ArrayList<>();
            for (ItemStack input : inputs) {
                if (CentrifugeManager.recipeExists(input)) {
                    LOG.info("Zentrifuge: {} ({}) hat schon ein Rezept - bleibt.", input.getItem().getRegistryName(),
                            input.getMetadata());
                    continue;
                }
                if (CentrifugeExtras.addRecipe(energy(mineral), input, split.outputs, split.first,
                        split.second) != null) {
                    used.add(input);
                    recipes++;
                }
            }
            if (used.isEmpty()) {
                skipped.add(mineral.name + (patched ? " (schon belegt)" : " (braucht den Umbau)"));
            } else {
                REGISTERED.add(new Split(mineral, used, split.outputs, split.first, split.second));
                LOG.info("Zentrifuge: {} {} -> {} ({} RF, {} Eingang/Eingaenge).", mineral.name, mineral.formula,
                        describe(split), energy(mineral), used.size());
            }
        }
        LOG.info("Zentrifuge: {} Mineralien mit {} Rezepten zerlegen{}.", REGISTERED.size(), recipes,
                skipped.isEmpty() ? "" : "; ohne: " + String.join(", ", skipped));
    }

    /**
     * Ausgaben und Fluessigkeiten eines Minerals - null, wenn ein Element fehlt oder es mehr braucht, als die Maschine
     * hat (sechs feste Elemente, zwei Gase).
     */
    @Nullable
    static Split split(Mineral mineral, List<ItemStack> inputs) {
        List<ItemStack> outputs = new ArrayList<>();
        FluidStack oxygen = null;
        List<FluidStack> gases = new ArrayList<>();
        for (Map.Entry<Element, Integer> atom : mineral.atoms.entrySet()) {
            Element e = atom.getKey();
            int count = atom.getValue();
            Fluid fluid = Minerals.fluidFor(e);
            if (fluid != null) {
                FluidStack stack = new FluidStack(fluid, GAS_UNIT * count);
                if (e == Element.OXYGEN) {
                    oxygen = stack;
                } else {
                    gases.add(stack);
                }
                continue;
            }
            ItemStack item = solid(e, count);
            if (item.isEmpty()) {
                LOG.info("Zentrifuge: {} fuer {} gibt es im Modpack nicht.", e.oreName, mineral.name);
                return null;
            }
            outputs.add(item);
        }
        int fluids = gases.size() + (oxygen != null ? 1 : 0);
        if (outputs.size() > CentrifugeExtras.THERMAL_OUTPUTS + CentrifugeExtras.EXTRA_SLOTS || fluids > 2) {
            LOG.warn("Zentrifuge: {} hat zu viele Elemente fuer die Maschine.", mineral.name);
            return null;
        }
        FluidStack first = oxygen;
        FluidStack second = null;
        if (first == null && !gases.isEmpty()) {
            // Ohne Sauerstoff bleibt Thermals Tank frei - ausser es gibt nichts Festes (dann nimmt Thermal das
            // Rezept nur mit Fluessigkeit) oder zwei andere Gase.
            if (outputs.isEmpty() || gases.size() > 1) {
                first = gases.remove(0);
            }
        }
        if (!gases.isEmpty()) {
            second = gases.get(0);
        }
        return new Split(mineral, inputs, outputs, first, second);
    }

    /**
     * Ein festes Element als Gegenstand: Staub, sonst das Stueck oder der Kristall des Modpacks. Gibt es das Element
     * nur als Barren (oder gar nicht), kommt milifis Staub dazu, wenn milifi einen hat - sonst der Barren.
     */
    static ItemStack solid(Element e, int count) {
        if (!hasOre(e, "dust") && !hasOre(e, "item") && !hasOre(e, "gem") && ElementSetup.addDust(e)) {
            ItemStack dust = ElementContent.stack(e, ElementForm.DUST, 1);
            dustRecipes(e, dust);
        }
        for (String prefix : PREFERRED) {
            for (String name : e.oreNames()) {
                for (ItemStack stack : OreDictionary.getOres(prefix + name, false)) {
                    ItemStack copy = stack.copy();
                    if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                        copy.setItemDamage(0);
                    }
                    copy.setCount(1);
                    // nur, was wirklich dieses Element ist - keine Leine unter "lead"
                    if (ElementUnits.of(copy) == e) {
                        copy.setCount(count);
                        return copy;
                    }
                }
            }
        }
        return ElementUnits.item(e, count);
    }

    /** In dieser Reihenfolge kommt ein festes Element heraus, sonst wie beim Schwerionenbeschleuniger. */
    static final String[] PREFERRED = {"dust", "item", "gem"};

    /** Gibt es das Element im OreDict unter prefix (dustX, itemX, gemX), unter irgendeiner Schreibweise? */
    static boolean hasOre(Element e, String prefix) {
        for (String name : e.oreNames()) {
            if (!OreDictionary.getOres(prefix + name, false).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Fuer milifis neuen Staub: Pulverizer Barren -> Staub, Redstone Furnace Staub -> Barren, wo noch keins ist. */
    static void dustRecipes(Element e, ItemStack dust) {
        for (String name : e.oreNames()) {
            for (ItemStack stack : OreDictionary.getOres("ingot" + name, false)) {
                ItemStack ingot = stack.copy();
                if (ingot.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                    ingot.setItemDamage(0);
                }
                ingot.setCount(1);
                if (!PulverizerManager.recipeExists(ingot)) {
                    PulverizerManager.addRecipe(2000, ingot, dust.copy());
                }
            }
        }
        ItemStack ingot = firstIngot(e);
        if (!ingot.isEmpty() && !FurnaceManager.recipeExists(dust, false)) {
            FurnaceManager.addRecipe(1500, dust, ingot);
        }
    }

    private static ItemStack firstIngot(Element e) {
        for (String name : e.oreNames()) {
            for (ItemStack stack : OreDictionary.getOres("ingot" + name, false)) {
                ItemStack copy = stack.copy();
                if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                    copy.setItemDamage(0);
                }
                copy.setCount(1);
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Fuer das Log: "1 dust_lead, 1 dust_sulfur, 4000 mB oxygen". */
    static String describe(Split split) {
        List<String> parts = new ArrayList<>();
        for (ItemStack out : split.outputs) {
            parts.add(out.getCount() + " " + out.getItem().getRegistryName() + (out.getHasSubtypes()
                    ? ":" + out.getMetadata() : ""));
        }
        for (FluidStack fluid : new FluidStack[] {split.first, split.second}) {
            if (fluid != null) {
                parts.add(String.format(Locale.ROOT, "%d mB %s%s", fluid.amount, fluid.getFluid().getName(),
                        fluid == split.second ? " (zweiter Tank)" : ""));
            }
        }
        return String.join(", ", parts);
    }
}
