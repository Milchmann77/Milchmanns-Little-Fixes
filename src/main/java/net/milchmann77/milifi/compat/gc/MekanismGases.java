package net.milchmann77.milifi.compat.gc;

import javax.annotation.Nullable;

import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

/**
 * Was der Gasverfluessiger mit Mekanism-Gasen macht: nachsehen, ob es eins gibt,
 * es an Mekanisms Leitungen und Maschinen abgeben und es sich herausziehen
 * lassen. Eigene Klasse, damit nur sie Mekanism braucht - nur aufrufen, wenn
 * Mekanism geladen ist.
 */
final class MekanismGases {

    private MekanismGases() {
    }

    static boolean exists(String name) {
        return GasRegistry.getGas(name) != null;
    }

    @Nullable
    static String localized(String name) {
        Gas gas = GasRegistry.getGas(name);
        return gas == null ? null : gas.getLocalizedName();
    }

    /**
     * Gibt so viel des Gases an den Nachbarn auf dieser Seite ab, wie er nimmt.
     *
     * @return wie viel abgegeben wurde
     */
    static int push(World world, TileEntity from, EnumFacing side, String name, int amount) {
        Gas gas = GasRegistry.getGas(name);
        if (gas == null || amount <= 0) {
            return 0;
        }
        TileEntity te = world.getTileEntity(from.getPos().offset(side));
        if (te == null) {
            return 0;
        }
        IGasHandler handler = null;
        EnumFacing face = side.getOpposite();
        try {
            if (te.hasCapability(Capabilities.GAS_HANDLER_CAPABILITY, face)) {
                handler = te.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, face);
            } else if (te instanceof IGasHandler) {
                handler = (IGasHandler) te;
            }
        } catch (RuntimeException e) {
            handler = null;
        }
        if (handler == null || !handler.canReceiveGas(face, gas)) {
            return 0;
        }
        return Math.max(0, Math.min(amount, handler.receiveGas(face, new GasStack(gas, amount), true)));
    }

    /** Fuer drawGas: so viel des Gases als GasStack, oder null. */
    @Nullable
    static GasStack stack(String name, int amount) {
        Gas gas = GasRegistry.getGas(name);
        return gas == null || amount <= 0 ? null : new GasStack(gas, amount);
    }

    /** Der Name eines Mekanism-Gases - fuer canDrawGas. */
    @Nullable
    static String name(@Nullable Object gas) {
        return gas instanceof Gas ? ((Gas) gas).getName() : null;
    }
}
