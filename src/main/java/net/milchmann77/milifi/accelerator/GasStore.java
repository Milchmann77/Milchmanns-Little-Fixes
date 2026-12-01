package net.milchmann77.milifi.accelerator;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

/**
 * Ein Gas von Mekanism in einem Eingang des Schwerionenbeschleunigers: nur sein
 * Name und die Menge in mB - ohne Mekanisms Klassen, damit der Beschleuniger
 * auch ohne Mekanism laedt (das Gas kommt dann eben nie hinein). Was hinein
 * darf, entscheidet MekanismGas: nur Gase, die ein Element sind.
 */
public final class GasStore {

    @Nullable
    private String name;
    private int amount;
    private final int capacity;
    private final Runnable changed;

    GasStore(int capacity, Runnable changed) {
        this.capacity = capacity;
        this.changed = changed;
    }

    /** Der Name des Gases bei Mekanism ("hydrogen", "oxygen" ...) - null, wenn leer. */
    @Nullable
    public String name() {
        return isEmpty() ? null : name;
    }

    public int amount() {
        return isEmpty() ? 0 : amount;
    }

    public int capacity() {
        return capacity;
    }

    public boolean isEmpty() {
        return name == null || amount <= 0;
    }

    /** Ist genau dieses Gas darin? */
    public boolean holds(String gas) {
        return !isEmpty() && gas.equals(name);
    }

    /** Das Element des Gases - null, wenn leer. */
    @Nullable
    public Element element() {
        return isEmpty() ? null : ElementUnits.named(name);
    }

    /**
     * Fuellt hoechstens so viel hinein, wie Platz ist - nur in einen leeren
     * Speicher oder zum selben Gas.
     *
     * @return wie viel hineinging (oder hineinginge)
     */
    public int fill(String gas, int add, boolean doFill) {
        if (gas == null || add <= 0 || (!isEmpty() && !gas.equals(name))) {
            return 0;
        }
        int taken = Math.min(add, capacity - amount());
        if (doFill && taken > 0) {
            name = gas;
            amount = amount() + taken;
            changed.run();
        }
        return Math.max(0, taken);
    }

    /**
     * Mehr vom Gas, das schon darin ist - auch wenn es unter anderem Namen kam
     * (dasselbe Element, siehe TileEntityIonAccelerator.Input). Leer: nichts.
     */
    public int fillAs(int add, boolean doFill) {
        if (isEmpty() || add <= 0) {
            return 0;
        }
        int taken = Math.min(add, capacity - amount());
        if (doFill && taken > 0) {
            amount = amount() + taken;
            changed.run();
        }
        return Math.max(0, taken);
    }

    /** Nimmt hoechstens so viel heraus; gibt zurueck, wie viel. */
    public int drain(int take) {
        int taken = Math.min(Math.max(0, take), amount());
        if (taken > 0) {
            amount -= taken;
            if (amount <= 0) {
                clear();
            }
            changed.run();
        }
        return taken;
    }

    void clear() {
        name = null;
        amount = 0;
    }

    NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        if (!isEmpty()) {
            nbt.setString("Gas", name);
            nbt.setInteger("Amount", amount);
        }
        return nbt;
    }

    void readFromNBT(NBTTagCompound nbt) {
        if (nbt.hasKey("Gas", Constants.NBT.TAG_STRING) && nbt.getInteger("Amount") > 0) {
            name = nbt.getString("Gas");
            amount = Math.min(nbt.getInteger("Amount"), capacity);
        } else {
            clear();
        }
    }
}
