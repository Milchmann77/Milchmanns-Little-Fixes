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
 * Wie die Elemente aussehen. Barren, Staub und Bloecke haben je Element ein
 * eigenes Bild (textures/items/element_ingot_<name>.png, element_dust_<name>,
 * textures/blocks/element_block_<name>) - die Platzhalter sind die alten
 * grauen Vorlagen, fertig eingefaerbt. Welches Bild wohin gehoert, steht in
 * blockstates/element_items.json und element_block_0 bis _7.
 *
 * Nur die Koerner der Erze teilen sich noch eine graue Vorlage, die das Spiel
 * mit der Farbe des Elements einfaerbt. Radioaktive Erze haben ein eigenes
 * Modell, dessen Koerner mit OptiFines Emissive Textures leuchten. Ob etwas
 * radioaktiv ist, steht sonst nur im Tooltip (ElementTooltips).
 */
public final class ElementClient {

    private ElementClient() {
    }

    /** Modelle fuer jede Ordnungszahl - auch fuer die, die gerade nicht aktiv sind (/give). */
    public static void registerModels() {
        for (Element e : Element.values()) {
            if (e.hasIngot()) {
                ModelLoader.setCustomModelResourceLocation(ElementContent.ingot, e.z, itemModel("ingot", e));
            }
            if (e.hasDust()) {
                ModelLoader.setCustomModelResourceLocation(ElementContent.dust, e.z, itemModel("dust", e));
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

    /** Das Modell eines Barrens oder Staubs: eine Variante in blockstates/element_items.json. */
    static ModelResourceLocation itemModel(String form, Element e) {
        return new ModelResourceLocation(Milchmann77Constants.MODID + ":element_items", "type=" + form + "_" + e.key());
    }

    /**
     * Die Farbe zur Ebene 0 - nur noch fuer die Koerner der Erze. Das Gestein
     * bleibt, wie es ist; Barren, Staub und Bloecke bringen ihre Farbe im Bild mit.
     */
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
        Block[] ores = ElementContent.ores;
        mc.getBlockColors().registerBlockColorHandler(blocks, ores);
        for (Block block : ores) {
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
