package net.milchmann77.milifi.compat.eio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Wasserstoff fuer DeshAlloy aus den Gastanks von Mekanism - nur geladen, wenn
 * Mekanism da ist. Ein Gastank gibt je Zug nur so viel her, wie seine Stufe
 * erlaubt; gezogen wird, bis 1000 mB heraus sind.
 */
final class DeshGas {

    private DeshGas() {
    }

    /** Der Gastank mit 1000 mB weniger Wasserstoff - null, wenn er die nicht hat. Aus einer Kopie. */
    @Nullable
    static ItemStack drained(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof IGasItem)) {
            return null;
        }
        IGasItem item = (IGasItem) stack.getItem();
        ItemStack one = stack.copy();
        one.setCount(1);
        GasStack inside = item.getGas(one);
        if (inside == null || inside.getGas() == null || inside.amount < DeshAlloy.HYDROGEN_MB
                || !DeshAlloy.isHydrogen(inside.getGas().getName())) {
            return null;
        }
        int need = DeshAlloy.HYDROGEN_MB;
        for (int i = 0; i < 64 && need > 0; i++) {
            GasStack out = item.removeGas(one, need);
            if (out == null || out.amount <= 0) {
                return null;
            }
            need -= out.amount;
        }
        return need <= 0 ? one : null;
    }

    /** Die Gastanks von Mekanism mit 1000 mB Wasserstoff - fuer EnderIO und JEI. Nicht Jetpack und Co. */
    static List<ItemStack> containers() {
        Gas hydrogen = GasRegistry.getGas("hydrogen");
        if (hydrogen == null) {
            return Collections.emptyList();
        }
        List<ItemStack> list = new ArrayList<ItemStack>();
        for (Item item : ForgeRegistries.ITEMS) {
            ResourceLocation name = item.getRegistryName();
            if (!(item instanceof IGasItem) || name == null
                    || !name.getResourcePath().toLowerCase(Locale.ROOT).replace("_", "").contains("gastank")) {
                continue;
            }
            try {
                ItemStack tank = new ItemStack(item);
                IGasItem gasItem = (IGasItem) item;
                if (!gasItem.canReceiveGas(tank, hydrogen) || gasItem.getMaxGas(tank) < DeshAlloy.HYDROGEN_MB) {
                    continue;
                }
                gasItem.setGas(tank, new GasStack(hydrogen, DeshAlloy.HYDROGEN_MB));
                if (drained(tank) != null) {
                    list.add(tank);
                }
            } catch (RuntimeException | LinkageError e) {
                // dann eben nicht
            }
        }
        return list;
    }
}
