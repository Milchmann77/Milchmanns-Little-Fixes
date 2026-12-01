package net.milchmann77.milifi.client;

import java.util.List;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Tooltips von Tough Expansion (tanaddons), soweit dort Englisch fest im
 * Code steht.
 *
 * Die Texte mit Schluessel liefert milifi in assets/tanaddons/lang mit. Zwei
 * Stellen setzt Tough Expansion aber ohne Schluessel zusammen: die Energiezeile
 * ("12K/64K Energy") beim Durstloescher und beim tragbaren Temperaturregler
 * und die Wasserzeile ("Stored Water: 0/64000 mB") beim Durstloescher. Die
 * werden hier uebersetzt - auf Englisch kommt dabei derselbe Text heraus.
 *
 * Nur registrieren, wenn Tough Expansion geladen ist.
 */
@SideOnly(Side.CLIENT)
public class ToughExpansionTooltips {

    private static final String MODID = "tanaddons";
    private static final String ENERGY_SUFFIX = " Energy";
    private static final String WATER_PREFIX = "Stored Water: ";

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        ResourceLocation name = stack.getItem().getRegistryName();
        if (name == null || !MODID.equals(name.getResourceDomain())) {
            return;
        }
        List<String> lines = event.getToolTip();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null) {
                continue;
            }
            if (line.endsWith(ENERGY_SUFFIX) && line.indexOf('/') >= 0) {
                lines.set(i, line.substring(0, line.length() - ENERGY_SUFFIX.length())
                        + " " + I18n.format("tooltip.tanaddons.energy"));
            } else if (line.startsWith(WATER_PREFIX)) {
                lines.set(i, I18n.format("milifi.tanaddons.stored_water") + ": "
                        + line.substring(WATER_PREFIX.length()));
            }
        }
    }
}
