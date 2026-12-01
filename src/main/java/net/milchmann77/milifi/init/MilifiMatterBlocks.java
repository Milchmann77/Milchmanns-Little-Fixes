package net.milchmann77.milifi.init;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.block.BlockMatter;
import net.milchmann77.milifi.item.matter.MatterTier;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Bloecke aus den Materien von ProjectEX - je Materie einer, aus vier
 * Materie-Items und wieder zurueck (Rezepte in assets/milifi/recipes,
 * <stufe>_matter_block.json und <stufe>_matter_block_back.json).
 *
 * Nur mit ProjectEX: ohne seine Materien gaebe es kein Rezept und keinen
 * Grund fuer die Bloecke. Registry-Namen: milifi:magenta_matter_block bis
 * milifi:fading_matter_block.
 */
public final class MilifiMatterBlocks {

    private static final List<BlockMatter> BLOCKS = build();

    private MilifiMatterBlocks() {
    }

    /** Gibt es die Bloecke in diesem Spiel? */
    public static boolean enabled() {
        return Loader.isModLoaded("projectex");
    }

    private static List<BlockMatter> build() {
        List<BlockMatter> blocks = new ArrayList<BlockMatter>();
        if (!enabled()) {
            return Collections.unmodifiableList(blocks);
        }
        for (MatterTier tier : MatterTier.values()) {
            BlockMatter block = new BlockMatter(tier);
            String name = tier.id() + "_matter_block";
            block.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, name));
            block.setUnlocalizedName(name);
            blocks.add(block);
        }
        return Collections.unmodifiableList(blocks);
    }

    /** Alle Bloecke, von Magenta bis Fading. Leer ohne ProjectEX. */
    public static List<BlockMatter> all() {
        return BLOCKS;
    }

    public static Block[] array() {
        return BLOCKS.toArray(new Block[BLOCKS.size()]);
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (BlockMatter block : BLOCKS) {
            event.getRegistry().register(block);
        }
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (BlockMatter block : BLOCKS) {
            event.getRegistry().register(new ItemBlock(block).setRegistryName(block.getRegistryName()));
        }
    }
}
