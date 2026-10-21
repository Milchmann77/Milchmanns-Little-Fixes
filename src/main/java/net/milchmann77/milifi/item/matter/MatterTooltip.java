package net.milchmann77.milifi.item.matter;

import java.util.List;

import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Zeilen unter dem Namen: wie hoch sich ein Werkzeug laden laesst und wie
 * viel eine Ruestung abfaengt. Den Rest - Modus, Ladebalken - zeigt ProjectE
 * selbst an.
 *
 * Nur auf dem Client, der Server kennt die Sprachdateien nicht.
 */
@SideOnly(Side.CLIENT)
final class MatterTooltip {

    private static final String GREY = "\u00a77";

    private MatterTooltip() {
    }

    static void add(int maxCharge, List<String> tooltip) {
        tooltip.add(GREY + I18n.format("milifi.matter_tool.charges", maxCharge));
    }

    /** Obergrenze je Treffer fuer gewoehnlichen Schaden. */
    static void addAbsorb(int max, List<String> tooltip) {
        tooltip.add(GREY + I18n.format("milifi.matter_armor.absorb", max));
    }

    /** Obergrenze bei Stuerzen - die faengt bei ProjectE nur der Helm ab. */
    static void addFall(int max, List<String> tooltip) {
        tooltip.add(GREY + I18n.format("milifi.matter_armor.fall", max));
    }
}
