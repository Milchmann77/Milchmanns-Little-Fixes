package net.milchmann77.milifi.element;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.milchmann77.milifi.accelerator.ElementUnits;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Die Mineralien, die milifi kennt: Name und Formel, die Gegenstaende, die es sind, und die Atome einer Formeleinheit.
 * Die Zentrifuge von Thermal Expansion zerlegt sie in ihre Elemente (compat/te/CentrifugeMinerals), die Kompressoren
 * von Galacticraft setzen sie wieder zusammen (compat/gc/MineralCompression). Ein Kristall (oder Staub) ist eine
 * Formeleinheit, ein festes Element je Atom ein Staub (Barren, Stueck, Kristall), ein Gas je Atom 1000 mB.
 * <p>
 * Braucht keine andere Mod - welche Mineralien es in einer Partie gibt, zeigt erst forms().
 */
public final class Minerals {

    /** So viel ist ein Atom eines Gases (oder einer Fluessigkeit). */
    public static final int GAS_UNIT = ElementUnits.FLUID_UNIT;

    /** Ein Mineral: Name und Formel fuer Log und JEI, die Gegenstaende (OreDict- oder Registry-Namen) und die Atome. */
    public static final class Mineral {
        public final String name;
        public final String formula;
        /** "ore:gemRuby" oder "modid:item[:meta]" - die erste ist die Hauptform. */
        final String[] inputs;
        /** Element und Anzahl der Atome, in der Reihenfolge der Formel. */
        public final Map<Element, Integer> atoms;

        Mineral(String name, String formula, String[] inputs, Object... atoms) {
            this.name = name;
            this.formula = formula;
            this.inputs = inputs;
            Map<Element, Integer> map = new LinkedHashMap<>();
            for (int i = 0; i < atoms.length; i += 2) {
                map.put((Element) atoms[i], (Integer) atoms[i + 1]);
            }
            this.atoms = Collections.unmodifiableMap(map);
        }

        /** Atome der Formeleinheit. */
        public int atoms() {
            int sum = 0;
            for (int n : this.atoms.values()) {
                sum += n;
            }
            return sum;
        }

        /** Die Namen der Gegenstaende, wie sie in der Liste stehen ("ore:gemQuartz", "galaxyspace:gs_basic:3"). */
        public List<String> inputNames() {
            return Collections.unmodifiableList(Arrays.asList(this.inputs));
        }
    }

    /** Alle Mineralien, die milifi kennt - ob es sie im Modpack gibt, zeigt forms(). */
    public static final List<Mineral> ALL = Collections.unmodifiableList(Arrays.asList(
            new Mineral("Anglesit", "PbSO4", in("bigreactors:mineralanglesite"),
                    Element.LEAD, 1, Element.SULFUR, 1, Element.OXYGEN, 4),
            new Mineral("Benitoit", "BaTiSi3O9", in("bigreactors:mineralbenitoite"),
                    Element.BARIUM, 1, Element.TITANIUM, 1, Element.SILICON, 3, Element.OXYGEN, 9),
            new Mineral("Rubin", "Al2O3", in("ore:gemRuby"),
                    Element.ALUMINUM, 2, Element.OXYGEN, 3),
            new Mineral("Saphir", "Al2O3", in("ore:gemSapphire", "galacticraftcore:item_basic_moon:2"),
                    Element.ALUMINUM, 2, Element.OXYGEN, 3),
            new Mineral("Peridot", "Mg2SiO4", in("ore:gemPeridot"),
                    Element.MAGNESIUM, 2, Element.SILICON, 1, Element.OXYGEN, 4),
            new Mineral("Smaragd und Aquamarin (Beryll)", "Be3Al2Si6O18",
                    in("ore:gemEmerald", "ore:dustEmerald", "ore:gemAquamarine"),
                    Element.BERYLLIUM, 3, Element.ALUMINUM, 2, Element.SILICON, 6, Element.OXYGEN, 18),
            new Mineral("Quarz", "SiO2", in("ore:gemQuartz", "ore:dustQuartz", "ore:dustNetherQuartz",
                    "ore:dustSiliconDioxide", "ore:gemAmethyst", "ore:gemQuartzBlack"),
                    Element.SILICON, 1, Element.OXYGEN, 2),
            new Mineral("Zinnober", "HgS", in("ore:crystalCinnabar", "ore:itemCinnabar"),
                    Element.MERCURY, 1, Element.SULFUR, 1),
            new Mineral("Salz", "NaCl", in("ore:dustSalt", "ore:itemSalt"),
                    Element.SODIUM, 1, Element.CHLORINE, 1),
            new Mineral("Dolomit", "CaMg(CO3)2", in("galaxyspace:gs_basic:3", "galaxyspace:gs_basic:4"),
                    Element.CALCIUM, 1, Element.MAGNESIUM, 1, Element.CARBON, 2, Element.OXYGEN, 6),
            new Mineral("Haematit", "Fe2O3", in("galaxyspace:gs_basic:6"),
                    Element.IRON, 2, Element.OXYGEN, 3),
            new Mineral("Pottasche", "K2CO3", in("extraplanets:potash_shards"),
                    Element.POTASSIUM, 2, Element.CARBON, 1, Element.OXYGEN, 3),
            new Mineral("Kalkstein", "CaCO3", in("thebetweenlands:items_misc:27"),
                    Element.CALCIUM, 1, Element.CARBON, 1, Element.OXYGEN, 3),
            new Mineral("Malachit", "Cu2CO3(OH)2", in("ore:gemMalachite"),
                    Element.COPPER, 2, Element.CARBON, 1, Element.OXYGEN, 5, Element.HYDROGEN, 2),
            new Mineral("Topas", "Al2SiO4F2", in("ore:gemTopaz"),
                    Element.ALUMINUM, 2, Element.SILICON, 1, Element.OXYGEN, 4, Element.FLUORINE, 2),
            new Mineral("Tansanit", "Ca2Al3Si3O12(OH)", in("ore:gemTanzanite"),
                    Element.CALCIUM, 2, Element.ALUMINUM, 3, Element.SILICON, 3, Element.OXYGEN, 13,
                    Element.HYDROGEN, 1),
            new Mineral("Apatit", "Ca5(PO4)3F", in("ore:gemApatite"),
                    Element.CALCIUM, 5, Element.PHOSPHORUS, 3, Element.OXYGEN, 12, Element.FLUORINE, 1),
            new Mineral("Salpeter", "KNO3", in("ore:dustSaltpeter"),
                    Element.POTASSIUM, 1, Element.NITROGEN, 1, Element.OXYGEN, 3),
            new Mineral("Glimmer (Muskovit)", "KAl3Si3O10(OH)2", in("environmentaltech:mica"),
                    Element.POTASSIUM, 1, Element.ALUMINUM, 3, Element.SILICON, 3, Element.OXYGEN, 12,
                    Element.HYDROGEN, 2),
            new Mineral("Lapislazuli (Lasurit)", "Na6Ca2Al6Si6O24(SO4)S", in("ore:gemLapis", "ore:dustLapis"),
                    Element.SODIUM, 6, Element.CALCIUM, 2, Element.ALUMINUM, 6, Element.SILICON, 6,
                    Element.SULFUR, 2, Element.OXYGEN, 28)));

    private Minerals() {
    }

    private static String[] in(String... inputs) {
        return inputs;
    }

    /**
     * Die Gegenstaende eines Minerals: alle der OreDict- und Registry-Namen, jeder nur einmal (Joker-Metadaten auf 0),
     * in der Reihenfolge der Liste - der erste ist die Hauptform. Leer, wenn es das Mineral im Modpack nicht gibt.
     */
    public static List<ItemStack> forms(Mineral mineral) {
        List<ItemStack> found = new ArrayList<>();
        for (String input : mineral.inputs) {
            if (input.startsWith("ore:")) {
                for (ItemStack stack : OreDictionary.getOres(input.substring(4), false)) {
                    add(found, stack);
                }
            } else {
                String[] parts = input.split(":");
                Item item = Item.REGISTRY.getObject(new ResourceLocation(parts[0], parts[1]));
                if (item != null) {
                    add(found, new ItemStack(item, 1, parts.length > 2 ? Integer.parseInt(parts[2]) : 0));
                }
            }
        }
        return found;
    }

    private static void add(List<ItemStack> found, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack copy = stack.copy();
        if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
            copy.setItemDamage(0);
        }
        copy.setCount(1);
        for (ItemStack known : found) {
            if (known.getItem() == copy.getItem() && known.getMetadata() == copy.getMetadata()) {
                return;
            }
        }
        found.add(copy);
    }

    /**
     * Ist der Gegenstand eine Form des Minerals? Nach den Namen der Liste: im OreDict (auch unter Joker-Metadaten)
     * oder genau der Registry-Name mit den Metadaten.
     */
    public static boolean isForm(Mineral mineral, ItemStack stack) {
        return stack != null && !stack.isEmpty() && isForm(mineral, stack, oreNames(stack));
    }

    /** Das Mineral, dessen Form der Gegenstand ist - das erste der Liste; null, wenn er keins ist. */
    @Nullable
    public static Mineral formOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        List<String> ores = oreNames(stack);
        for (Mineral mineral : ALL) {
            if (isForm(mineral, stack, ores)) {
                return mineral;
            }
        }
        return null;
    }

    /** Die OreDict-Namen des Gegenstands - nur lesen: getOreID wuerde fehlende Namen anlegen. */
    private static List<String> oreNames(ItemStack stack) {
        int[] ids = OreDictionary.getOreIDs(stack);
        List<String> names = new ArrayList<>(ids.length);
        for (int id : ids) {
            names.add(OreDictionary.getOreName(id));
        }
        return names;
    }

    private static boolean isForm(Mineral mineral, ItemStack stack, List<String> ores) {
        for (String input : mineral.inputs) {
            if (input.startsWith("ore:")) {
                if (ores.contains(input.substring(4))) {
                    return true;
                }
                continue;
            }
            String[] parts = input.split(":");
            ResourceLocation name = stack.getItem().getRegistryName();
            int meta = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            if (name != null && name.getResourceDomain().equals(parts[0])
                    && name.getResourcePath().equals(parts[1]) && stack.getMetadata() == meta) {
                return true;
            }
        }
        return false;
    }

    /**
     * Die Fluessigkeit eines Gases (oder von Quecksilber): wie beim Schwerionenbeschleuniger, sonst jede, deren Name
     * das Element meint (nitrogen_fluid von ExtraPlanets), nach dem Alphabet. null fuer feste Elemente und wenn es
     * keine gibt - dann ist das Element ein Gegenstand (Quecksilber als ingotMercury).
     */
    @Nullable
    public static Fluid fluidFor(Element e) {
        if (!ElementUnits.fluid(e)) {
            return null;
        }
        Fluid fluid = ElementUnits.fluidOf(e);
        if (fluid != null) {
            return fluid;
        }
        List<String> names = new ArrayList<>(FluidRegistry.getRegisteredFluids().keySet());
        Collections.sort(names);
        for (String name : names) {
            if (ElementOreDict.fluid(name) == e) {
                return FluidRegistry.getFluid(name);
            }
        }
        return null;
    }
}
