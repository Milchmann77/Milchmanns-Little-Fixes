package net.milchmann77.milifi.client.config;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import org.apache.logging.log4j.LogManager;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemModelMesher;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Symbole des Einstellungsmenues: "modid:item[:meta]", mehrere durch Komma getrennt - das
 * erste Item, das es gibt und das ein Modell hat, wird gezeichnet. Fehlen alle, ist es ein
 * Blatt Papier.
 *
 * Ohne Modell zeichnet Minecraft das lila-schwarze Fehlermuster - etwa fuer ein Element mit
 * Metadaten 0 (die Elemente haben Modelle nur fuer ihre Ordnungszahlen). Dann nimmt es das
 * erste Unter-Item desselben Items mit Modell (wie im Kreativ-Inventar), sonst die naechste
 * Angabe.
 */
@SideOnly(Side.CLIENT)
final class ConfigIcons {

    private static final Map<String, ItemStack> CACHE = new HashMap<String, ItemStack>();

    private ConfigIcons() {
    }

    static ItemStack get(String spec) {
        ItemStack stack = CACHE.get(spec);
        if (stack == null) {
            stack = resolve(spec);
            CACHE.put(spec, stack);
        }
        return stack;
    }

    private static ItemStack resolve(String spec) {
        return resolve(spec, ConfigIcons::hasModel);
    }

    /** Das Symbol zur Angabe; drawable sagt, ob ein Gegenstand ein Modell hat (fuer Tests austauschbar). */
    static ItemStack resolve(String spec, Predicate<ItemStack> drawable) {
        if (spec != null) {
            for (String alternative : spec.split(",")) {
                ItemStack stack = stack(alternative.trim(), drawable);
                if (stack != null) {
                    return stack;
                }
            }
        }
        return new ItemStack(Items.PAPER);
    }

    /**
     * Das Item zu "modid:item[:meta]", wenn es ein Modell hat; sonst sein erstes Unter-Item mit
     * Modell. Null, wenn es das Item nicht gibt oder nichts davon gezeichnet werden kann.
     */
    static ItemStack stack(String alternative, Predicate<ItemStack> drawable) {
        String[] parts = alternative.split(":");
        if (parts.length < 2) {
            return null;
        }
        ResourceLocation name = new ResourceLocation(parts[0], parts[1]);
        if (!ForgeRegistries.ITEMS.containsKey(name)) {
            return null;
        }
        Item item = ForgeRegistries.ITEMS.getValue(name);
        if (item == null || item == Items.AIR) {
            return null;
        }
        int meta = 0;
        if (parts.length > 2) {
            try {
                meta = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        ItemStack stack = new ItemStack(item, 1, meta);
        if (drawable.test(stack)) {
            return stack;
        }
        NonNullList<ItemStack> subItems = NonNullList.create();
        try {
            item.getSubItems(CreativeTabs.SEARCH, subItems);
        } catch (RuntimeException e) {
            return null;
        }
        for (ItemStack sub : subItems) {
            if (!sub.isEmpty() && drawable.test(sub)) {
                return sub;
            }
        }
        return null;
    }

    /** Hat Minecraft ein Modell fuer den Gegenstand (und nicht nur das Fehlermuster)? */
    static boolean hasModel(ItemStack stack) {
        ItemModelMesher mesher = Minecraft.getMinecraft().getRenderItem().getItemModelMesher();
        IBakedModel model = mesher.getItemModel(stack);
        return model != null && model != mesher.getModelManager().getMissingModel();
    }

    /** Zeichnet das Symbol 16x16 an x/y. Ein Item, das beim Zeichnen abstuerzt, wird zu Papier. */
    static void draw(Minecraft mc, String spec, int x, int y) {
        ItemStack stack = get(spec);
        GlStateManager.pushMatrix();
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        try {
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, x, y);
        } catch (RuntimeException e) {
            LogManager.getLogger(Milchmann77Constants.MODID)
                    .warn("Einstellungsmenue: Symbol {} laesst sich nicht zeichnen.", spec, e);
            CACHE.put(spec, new ItemStack(Items.PAPER));
        } finally {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableDepth();
            GlStateManager.popMatrix();
        }
    }
}
