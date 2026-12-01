package net.milchmann77.milifi.accelerator;

import javax.annotation.Nullable;

import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.IGasItem;
import mekanism.api.gas.OreGas;
import mekanism.common.capabilities.Capabilities;
import net.milchmann77.milifi.element.Element;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

/**
 * Was der Schwerionenbeschleuniger mit den Gasen von Mekanism macht:
 *
 * - Gastanks und andere Gasbehaelter (IGasItem) in Eingang A oder B werden in
 *   dessen Gasspeicher geleert (GasStore), so schnell, wie der Behaelter
 *   hergibt - wie Eimer und Zellen in den Tank.
 * - Druckrohre (Pressurized Tubes) fuellen die Eingaenge direkt
 *   (IGasHandler, nach TileEntityIonAccelerator.fillGasFrom: so, wie die Seite
 *   eingestellt ist - automatisch der Eingang mit dem Element, sonst ein
 *   freier, erst A, dann B; bei "A und B" gleich verteilt auf beide). Hat der Eingang das Element schon als
 *   Fluessigkeit, kommt das Gas als diese Fluessigkeit hinein.
 * - Ein Gastank im Fuellplatz bekommt, was im Ausgabetank ist, wenn es das
 *   Element bei Mekanism als Gas gibt (Sauerstoff, Chlor ...).
 *
 * Ein Gas zaehlt, wenn es ein Element ist - nach seinem Namen wie bei
 * Fluessigkeiten (ElementUnits.named): hydrogen, oxygen, chlorine, sodium,
 * lithium, liquidosmium, Deuterium und Tritium als Wasserstoff. Nicht die
 * Erzschlaemme (OreGas: "iron", "cleanIron" ...), auch wenn sie wie ein
 * Element heissen. Ein Eingang hat immer nur ein Element, als Fluessigkeit
 * oder als Gas - was dazukommt, nimmt dessen Form an.
 *
 * Eigene Klasse, damit nur sie Mekanism braucht - nur aufrufen, wenn Mekanism
 * geladen ist (TileEntityIonAccelerator.MEKANISM).
 */
final class MekanismGas {

    private MekanismGas() {
    }

    /** Fragt jemand nach dem Gas-Anschluss von Mekanism? */
    static boolean isHandler(@Nullable Capability<?> capability) {
        return capability != null && capability == Capabilities.GAS_HANDLER_CAPABILITY;
    }

    /** Der Anschluss fuer Druckrohre - eine Mekanism-Klasse, darum hier gebaut. */
    static Object handler(TileEntityIonAccelerator te) {
        return new Handler(te);
    }

    /** Das Element eines Gases - null fuer Erzschlamm und alles, was kein Element ist. */
    @Nullable
    static Element element(@Nullable Gas gas) {
        if (gas == null || gas instanceof OreGas) {
            return null;
        }
        return ElementUnits.named(gas.getName());
    }

    /** Ein Gasbehaelter von Mekanism (Gastank, Gauge Dropper ...)? */
    static boolean isGasItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof IGasItem;
    }

    /** Das Element des Gases in einem Behaelter - null, wenn keins oder leer. */
    @Nullable
    static Element element(ItemStack stack) {
        GasStack inside = contained(stack);
        return inside == null ? null : element(inside.getGas());
    }

    /** Ist Gas in dem Behaelter? */
    static boolean hasGas(ItemStack stack) {
        return contained(stack) != null;
    }

    @Nullable
    private static GasStack contained(ItemStack stack) {
        if (!isGasItem(stack)) {
            return null;
        }
        GasStack inside = ((IGasItem) stack.getItem()).getGas(stack);
        return inside == null || inside.amount <= 0 || inside.getGas() == null ? null : inside;
    }

    /**
     * Leert den Behaelter in den Eingang, so viel wie Platz ist und er je Tick
     * hergibt - nur ein Element-Gas, und nur, wenn der Eingang leer ist oder
     * dasselbe Element hat (dann in dessen Form, TileEntityIonAccelerator.Input).
     *
     * @return ob sich etwas getan hat
     */
    static boolean drain(ItemStack stack, TileEntityIonAccelerator.Input in) {
        GasStack inside = contained(stack);
        Element e = inside == null ? null : element(inside.getGas());
        if (e == null) {
            return false;
        }
        IGasItem item = (IGasItem) stack.getItem();
        Gas gas = inside.getGas();
        int space = in.fillGas(gas.getName(), e, Integer.MAX_VALUE, false);
        if (space <= 0 || !item.canProvideGas(stack, gas)) {
            return false;
        }
        GasStack taken = item.removeGas(stack, space);
        if (taken == null || taken.amount <= 0) {
            return false;
        }
        in.fillGas(gas.getName(), e, Math.min(space, taken.amount), true);
        return true;
    }

    /**
     * Fuellt einen Gastank im Fuellplatz aus dem Ausgabetank - wenn es das
     * Element darin bei Mekanism als Gas gibt. So viel, wie der Tank je Tick
     * nimmt; 1 mB Fluessigkeit wird 1 mB Gas, wie im Rotary Condensentrator.
     *
     * @return ob sich etwas getan hat
     */
    static boolean fill(ItemStack stack, FluidTank out) {
        if (!isGasItem(stack)) {
            return false;
        }
        FluidStack fluid = out.getFluid();
        Element e = ElementUnits.of(fluid);
        Gas gas = e == null ? null : gasOf(e);
        if (gas == null || fluid == null || fluid.amount <= 0) {
            return false;
        }
        IGasItem item = (IGasItem) stack.getItem();
        if (!item.canReceiveGas(stack, gas)) {
            return false;
        }
        int added = item.addGas(stack, new GasStack(gas, fluid.amount));
        if (added <= 0) {
            return false;
        }
        out.drain(added, true);
        return true;
    }

    /** Das Gas eines Elements bei Mekanism - null, wenn es keins gibt. */
    @Nullable
    static Gas gasOf(Element e) {
        for (String name : new String[] {e.key(), "liquid" + e.key()}) {
            Gas gas = GasRegistry.getGas(name);
            if (gas != null && element(gas) == e) {
                return gas;
            }
        }
        return null;
    }

    /** Fuer Druckrohre: nimmt Element-Gase in A oder B, gibt nichts heraus. */
    static final class Handler implements IGasHandler {
        private final TileEntityIonAccelerator te;

        Handler(TileEntityIonAccelerator te) {
            this.te = te;
        }

        @Override
        public int receiveGas(EnumFacing side, GasStack stack, boolean doTransfer) {
            Element e = stack == null ? null : element(stack.getGas());
            if (e == null || stack.amount <= 0) {
                return 0;
            }
            return te.fillGasFrom(side, stack.getGas().getName(), e, stack.amount, doTransfer);
        }

        @Nullable
        @Override
        public GasStack drawGas(EnumFacing side, int amount, boolean doTransfer) {
            return null;
        }

        @Override
        public boolean canReceiveGas(EnumFacing side, Gas type) {
            return te.takesGasFrom(side, element(type));
        }

        @Override
        public boolean canDrawGas(EnumFacing side, Gas type) {
            return false;
        }
    }
}
