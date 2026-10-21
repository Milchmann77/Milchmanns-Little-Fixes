package net.milchmann77.milifi.element;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.registries.IForgeRegistry;

/**
 * Die Gegenstaende und Bloecke der Elemente. Angelegt werden immer alle, aktiv
 * sind nur die fehlenden (siehe Elements).
 */
public final class ElementContent {

    /** element_block_0 bis _7: Ordnungszahlen 0 bis 127 */
    public static final int STORAGE_GROUPS = (Element.values().length >> 4) + 1;

    /** element_ore_0 bis zum letzten mit einem Erz (Uran, 92) */
    public static final int ORE_GROUPS = oreGroups();

    public static ItemElement ingot;
    public static ItemElement dust;
    public static BlockElementStorage[] storage;
    public static BlockElementOre[] ores;

    private ElementContent() {
    }

    private static int oreGroups() {
        int last = 0;
        for (Element e : Element.values()) {
            if (e.hasOre()) {
                last = Math.max(last, e.z >> 4);
            }
        }
        return last + 1;
    }

    public static void registerBlocks(IForgeRegistry<Block> registry) {
        storage = new BlockElementStorage[STORAGE_GROUPS];
        for (int group = 0; group < STORAGE_GROUPS; group++) {
            storage[group] = new BlockElementStorage(group);
            registry.register(storage[group]);
        }
        ores = new BlockElementOre[ORE_GROUPS];
        for (int group = 0; group < ORE_GROUPS; group++) {
            ores[group] = new BlockElementOre(group);
            registry.register(ores[group]);
        }
    }

    public static void registerItems(IForgeRegistry<Item> registry) {
        ingot = new ItemElement(ElementForm.INGOT);
        dust = new ItemElement(ElementForm.DUST);
        registry.register(ingot);
        registry.register(dust);
        for (BlockElement block : storage) {
            registry.register(new ItemBlockElement(block));
        }
        for (BlockElement block : ores) {
            registry.register(new ItemBlockElement(block));
        }
    }

    /** Der Block, der dieses Element in dieser Form traegt (Block oder Erz). */
    public static BlockElement block(Element e, ElementForm form) {
        if (form == ElementForm.BLOCK) {
            return storage[e.z >> 4];
        }
        if (form == ElementForm.ORE) {
            return ores[e.z >> 4];
        }
        throw new IllegalArgumentException(form + " ist kein Block");
    }

    /** Das Element in dieser Form - leer, wenn es die Form nicht hat. */
    public static ItemStack stack(Element e, ElementForm form, int count) {
        if (!form.has(e)) {
            return ItemStack.EMPTY;
        }
        switch (form) {
            case INGOT:
                return new ItemStack(ingot, count, e.z);
            case DUST:
                return new ItemStack(dust, count, e.z);
            default:
                return new ItemStack(block(e, form), count, e.z & 15);
        }
    }

    /** Alle Bloecke der Elemente. */
    public static BlockElement[] blocks() {
        BlockElement[] all = new BlockElement[storage.length + ores.length];
        System.arraycopy(storage, 0, all, 0, storage.length);
        System.arraycopy(ores, 0, all, storage.length, ores.length);
        return all;
    }
}
