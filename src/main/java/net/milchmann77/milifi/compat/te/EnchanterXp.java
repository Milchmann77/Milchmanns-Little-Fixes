package net.milchmann77.milifi.compat.te;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import cofh.thermalexpansion.util.managers.machine.EnchanterManager;
import cofh.thermalexpansion.util.managers.machine.EnchanterManager.EnchanterRecipe;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;

/**
 * Der Arcane Ensorcellator trinkt seine fluessige Erfahrung waehrend der Arbeit,
 * gleichmaessig mit dem Fortschritt - nicht mehr alles auf einmal am Ende.
 * Damit gehen auch Rezepte, die mehr brauchen, als der Tank (10.000 mB) fasst:
 * Was nachfliesst, wird mit verbraucht.
 *
 *   Start:   es muss nur etwas im Tank sein (statt der ganzen Menge)
 *   je Tick: so viel, dass bezahlt = gesamt * Fortschritt (aufgerundet);
 *            reicht der Tank dafuer nicht, wartet er (keine Energie, kein Fortschritt)
 *   Ende:    der Rest, falls noch etwas fehlt - normalerweise nichts
 *
 * Was schon bezahlt ist, merkt sich die Maschine (auch im Spielstand, unter
 * "MilifiXpPaid"). Bricht ein Durchgang ab - Buch herausgenommen, Strom weg -,
 * zaehlt es fuer den naechsten. Der EnchanterTransformer setzt die Aufrufe ein.
 *
 * Die Maschine kommt hier nur als TileEntity an, ihr Tank als IFluidTank: Wer
 * TileEnchanter beim Namen nennt, braucht zum Uebersetzen alles, wovon sie
 * erbt - bis hinunter zu RedstoneFlux, das milifi nicht mitbaut.
 */
public final class EnchanterXp {

    static final String NBT_KEY = "MilifiXpPaid";

    /** Bezahlte mB je Maschine. */
    private static final Map<TileEntity, long[]> PAID = Collections.synchronizedMap(new WeakHashMap<TileEntity, long[]>());

    private EnchanterXp() {
    }

    public static boolean enabled() {
        return Milchmann77ConfigHandler.ensorcellatorXpWhileWorking;
    }

    static boolean client(TileEntity te) {
        World world = te.getWorld();
        return world != null && world.isRemote;
    }

    static long paid(TileEntity te) {
        long[] p = PAID.get(te);
        return p == null ? 0L : p[0];
    }

    static void setPaid(TileEntity te, long value) {
        if (value <= 0L) {
            PAID.remove(te);
        } else {
            PAID.put(te, new long[] {value});
        }
    }

    /** In canStart statt recipe.getExperience(): so viel muss zum Starten im Tank sein. */
    public static int startNeed(EnchanterRecipe recipe, TileEntity te) {
        if (!enabled()) {
            return recipe.getExperience();
        }
        return recipe.getExperience() - paid(te) > 0L ? 1 : 0;
    }

    /**
     * Vor jedem Tick der Arbeit (eingesetztes processTick): bezahlt den Schritt,
     * den dieser Tick macht. false: zu wenig im Tank - der Tick faellt aus.
     */
    public static boolean mayTick(TileEntity te, EnchanterRecipe recipe, int processMax, int processRem, int energy,
                                  IFluidTank tank) {
        if (!enabled() || client(te) || processMax <= 0 || processRem <= 0) {
            return true;
        }
        if (recipe == null) {
            // nach dem Laden ist das Rezept noch nicht gesucht - wie TileEnchanter.getRecipe
            recipe = te instanceof IInventory && ((IInventory) te).getSizeInventory() > 1
                    ? EnchanterManager.getRecipe(((IInventory) te).getStackInSlot(1), ((IInventory) te).getStackInSlot(0))
                    : null;
            if (recipe == null) {
                return true;
            }
        }
        long total = recipe.getExperience();
        long done = (long) processMax - processRem;
        long next = Math.min(processMax, done + Math.max(0, energy));
        long need = target(total, next, processMax) - paid(te);
        if (need <= 0L) {
            return true;
        }
        if (tank == null || tank.getFluidAmount() < need) {
            return false;
        }
        FluidStack drained = tank.drain((int) need, true);
        setPaid(te, paid(te) + (drained == null ? 0 : drained.amount));
        return true;
    }

    /** Was nach so viel Fortschritt bezahlt sein soll. */
    static long target(long total, long done, long max) {
        if (done >= max) {
            return total;
        }
        return (total * done + max - 1L) / max;
    }

    /** In processFinish statt recipe.getExperience(): was am Ende noch aus dem Tank kommt. */
    public static int finishRest(EnchanterRecipe recipe, TileEntity te) {
        if (!enabled()) {
            return recipe.getExperience();
        }
        if (client(te)) {
            return 0;
        }
        long total = recipe.getExperience();
        long paid = paid(te);
        setPaid(te, paid - total);   // zu viel bezahlt: bleibt fuer den naechsten
        return (int) Math.max(0L, total - paid);
    }

    /** Am Anfang von readFromNBT. */
    public static void read(TileEntity te, NBTTagCompound nbt) {
        if (nbt != null && nbt.hasKey(NBT_KEY)) {
            setPaid(te, nbt.getLong(NBT_KEY));
        }
    }

    /** Am Anfang von writeToNBT. */
    public static void write(TileEntity te, NBTTagCompound nbt) {
        long paid = paid(te);
        if (nbt != null && paid > 0L) {
            nbt.setLong(NBT_KEY, paid);
        }
    }
}
