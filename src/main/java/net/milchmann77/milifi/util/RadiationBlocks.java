package net.milchmann77.milifi.util;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementCompound;
import net.milchmann77.milifi.element.ElementOreDict;
import net.milchmann77.milifi.element.ElementRadiation;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Welche gesetzten Bloecke strahlen: die Bloecke der radioaktiven Elemente
 * (blockUranium, blockThorium ... jeder Mod, ueber das OreDict) - neunmal so
 * stark wie ein Barren, wie im Inventar - und gesetzte Fluessigkeiten wie
 * Radon. Erze nie (siehe ElementRadiation).
 *
 * Wie bei RadioactiveOres eine unveraenderliche Tabelle Block -> Dosis, beim
 * ersten Gebrauch gebaut: Geigerzaehler und Strahlung sehen tausende Bloecke
 * je Tick an, die allermeisten sind nicht darin. Dazu das Element, fuer das
 * Symbol, das der Geigerzaehler vom Block schweben laesst (element).
 */
public final class RadiationBlocks {

    private static volatile Map<Block, Entry> snapshot;

    /** Was ein Block abgibt: fuer alle Metadaten gleich, oder je Metadaten - und von welchem Element. */
    static final class Entry {
        Dose any = Dose.NONE;
        @Nullable
        Element anyElement;
        final Map<Integer, Dose> byMeta = new HashMap<Integer, Dose>();
        final Map<Integer, Element> elementByMeta = new HashMap<Integer, Element>();

        Dose get(int meta, int dropped) {
            Dose dose = any;
            Dose a = byMeta.get(meta);
            if (a != null) {
                dose = dose.max(a);
            }
            Dose b = byMeta.get(dropped);
            if (b != null) {
                dose = dose.max(b);
            }
            return dose;
        }

        /** Das Element zur Dosis aus get - das der staerksten. */
        @Nullable
        Element element(int meta, int dropped) {
            Dose dose = any;
            Element e = anyElement;
            Dose a = byMeta.get(meta);
            if (a != null && dose.max(a) != dose) {
                dose = a;
                e = elementByMeta.get(meta);
            }
            Dose b = byMeta.get(dropped);
            if (b != null && dose.max(b) != dose) {
                e = elementByMeta.get(dropped);
            }
            return e;
        }

        void any(Dose dose, Element e) {
            Dose before = any;
            any = any.max(dose);
            if (any != before || anyElement == null) {
                anyElement = e;
            }
        }

        void meta(int meta, Dose dose, Element e) {
            Dose before = byMeta.get(meta);
            Dose now = before == null ? dose : before.max(dose);
            byMeta.put(meta, now);
            if (now != before) {
                elementByMeta.put(meta, e);
            }
        }
    }

    private RadiationBlocks() {
    }

    /** Was dieser Block gesetzt abgibt - meist nichts. */
    public static Dose dose(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.AIR) {
            return Dose.NONE;
        }
        Entry entry = blocks().get(block);
        if (entry == null) {
            return Dose.NONE;
        }
        if (entry.byMeta.isEmpty()) {
            return entry.any;
        }
        return entry.get(block.getMetaFromState(state) & 0xFFFF, block.damageDropped(state) & 0xFFFF);
    }

    /** Von welchem radioaktiven Element dieser Block ist - null, wenn er nicht strahlt. */
    @Nullable
    public static Element element(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.AIR) {
            return null;
        }
        Entry entry = blocks().get(block);
        if (entry == null) {
            return null;
        }
        if (entry.byMeta.isEmpty()) {
            return entry.anyElement;
        }
        return entry.element(block.getMetaFromState(state) & 0xFFFF, block.damageDropped(state) & 0xFFFF);
    }

    /** Neu aufbauen lassen - etwa nachdem milifi seine Elemente ins OreDict geschrieben hat. */
    public static void reset() {
        snapshot = null;
    }

    private static Map<Block, Entry> blocks() {
        Map<Block, Entry> current = snapshot;
        if (current == null) {
            current = build();
            snapshot = current;
        }
        return current;
    }

    static Map<Block, Entry> build() {
        Map<Block, Entry> found = new IdentityHashMap<Block, Entry>();
        for (String name : OreDictionary.getOreNames()) {
            // Manche Mods hinterlassen Luecken (null) in der Namensliste - parse gibt dann null.
            ElementOreDict.Match match = ElementOreDict.parse(name);
            Element element = match != null && match.isStorageBlock() && match.element.radioactive() ? match.element : null;
            if (element == null) {
                ElementCompound.Match compound = ElementCompound.parse(name);   // Desh-Block: sein Einsteinium
                if (compound != null && compound.isStorageBlock() && compound.compound.radioactive()) {
                    element = compound.compound.radiates;
                }
            }
            if (element == null) {
                continue;
            }
            Dose dose = ElementRadiation.dose(element, true);
            for (ItemStack stack : OreDictionary.getOres(name, false)) {
                Block block = Block.getBlockFromItem(stack.getItem());
                if (block == Blocks.AIR) {
                    continue;
                }
                Entry entry = entry(found, block);
                int meta = stack.getMetadata();
                if (meta == OreDictionary.WILDCARD_VALUE) {
                    entry.any(dose, element);
                } else {
                    entry.meta(meta, dose, element);
                }
            }
        }
        for (Block block : ForgeRegistries.BLOCKS) {
            if (block instanceof IFluidBlock) {
                try {
                    Fluid fluid = ((IFluidBlock) block).getFluid();
                    Element e = fluid == null ? null : ElementOreDict.fluid(fluid.getName());
                    if (e != null && e.radioactive()) {
                        entry(found, block).any(ElementRadiation.dose(e, false), e);
                    }
                } catch (RuntimeException | LinkageError ex) {
                    // ein Fluessigkeitsblock, der sich nicht fragen laesst - dann eben nicht
                }
            }
        }
        return found;
    }

    private static Entry entry(Map<Block, Entry> found, Block block) {
        Entry entry = found.get(block);
        if (entry == null) {
            entry = new Entry();
            found.put(block, entry);
        }
        return entry;
    }
}
