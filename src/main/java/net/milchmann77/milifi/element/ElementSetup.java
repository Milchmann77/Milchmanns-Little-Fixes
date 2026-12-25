package net.milchmann77.milifi.element;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Laedt die Elemente: findet heraus, was fehlt, und fuegt genau das hinzu -
 * OreDict, Rezepte, Fluessigkeiten, Thermal Expansion, Erze in der Welt.
 *
 * Laeuft in postInit. milifi laedt nach allen anderen Mods (dependencies =
 * "after:*" in Milifi), damit bis dahin jede Mod ihre Elemente eingetragen hat.
 * Was dabei herauskommt, steht im Log und in config/milifi-elemente.txt.
 */
public final class ElementSetup {

    static final Logger LOG = LogManager.getLogger("milifi");

    public static final String REPORT = "milifi-elemente.txt";

    private ElementSetup() {
    }

    public static void postInit(File configDir) {
        if (!Milchmann77ConfigHandler.elementsEnabled) {
            Elements.set(Collections.<Element>emptySet(), Collections.<Element, String>emptyMap());
            LOG.info("Elemente: in der Config abgeschaltet - milifi fuegt keine hinzu.");
            OreTakeover.activate(OreBalance.setup(configDir, LOG, OreTakeover.configured(),
                    OreTakeover.overworldLike(LOG)).takeover, LOG);
            return;
        }
        Set<String> oreNames = new HashSet<String>();
        for (String name : OreDictionary.getOreNames()) {
            if (!OreDictionary.getOres(name, false).isEmpty()) {
                oreNames.add(name);
            }
        }
        Map<Element, String> present = ElementPresence.detect(oreNames, FluidRegistry.getRegisteredFluids().keySet(),
                symbols(Milchmann77ConfigHandler.elementsPresent), symbols(Milchmann77ConfigHandler.elementsMissing));
        List<Element> active = new ArrayList<Element>();
        for (Element e : Element.values()) {
            if (e.addable() && !present.containsKey(e)) {
                active.add(e);
            }
        }
        Elements.set(active, present);

        for (Element e : active) {
            registerOreDict(e);
            if (e.isFluid()) {
                ElementFluids.register(e);
            }
        }
        if (Loader.isModLoaded("cofhcore")) {
            tellCofh(active);
        }
        ElementRecipes.register(active);

        Map<Element, ElementByproducts.Slot> byproducts = Collections.emptyMap();
        if (Loader.isModLoaded("thermalexpansion")) {
            try {
                byproducts = net.milchmann77.milifi.compat.ThermalElements.register(active, LOG);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Elemente: Die Rezepte fuer Thermal Expansion liessen sich nicht anlegen.", e);
            }
        } else {
            LOG.info("Elemente: ohne Thermal Expansion gibt es keine Nebenprodukte.");
        }

        List<Element> ores = new ArrayList<Element>();
        for (Element e : active) {
            if (e.hasOre()) {
                ores.add(e);
            }
        }
        // nach dem OreDict der Elemente: auch milifis Erze gehoeren zur Erzverteilung
        OreBalance.Result balance = OreBalance.setup(configDir, LOG, OreTakeover.configured(),
                OreTakeover.overworldLike(LOG));
        OreTakeover.activate(balance.takeover, LOG);
        OreGeneration worldgen = worldgen(configDir, ores, balance.elements, balance.overworldLike);
        ElementRadiation.clearCache();
        ElementToxicity.clearCache();
        report(configDir, present, active, byproducts, worldgen);
    }

    /** Wie die Erze in die Welt kommen - und wer die Adern legt (null: niemand). */
    static final class OreGeneration {
        final String description;
        final ElementWorldGen.Placer placer;
        /** Elemente, deren Erze in der Oberwelt aus der Erzverteilung kommen */
        Set<Element> balanced = Collections.emptySet();

        OreGeneration(String description, ElementWorldGen.Placer placer) {
            this.description = description;
            this.placer = placer;
        }
    }

    /** Symbole aus der Config ("Ne", "rn") - Unbekanntes wird gemeldet und uebergangen. */
    static Set<Element> symbols(String[] list) {
        Set<Element> set = EnumSet.noneOf(Element.class);
        if (list == null) {
            return set;
        }
        for (String entry : list) {
            if (entry == null || entry.trim().isEmpty()) {
                continue;
            }
            String s = entry.trim();
            Element e = Element.bySymbol(s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT));
            if (e == null) {
                LOG.warn("Elemente: \"{}\" in der Config ist kein Elementsymbol.", entry);
            } else {
                set.add(e);
            }
        }
        return set;
    }

    /** Barren, Staub, Block und Erz ins OreDict - unter allen Schreibweisen des Elements. */
    static void registerOreDict(Element e) {
        forEachOreName(e, OreDictionary::registerOre);
    }

    /**
     * Fuer ein Element, das es im Modpack gibt, aber nicht als Staub (Magnesium: nur Erz und Barren):
     * milifis Staub dazu - im OreDict (auch bei CoFH Core), im Kreativmenue und in JEI, und im Ofen
     * Staub -> Barren des Modpacks, wenn es einen gibt. Fuer die Zentrifuge (compat/te/CentrifugeMinerals).
     * false, wenn milifi das Element nicht als Staub hat oder es ohnehin hinzufuegt.
     */
    public static boolean addDust(Element e) {
        if (!e.hasDust() || Elements.isActive(e) || Elements.hasExtraDust(e)) {
            return false;
        }
        ItemStack dust = ElementContent.stack(e, ElementForm.DUST, 1);
        boolean cofh = Loader.isModLoaded("cofhcore");
        for (String name : e.oreNames()) {
            OreDictionary.registerOre(ElementForm.DUST.prefix + name, dust);
            if (cofh) {
                try {
                    net.milchmann77.milifi.compat.CofhOreDictionary.register(ElementForm.DUST.prefix + name, dust);
                } catch (RuntimeException | LinkageError ex) {
                    cofh = false;
                }
            }
        }
        Elements.addDust(e);
        ItemStack ingot = firstIngot(e);
        boolean smelt = !ingot.isEmpty() && net.minecraft.item.crafting.FurnaceRecipes.instance()
                .getSmeltingResult(dust).isEmpty();
        if (smelt) {
            GameRegistry.addSmelting(dust, ingot, 0.0F);
        }
        LOG.info("Elemente: {} gibt es im Modpack nicht als Staub - milifis Staub kommt dazu{}.", e.oreName,
                smelt ? ", im Ofen wird er zu " + ingot.getItem().getRegistryName() : "");
        return true;
    }

    /** Der erste Barren des Elements im OreDict, egal von wem - sonst leer. */
    static ItemStack firstIngot(Element e) {
        for (String name : e.oreNames()) {
            for (ItemStack stack : OreDictionary.getOres(ElementForm.INGOT.prefix + name, false)) {
                if (!stack.isEmpty()) {
                    ItemStack copy = stack.copy();
                    if (copy.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                        copy.setItemDamage(0);
                    }
                    copy.setCount(1);
                    return copy;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Jeder OreDict-Eintrag eines Elements: Name (Vorsilbe und Schreibweise) und Gegenstand. */
    static void forEachOreName(Element e, BiConsumer<String, ItemStack> action) {
        for (ElementForm form : ElementForm.values()) {
            if (!form.has(e)) {
                continue;
            }
            ItemStack stack = ElementContent.stack(e, form, 1);
            for (String name : e.oreNames()) {
                action.accept(form.prefix + name, stack);
            }
        }
    }

    /**
     * Dieselben Eintraege fuer CoFH Core, das sich das OreDict schon vor
     * milifis postInit abgeschrieben hat - sonst waeren milifis Erze fuer
     * Thermal Expansion bis zum Betreten einer Welt keine Erze, und JEI liesse
     * sie in den Augment-Reitern weg. Siehe compat.CofhOreDictionary.
     */
    static void tellCofh(Collection<Element> active) {
        try {
            for (Element e : active) {
                forEachOreName(e, net.milchmann77.milifi.compat.CofhOreDictionary::register);
            }
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("Elemente: CoFH Core liess sich das OreDict nicht nachtragen - in JEI fehlen milifis Erze "
                    + "dann in den Augment-Reitern von Thermal Expansion.", ex);
        }
    }

    /**
     * Erze ueber CoFH World, sonst selbst.
     *
     * @param overworldLike Dimensionen, in denen die Erze von balanced wie in der
     *                      Oberwelt aus der Erzverteilung kommen
     */
    private static OreGeneration worldgen(File configDir, final List<Element> ores, Set<Element> balanced,
                                          Set<Integer> overworldLike) {
        String mode = String.valueOf(Milchmann77ConfigHandler.elementOreGeneration).trim().toLowerCase(Locale.ROOT);
        if (ores.isEmpty()) {
            return new OreGeneration("keine Erze noetig", null);
        }
        if ("off".equals(mode)) {
            return new OreGeneration("abgeschaltet", null);
        }
        boolean cofh = Loader.isModLoaded("cofhworld");
        if (cofh && !"milifi".equals(mode)) {
            File dir = new File(configDir, "cofh" + File.separator + "world");
            boolean written = ElementWorldGen.writeCofhWorld(dir, ores, LOG, balanced, overworldLike);
            OreGeneration generation = new OreGeneration("CoFH World (" + new File(dir, ElementWorldGen.FILE_NAME)
                    + (written ? "" : ", selbst gepflegt") + ")", ElementWorldGen.Placer.COFH_WORLD);
            generation.balanced = balanced;
            return generation;
        }
        if ("cofhworld".equals(mode)) {
            LOG.warn("Elemente: CoFH World ist eingestellt, aber nicht geladen - milifi legt die Erze selbst an.");
        }
        GameRegistry.registerWorldGenerator(new ElementWorldGen.Generator(ores,
                e -> ElementContent.block(e, ElementForm.ORE).stateOf(e)), 10);
        return new OreGeneration("milifi selbst", ElementWorldGen.Placer.MINECRAFT);
    }

    private static void report(File configDir, Map<Element, String> present, List<Element> active,
                               Map<Element, ElementByproducts.Slot> byproducts, OreGeneration worldgen) {
        List<String> lines = new ArrayList<String>();
        lines.add("Chemische Elemente in Milchmanns Little Fixes - bei jedem Start neu geschrieben.");
        lines.add("");
        lines.add("Vorhanden (" + present.size() + "), mit dem Fund, an dem milifi es erkannt hat:");
        for (Element e : Element.values()) {
            String evidence = present.get(e);
            if (evidence != null) {
                lines.add(String.format(Locale.ROOT, "  %3d %-2s %-14s %s%s", e.z, e.symbol, e.oreName, evidence,
                        source(evidence)));
            }
        }
        lines.add("");
        lines.add("Von milifi hinzugefuegt (" + active.size() + "):");
        for (Element e : active) {
            String how;
            if (e.isFluid()) {
                how = "Fluessigkeit" + (e.origin == Element.Origin.ATMOSPHERE ? " (spaeter aus dem Luftzerleger)" : "");
            } else if (e.hasOre() && worldgen.placer == null) {
                how = "Erz - in der Welt abgeschaltet";
            } else if (e.hasOre()) {
                ElementWorldGen.Vein vein = ElementWorldGen.vein(e, worldgen.placer);
                how = String.format(Locale.ROOT, "Erz: %d %s zu %d%s, y %d-%d, im Mittel %s%s",
                        vein.count, vein.count == 1 ? "Ader" : "Adern", vein.size,
                        vein.chunkChance > 1 ? " in jedem " + vein.chunkChance + ". Chunk" : " je Chunk",
                        ElementWorldGen.MIN_Y, ElementWorldGen.MAX_Y,
                        ElementWorldGen.describe(vein.blocksPerChunk(worldgen.placer)),
                        worldgen.balanced.contains(e) ? " - in der Oberwelt ueber " + OreBalance.LIST : "");
            } else if (e.origin == Element.Origin.BYPRODUCT) {
                ElementByproducts.Slot slot = byproducts.get(e);
                how = slot != null ? "Nebenprodukt aus " + slot + ", " + ElementByproducts.chance(e, slot.machine) + " %"
                        : "Nebenprodukt - noch ohne Wirt";
            } else if (e.origin == Element.Origin.SYNTHETIC) {
                how = "nur kuenstlich (spaeter: Fusionsreaktor)";
            } else {
                how = "noch ohne Quelle";
            }
            lines.add(String.format(Locale.ROOT, "  %3d %-2s %-14s %s%s", e.z, e.symbol, e.oreName, how,
                    e.radioactive() ? ", radioaktiv" : ""));
        }
        lines.add("");
        lines.add("Erze: " + worldgen.description);
        for (String line : lines) {
            LOG.info("Elemente: {}", line);
        }
        try {
            Writer writer = Files.newBufferedWriter(new File(configDir, REPORT).toPath(), StandardCharsets.UTF_8);
            try {
                for (String line : lines) {
                    writer.write(line);
                    writer.write(System.lineSeparator());
                }
            } finally {
                writer.close();
            }
        } catch (IOException e) {
            LOG.warn("Elemente: {} laesst sich nicht schreiben.", REPORT, e);
        }
    }

    /** Welche Mod den Fund liefert: " (thermalfoundation)". */
    private static String source(String evidence) {
        try {
            if (evidence.startsWith("Fluessigkeit ")) {
                Fluid fluid = FluidRegistry.getFluid(evidence.substring("Fluessigkeit ".length()));
                String name = fluid != null ? FluidRegistry.getDefaultFluidName(fluid) : null;
                return name != null && name.contains(":") ? " (" + name.substring(0, name.indexOf(':')) + ")" : "";
            }
            NonNullList<ItemStack> ores = OreDictionary.getOres(evidence, false);
            if (!ores.isEmpty() && ores.get(0).getItem().getRegistryName() != null) {
                return " (" + ores.get(0).getItem().getRegistryName().getResourceDomain() + ")";
            }
        } catch (RuntimeException e) {
            // nur fuer den Bericht
        }
        return "";
    }

    /** Fuer Tests: die Elemente, die bei diesen Funden hinzukaemen. */
    static List<Element> missing(Collection<String> oreNames, Collection<String> fluids) {
        Map<Element, String> present = ElementPresence.detect(oreNames, fluids,
                EnumSet.noneOf(Element.class), EnumSet.noneOf(Element.class));
        List<Element> active = new ArrayList<Element>();
        for (Element e : Element.values()) {
            if (e.addable() && !present.containsKey(e)) {
                active.add(e);
            }
        }
        return active;
    }
}
