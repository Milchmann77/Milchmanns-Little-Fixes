package net.milchmann77.milifi.compat.gc;

import javax.annotation.Nullable;

import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasItem;
import mekanism.api.gas.OreGas;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.element.Element;
import net.minecraft.item.ItemStack;

/**
 * Gase von Mekanism fuer die Mineralien im Kompressor (MineralCompression): Gastanks und alle anderen Gasbehaelter
 * (IGasItem). Ein Gas zaehlt wie beim Schwerionenbeschleuniger, wenn es ein Element ist (oxygen, hydrogen, chlorine
 * ...), nie der Erzschlamm (OreGas). Eigene Klasse, damit nur sie Mekanism braucht - nur aufrufen, wenn Mekanism
 * geladen ist.
 */
final class MineralGas {

    private MineralGas() {
    }

    static boolean isGasItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof IGasItem;
    }

    @Nullable
    private static GasStack inside(ItemStack stack) {
        if (!isGasItem(stack)) {
            return null;
        }
        GasStack gas = ((IGasItem) stack.getItem()).getGas(stack);
        return gas == null || gas.amount <= 0 || gas.getGas() == null ? null : gas;
    }

    /** So viel Gas ist in einem Behaelter - 0, wenn er leer ist. */
    static int amount(ItemStack stack) {
        GasStack gas = inside(stack);
        return gas == null ? 0 : gas.amount;
    }

    /** Das Element des Gases - null, wenn keins drin ist oder es kein Element ist. */
    @Nullable
    static Element element(ItemStack stack) {
        GasStack gas = inside(stack);
        if (gas == null || gas.getGas() instanceof OreGas) {
            return null;
        }
        return ElementUnits.named(gas.getGas().getName());
    }

    /** Gibt der Behaelter sein Gas heraus? */
    static boolean canGive(ItemStack stack) {
        GasStack gas = inside(stack);
        return gas != null && ((IGasItem) stack.getItem()).canProvideGas(stack, gas.getGas());
    }

    /**
     * Nimmt so viel Gas aus dem einen Behaelter - Zug um Zug, er gibt je Zug nur so viel her, wie seine Stufe
     * erlaubt.
     *
     * @return wie viel herauskam
     */
    static int drain(ItemStack one, int amount) {
        IGasItem item = (IGasItem) one.getItem();
        int need = amount;
        for (int i = 0; i < 256 && need > 0; i++) {
            GasStack out = item.removeGas(one, need);
            if (out == null || out.amount <= 0) {
                break;
            }
            need -= out.amount;
        }
        return amount - need;
    }
}
