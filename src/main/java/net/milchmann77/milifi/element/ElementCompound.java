package net.milchmann77.milifi.element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Stoffe, die kein Element sind, im Tooltip aber wie eines stehen
 * (client/ElementTooltips) - gelb, ohne Ordnungszahl:
 *
 *   Dilithium  "D"     steht in keinem Periodensystem.
 *   Desh       "DEsH"  Dilithium, Einsteinium und Wasserstoff - so macht es der
 *                      Alloy Smelter von EnderIO (compat/eio/DeshAlloy). Strahlt
 *                      wie sein Einsteinium: Barren, rohes Desh, Stab, Platte ...
 *                      wie ein Barren Einsteinium, ein Block neunfach, Erz gar
 *                      nicht - wie bei den Elementen (ElementRadiation,
 *                      RadioactiveElements, RadiationBlocks). Der Geigerzaehler
 *                      zeigt auf Desh-Erz wie auf Uranerz (RadioactiveOres).
 *
 * Erkannt am OreDict-Namen mit denselben Vorsilben wie die Elemente
 * (gemDilithium, ingotDesh, oreDesh, blockDesh, plateDesh), dazu compressedDesh
 * von Galacticraft - und an den beiden Desh-Sachen von Galacticraft, die nicht
 * im OreDict stehen: rohes Desh und Desh-Stab (item_basic_mars, 0 und 1).
 * Werkzeuge und Ruestung aus Desh nicht - wie bei den Elementen.
 */
public enum ElementCompound {

    DILITHIUM("D", "Dilithium", null),
    DESH("DEsH", "Desh", Element.EINSTEINIUM);

    /** Was im Tooltip steht. */
    public final String formula;

    /** Der Name im OreDict ohne Vorsilbe: gemDilithium, ingotDesh ... */
    public final String oreName;

    /** Was darin strahlt - null, wenn nichts. */
    @Nullable
    public final Element radiates;

    /** Die Grundsachen aus Galacticraft Planets ohne OreDict-Namen: 0 rohes Desh, 1 Desh-Stab. */
    static final String GC_BASIC_MARS = "galacticraftplanets:item_basic_mars";

    /** Je Gegenstand (Item und Metadaten) seine Stoffe. Server und Client fragen gleichzeitig. */
    private static final Map<Long, List<Match>> CACHE = new ConcurrentHashMap<Long, List<Match>>();

    ElementCompound(String formula, String oreName, @Nullable Element radiates) {
        this.formula = formula;
        this.oreName = oreName;
        this.radiates = radiates;
    }

    /** Strahlt er? */
    public boolean radioactive() {
        return radiates != null && radiates.radioactive();
    }

    /** Ein Stoff in einer Form, wie sie ein OreDict-Name nennt. */
    public static final class Match {
        public final ElementCompound compound;

        /** Die Vorsilbe: gem, ingot, ore, block ... - "raw" und "stick" fuer die Sachen ohne OreDict-Namen. */
        public final String prefix;

        Match(ElementCompound compound, String prefix) {
            this.compound = compound;
            this.prefix = prefix;
        }

        public boolean isOre() {
            return prefix.startsWith("ore");
        }

        public boolean isStorageBlock() {
            return "block".equals(prefix);
        }
    }

    /** Der Stoff hinter einem OreDict-Namen, sonst null. */
    @Nullable
    public static Match parse(@Nullable String oreName) {
        if (oreName == null || oreName.isEmpty()) {
            return null;
        }
        for (ElementCompound c : values()) {
            if (oreName.length() <= c.oreName.length() || !oreName.endsWith(c.oreName)) {
                continue;
            }
            String prefix = oreName.substring(0, oreName.length() - c.oreName.length());
            if ("compressed".equals(prefix)) {
                return new Match(c, prefix);
            }
            for (String known : ElementOreDict.PREFIXES) {
                if (known.equals(prefix)) {
                    return new Match(c, prefix);
                }
            }
        }
        return null;
    }

    /** Die Stoffe eines Gegenstands - leer, wenn er keinen hat. */
    public static List<Match> of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Collections.emptyList();
        }
        long key = ((long) Item.getIdFromItem(stack.getItem()) << 16) | (stack.getMetadata() & 0xFFFF);
        List<Match> found = CACHE.get(key);
        if (found == null) {
            found = lookup(stack);
            CACHE.put(key, found);
        }
        return found;
    }

    /** Fuer den Tooltip: welche Stoffe, jeder einmal. */
    public static Set<ElementCompound> compounds(ItemStack stack) {
        List<Match> found = of(stack);
        if (found.isEmpty()) {
            return Collections.emptySet();
        }
        Set<ElementCompound> set = EnumSet.noneOf(ElementCompound.class);
        for (Match m : found) {
            set.add(m.compound);
        }
        return set;
    }

    /** Vergisst, was ueber die Gegenstaende bekannt ist - nach dem Laden der Elemente. */
    public static void clearCache() {
        CACHE.clear();
    }

    private static List<Match> lookup(ItemStack stack) {
        List<Match> found = new ArrayList<Match>(2);
        ResourceLocation name = stack.getItem().getRegistryName();
        if (name != null && GC_BASIC_MARS.equals(name.toString())) {
            if (stack.getMetadata() == 0) {
                found.add(new Match(DESH, "raw"));
            } else if (stack.getMetadata() == 1) {
                found.add(new Match(DESH, "stick"));
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            Match match = parse(OreDictionary.getOreName(id));
            if (match != null) {
                found.add(match);
            }
        }
        return found.isEmpty() ? Collections.<Match>emptyList() : Collections.unmodifiableList(found);
    }
}
