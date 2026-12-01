package net.milchmann77.milifi.compat.ic2;

import java.util.ArrayList;
import java.util.List;

import ic2.core.item.reactor.ItemReactorMOX;
import ic2.core.item.reactor.ItemReactorUranium;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Gesamtenergie auch bei den Brennstaeben von IC2 selbst - Uran und MOX,
 * einfach, doppelt und vierfach -, gerechnet wie IC2 rechnet:
 *
 * - Ein Stab mit n Zellen pulst sich je Takt n * (1 + n / 2) Mal selbst:
 *   einfach 1, doppelt 4, vierfach 12 Pulse (ItemReactorUranium.processChamber).
 * - Jeder Puls ist 5 EU/t mal "nuclear" aus der ic2.ini, 20 Ticks lang.
 * - Uran haelt 20 000 Takte, MOX 10 000.
 * - MOX liefert je Puls 1 + 4 * Hitze/Hoechsthitze (ItemReactorMOX.
 *   acceptUraniumPulse): kalt so viel wie Uran, im heissen Reaktor bis zum
 *   Fuenffachen - darum dort eine zweite Zeile.
 *
 * Die Zeile steht wie bei milifis Staeben unter dem, was IC2 selbst anzeigt
 * (FuelRodText). Nur laden, wenn IC2 da ist.
 */
@SideOnly(Side.CLIENT)
public class Ic2RodTooltip {

    /** So viel mehr liefert MOX je Puls im heissesten Reaktor. */
    static final int MOX_HOT_FACTOR = 5;

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof ItemReactorUranium) {
            event.getToolTip().addAll(lines(stack, NuclearConfig.nuclear()));
        }
    }

    /** Pulse je Takt fuer einen Stab mit so vielen Zellen, ohne Nachbarn. */
    static int pulses(int cells) {
        return cells * (1 + cells / 2);
    }

    static List<String> lines(ItemStack stack, float nuclear) {
        ItemReactorUranium rod = (ItemReactorUranium) stack.getItem();
        int pulses = pulses(rod.numberOfCells);
        int cycles = rod.getMaxCustomDamage(stack);
        int left = Math.max(0, cycles - rod.getCustomDamage(stack));
        double total = FuelRodText.totalEnergy(pulses, cycles, nuclear);
        List<String> lines = new ArrayList<String>();
        lines.add(FuelRodText.totalLine(total, FuelRodText.totalEnergy(pulses, left, nuclear)));
        if (rod instanceof ItemReactorMOX) {
            lines.add(TextFormatting.GRAY + FuelRodText.translate("hot", FuelRodText.energy(total * MOX_HOT_FACTOR)));
        }
        return lines;
    }
}
