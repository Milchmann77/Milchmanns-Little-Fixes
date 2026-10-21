package net.milchmann77.milifi.client;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.element.BlockElement;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.element.ElementFluids;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.color.IBlockColor;
import net.minecraft.client.renderer.color.IItemColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Wie die Elemente aussehen. Alle teilen sich wenige graue Vorlagen - Barren,
 * Staub, Block, Erz -, eingefaerbt mit der Farbe des Elements. Ob etwas
 * radioaktiv ist, steht nur im Tooltip (ElementTooltips).
 */
public final class ElementClient {

    private ElementClient() {
    }

    /** Modelle fuer jede Ordnungszahl - auch fuer die, die gerade nicht aktiv sind (/give). */
    public static void registerModels() {
        ModelResourceLocation ingot = new ModelResourceLocation(Milchmann77Constants.MODID + ":element_ingot", "inventory");
        ModelResourceLocation dust = new ModelResourceLocation(Milchmann77Constants.MODID + ":element_dust", "inventory");
        for (Element e : Element.values()) {
            if (e.hasIngot()) {
                ModelLoader.setCustomModelResourceLocation(ElementContent.ingot, e.z, ingot);
            }
            if (e.hasDust()) {
                ModelLoader.setCustomModelResourceLocation(ElementContent.dust, e.z, dust);
            }
        }
        for (BlockElement block : ElementContent.blocks()) {
            Item item = Item.getItemFromBlock(block);
            for (int meta = 0; meta < 16; meta++) {
                ModelLoader.setCustomModelResourceLocation(item, meta,
                        new ModelResourceLocation(block.getRegistryName(), "element=" + meta));
            }
        }
    }

    /** Die Farbe zur Ebene 0 - die Vorlage. Das Gestein der Erze bleibt, wie es ist. */
    public static void registerColors() {
        IItemColor items = new IItemColor() {
            @Override
            public int colorMultiplier(ItemStack stack, int tintIndex) {
                if (tintIndex != 0 || !(stack.getItem() instanceof IElementItem)) {
                    return -1;
                }
                Element e = ((IElementItem) stack.getItem()).element(stack);
                return e != null ? e.color : -1;
            }
        };
        IBlockColor blocks = new IBlockColor() {
            @Override
            public int colorMultiplier(IBlockState state, IBlockAccess world, BlockPos pos, int tintIndex) {
                if (tintIndex != 0 || !(state.getBlock() instanceof BlockElement)) {
                    return -1;
                }
                Element e = ((BlockElement) state.getBlock()).element(state);
                return e != null ? e.color : -1;
            }
        };
        Minecraft mc = Minecraft.getMinecraft();
        mc.getItemColors().registerItemColorHandler(items, ElementContent.ingot, ElementContent.dust);
        Block[] all = ElementContent.blocks();
        mc.getBlockColors().registerBlockColorHandler(blocks, all);
        for (Block block : all) {
            mc.getItemColors().registerItemColorHandler(items, Item.getItemFromBlock(block));
        }
    }

    /** Die Bilder der Gase und Fluessigkeiten - Tanks und Eimer zeichnen sie in der Farbe des Elements. */
    @SubscribeEvent
    public static void onTextureStitch(TextureStitchEvent.Pre event) {
        event.getMap().registerSprite(ElementFluids.GAS_STILL);
        event.getMap().registerSprite(ElementFluids.GAS_FLOW);
        event.getMap().registerSprite(ElementFluids.LIQUID_STILL);
        event.getMap().registerSprite(ElementFluids.LIQUID_FLOW);
    }

    /** Fuer Tests: die Form eines Gegenstands. */
    static ElementForm form(ItemStack stack) {
        return stack.getItem() instanceof IElementItem ? ((IElementItem) stack.getItem()).form(stack) : null;
    }
}
