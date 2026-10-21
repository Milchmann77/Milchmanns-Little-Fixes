package net.milchmann77.milifi.needs;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Womit man eine Pfuetze aufwischt und was dabei herauskommt.
 *
 * Beides steht in der Config, damit es ohne Codeaenderung austauschbar ist -
 * die Rezepte fuer das Ergebnis kommen ohnehin von aussen (CraftTweaker).
 *
 * Werkzeug:  modid:item[:meta][{nbt}]   siehe MatchSpec
 * Ergebnis:  modid:item[:meta][*anzahl]
 *
 * Bleibt das Werkzeug leer, wird ueberhaupt nicht gewischt - dann hilft nur
 * noch, die Pfuetze abzubauen.
 */
public final class WipeRegistry {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static MatchSpec tool;
    private static ItemStack result = ItemStack.EMPTY;

    private WipeRegistry() {
    }

    public static void reload() {
        tool = null;
        result = ItemStack.EMPTY;

        String toolText = trimmed(Milchmann77ConfigHandler.bladderWipeItem);
        if (!toolText.isEmpty()) {
            tool = MatchSpec.parse(toolText);
            if (tool == null) {
                LOG.warn("Harndrang: Wischwerkzeug \"{}\" nicht lesbar - es wird nichts "
                        + "aufgewischt.", toolText);
            }
        }

        String resultText = trimmed(Milchmann77ConfigHandler.bladderWipeResult);
        if (!resultText.isEmpty()) {
            result = parseStack(resultText);
            if (result.isEmpty()) {
                LOG.warn("Harndrang: Wischergebnis \"{}\" gibt es nicht - das Papier "
                        + "verschwindet ersatzlos.", resultText);
            }
        }

        LOG.info("Harndrang: aufgewischt wird mit {}, dabei entsteht {}.",
                tool == null ? "nichts" : tool.toString(),
                result.isEmpty() ? "nichts" : result.getCount() + "x " + result.getItem().getRegistryName());
    }

    /** Passt dieses Item zum Aufwischen? */
    public static boolean isTool(ItemStack stack) {
        return tool != null && tool.matches(stack);
    }

    /** Was beim Wischen herauskommt. Kopie, nie null - kann leer sein. */
    public static ItemStack result() {
        return result.isEmpty() ? ItemStack.EMPTY : result.copy();
    }

    public static String describeTool() {
        return tool == null ? "nichts" : tool.toString();
    }

    public static String describeResult() {
        return result.isEmpty()
                ? "nichts"
                : result.getCount() + "x " + result.getItem().getRegistryName();
    }

    // ------------------------------------------------------------------

    private static String trimmed(@Nullable String text) {
        return text == null ? "" : text.trim();
    }

    /** Liest modid:item[:meta][*anzahl]. Leerer Stapel, wenn es das Item nicht gibt. */
    private static ItemStack parseStack(String text) {
        String rest = text;
        int count = 1;

        int star = rest.indexOf('*');
        if (star >= 0) {
            try {
                count = Math.max(1, Integer.parseInt(rest.substring(star + 1).trim()));
            } catch (NumberFormatException e) {
                return ItemStack.EMPTY;
            }
            rest = rest.substring(0, star).trim();
        }

        String[] parts = rest.split(":");
        if (parts.length < 2 || parts.length > 3) {
            return ItemStack.EMPTY;
        }

        int meta = 0;
        if (parts.length == 3) {
            try {
                meta = Integer.parseInt(parts[2].trim());
            } catch (NumberFormatException e) {
                return ItemStack.EMPTY;
            }
        }

        Item item = ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(parts[0].trim(), parts[1].trim()));
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count, meta);
    }
}
