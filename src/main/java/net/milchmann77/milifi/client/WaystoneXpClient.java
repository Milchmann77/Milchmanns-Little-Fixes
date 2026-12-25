package net.milchmann77.milifi.client;

import net.milchmann77.milifi.compat.waystones.WaystoneXp;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Kosten in der Zielliste von Waystones in Punkten: core/WaystoneXpTransformer setzt format
 * an die Stelle von I18n.format in GuiButtonWaystoneEntry. Aus "Erforderliche Stufe: 3" wird
 * "Kosten: 313 XP" (derselbe Text wie im schmalen Rezeptfeld des Ambosses in JEI) - die Zahl ist
 * dort schon in Punkten (compat/waystones/WaystoneXp.cost). Gruen oder rot entscheidet schon der
 * Knopf - nach Punkten.
 */
@SideOnly(Side.CLIENT)
public final class WaystoneXpClient {

    static final String LEVEL_REQUIREMENT = "tooltip.waystones:levelRequirement";

    private WaystoneXpClient() {
    }

    /** Statt I18n.format(key, args) in GuiButtonWaystoneEntry. */
    public static String format(String key, Object... args) {
        if (LEVEL_REQUIREMENT.equals(key) && WaystoneXp.enabled()) {
            int points = AnvilXpClient.levels(args);
            if (points >= 0) {
                return I18n.format("milifi.anvil.cost.short", AnvilXpClient.number(points));
            }
        }
        return I18n.format(key, args);
    }
}
