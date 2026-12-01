package net.milchmann77.milifi.util;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementCompound;
import net.milchmann77.milifi.element.ElementOreDict;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Welche Bloecke radioaktive Erze sind - fuer den Geigerzaehler.
 *
 * Gefunden werden sie ueber das Ore Dictionary: jedes Erz (ore..., oreNether...,
 * oreEnd...) eines radioaktiven Elements aus milifis Tabelle - Uran, Thorium,
 * Plutonium, Radium ... -, egal von welcher Mod, dazu die Namen aus der Config
 * samt ihren Nether- und End-Varianten (Yellorit aus Extreme Reactors ist kein
 * echtes Element). Die Liste entsteht beim ersten Gebrauch, dann steht das Ore
 * Dictionary laengst fest, und wird neu gebaut, wenn sich die Config aendert.
 *
 * Der Geigerzaehler fragt zehntausende Bloecke je Tick; deshalb ist die Liste
 * eine unveraenderliche Tabelle Block -> Metadaten, die ohne Sperre gelesen wird.
 */
public final class RadioactiveOres {

    /** Steht fuer "alle Metadaten" (Ore-Dictionary-Eintrag mit Wildcard). */
    private static final BitSet ALL = new BitSet();

    private static volatile Snapshot snapshot;

    /** Die Tabelle und die Config-Liste, aus der sie entstand. */
    private static final class Snapshot {
        final String[] from;
        final Map<Block, BitSet> blocks;

        Snapshot(String[] from, Map<Block, BitSet> blocks) {
            this.from = from;
            this.blocks = blocks;
        }
    }

    private RadioactiveOres() {
    }

    /** Ist das ein radioaktives Erz? */
    public static boolean is(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.AIR) {
            return false;
        }
        BitSet metas = blocks().get(block);
        if (metas == null) {
            return false;
        }
        if (metas == ALL) {
            return true;
        }
        return metas.get(block.getMetaFromState(state) & 0xFFFF) || metas.get(block.damageDropped(state) & 0xFFFF);
    }

    /** Neu aufbauen lassen, etwa nachdem eine Mod spaet noch Erze eingetragen hat. */
    public static void reset() {
        snapshot = null;
        ELEMENTS.clear();
    }

    /** Steht fuer "kein Element" in ELEMENTS (Erze aus der Config wie Yellorit). */
    private static final Object NO_ELEMENT = new Object();

    /** Je Blockzustand sein Element - der Geigerzaehler fragt fuer jedes gefundene Erz. */
    private static final Map<IBlockState, Object> ELEMENTS = new ConcurrentHashMap<IBlockState, Object>();

    /**
     * Das radioaktive Element dieses Erzes (Uran, Thorium ...) - nach seinen
     * OreDict-Namen. null, wenn es keins ist oder nur aus der Config kommt
     * (Yellorit ist kein echtes Element).
     */
    @Nullable
    public static Element element(IBlockState state) {
        Object known = ELEMENTS.get(state);
        if (known == null) {
            Element found = null;
            if (is(state)) {
                Block block = state.getBlock();
                ItemStack stack = new ItemStack(block, 1, block.damageDropped(state));
                if (!stack.isEmpty()) {
                    for (int id : OreDictionary.getOreIDs(stack)) {
                        ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
                        if (match != null && match.isOre() && match.element.radioactive()) {
                            found = match.element;
                            break;
                        }
                        ElementCompound.Match compound = ElementCompound.parse(OreDictionary.getOreName(id));
                        if (compound != null && compound.isOre() && compound.compound.radioactive()) {
                            found = compound.compound.radiates;   // Desh-Erz: sein Einsteinium
                            break;
                        }
                    }
                }
            }
            known = found == null ? NO_ELEMENT : found;
            ELEMENTS.put(state, known);
        }
        return known instanceof Element ? (Element) known : null;
    }

    private static Map<Block, BitSet> blocks() {
        String[] config = Milchmann77ConfigHandler.geigerExtraOres;
        Snapshot current = snapshot;
        if (current == null || current.from != config) {
            // Die Config-Felder bekommen bei einer Aenderung ein neues Array.
            current = new Snapshot(config, build(config));
            snapshot = current;
        }
        return current.blocks;
    }

    private static Map<Block, BitSet> build(@Nullable String[] extra) {
        Map<Block, BitSet> found = new IdentityHashMap<Block, BitSet>();
        for (String name : OreDictionary.getOreNames()) {
            // Manche Mods hinterlassen Luecken (null) in der Namensliste des OreDicts.
            if (name == null || name.isEmpty() || !radioactiveOreName(name, extra)) {
                continue;
            }
            for (ItemStack stack : OreDictionary.getOres(name, false)) {
                Block block = Block.getBlockFromItem(stack.getItem());
                if (block == Blocks.AIR) {
                    continue;
                }
                int meta = stack.getMetadata();
                if (meta == OreDictionary.WILDCARD_VALUE) {
                    found.put(block, ALL);
                    continue;
                }
                BitSet metas = found.get(block);
                if (metas == ALL) {
                    continue;
                }
                if (metas == null) {
                    metas = new BitSet();
                    found.put(block, metas);
                }
                metas.set(meta & 0xFFFF);
            }
        }
        return found;
    }

    /** oreUranium, oreNetherThorium ... oder ein Name aus der Config (auch als oreNether/oreEnd). */
    static boolean radioactiveOreName(@Nullable String name, @Nullable String[] extra) {
        if (name == null) {
            return false;
        }
        if (extra != null) {
            String plain = plainOre(name);
            for (String entry : extra) {
                if (entry == null) {
                    continue;
                }
                String wanted = entry.trim();
                if (!wanted.isEmpty() && (name.equals(wanted) || wanted.equals(plain))) {
                    return true;
                }
            }
        }
        if (!name.startsWith("ore")) {
            return false;
        }
        ElementOreDict.Match match = ElementOreDict.parse(name);
        if (match != null && match.isOre() && match.element.radioactive()) {
            return true;
        }
        ElementCompound.Match compound = ElementCompound.parse(name);
        return compound != null && compound.isOre() && compound.compound.radioactive();
    }

    /** oreNetherX und oreEndX -> oreX; alles andere -> null. */
    @Nullable
    static String plainOre(@Nullable String name) {
        if (name == null) {
            return null;
        }
        if (name.length() > 9 && name.startsWith("oreNether") && Character.isUpperCase(name.charAt(9))) {
            return "ore" + name.substring(9);
        }
        if (name.length() > 6 && name.startsWith("oreEnd") && Character.isUpperCase(name.charAt(6))) {
            return "ore" + name.substring(6);
        }
        return null;
    }
}
