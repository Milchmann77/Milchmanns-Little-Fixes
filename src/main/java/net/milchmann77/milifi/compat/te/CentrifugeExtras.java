package net.milchmann77.milifi.compat.te;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cofh.core.block.TileInventory;
import cofh.core.block.TileReconfigurable;
import cofh.core.fluid.FluidTankCore;
import cofh.core.network.PacketBase;
import cofh.core.util.core.SideConfig;
import cofh.core.util.core.SlotConfig;
import cofh.core.util.helpers.ItemHelper;
import cofh.thermalexpansion.block.machine.TileCentrifuge;
import cofh.thermalexpansion.block.machine.TileMachineBase;
import cofh.thermalexpansion.util.managers.machine.CentrifugeManager;
import cofh.thermalexpansion.util.managers.machine.CentrifugeManager.CentrifugeRecipe;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

/**
 * Der Zentrifugalseparator von Thermal Expansion (5.5.7) mit zwei Ausgaben und einem Tank mehr - fuer Mineralien, die
 * in mehr Elemente zerfallen, als Thermal vorsieht (CentrifugeMinerals). core/CentrifugeTransformer baut die Haken ein:
 * <ul>
 * <li>Inventar 8 statt 6 Plaetze: Eingang 0, Ausgaben 1 bis 4 und Energie 5 wie bisher, dahinter die Ausgaben 6 und
 * 7. So bleibt in alten Welten alles an seinem Platz.</li>
 * <li>Beide Tanks fassen 32.000 statt 4000 mB - ein Smaragd gibt 18 Eimer Sauerstoff.</li>
 * <li>canStart: auch die Ausgaben 6 und 7 und der zweite Tank muessen Platz haben. processFinish fuellt sie.</li>
 * <li>Ausgeben an die Nachbarn: die Ausgaben 6 und 7 wie die anderen, der zweite Tank wie der erste.</li>
 * <li>Rohre und Pumpen holen aus beiden Tanks, auf denselben Seiten. NBT und Fenster kennen den zweiten Tank.</li>
 * </ul>
 * Die Zusaetze eines Rezepts stehen hier neben Thermals Rezept (Extra), Thermals eigene Rezepte haben keine. JEI
 * zeigt die Rezepte von milifi in einer eigenen Seite (compat/jei), Thermals Seite nur die uebrigen (teRecipeList).
 * Nur laden, wenn Thermal Expansion da ist.
 */
public final class CentrifugeExtras {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So viel passt in jeden der beiden Tanks (Thermal: 4000 mB). */
    public static final int TANK = 32000;
    /** Plaetze im Inventar: 6 bei Thermal, dazu zwei Ausgaben. */
    public static final int SLOTS = 8;
    /** Der Platz fuer Energie bleibt, wo er bei Thermal ist. */
    public static final int CHARGE_SLOT = 5;
    /** Die erste der zusaetzlichen Ausgaben. */
    public static final int FIRST_EXTRA = 6;
    /** So viele Ausgaben kommen dazu. */
    public static final int EXTRA_SLOTS = SLOTS - FIRST_EXTRA;
    /** So viele Ausgaben hat Thermal selbst. */
    public static final int THERMAL_OUTPUTS = 4;
    /** Unter diesem Schluessel steht der zweite Tank im NBT der Maschine. */
    static final String NBT_TANK2 = "milifi:Tank2";

    /** Die Zusaetze je Rezept von Thermal - nur fuer Rezepte von milifi. */
    private static final Map<CentrifugeRecipe, Extra> EXTRAS = new IdentityHashMap<>();
    /** Die Rezepte von milifi: Sie stehen in JEI auf milifis eigener Seite. */
    private static final Set<CentrifugeRecipe> OWN = Collections.newSetFromMap(new IdentityHashMap<>());

    private CentrifugeExtras() {
    }

    /** Was ein Rezept ueber Thermals vier Ausgaben und eine Fluessigkeit hinaus liefert. */
    public static final class Extra {
        /** Fuer die Ausgaben 6 und 7. */
        public final List<ItemStack> items;
        /** Fuer den zweiten Tank. */
        @Nullable
        public final FluidStack fluid;

        Extra(List<ItemStack> items, @Nullable FluidStack fluid) {
            this.items = Collections.unmodifiableList(items);
            this.fluid = fluid;
        }
    }

    /** Hat core/CentrifugeTransformer die Maschine umgebaut? Sonst gibt es nur, was Thermal selbst kann. */
    public static boolean patched() {
        return CentrifugeAccess.class.isAssignableFrom(TileCentrifuge.class);
    }

    /**
     * Ein Rezept mit bis zu sechs Ausgaben und zwei Fluessigkeiten. Die ersten vier Ausgaben und die erste Fluessigkeit
     * bekommt Thermal, den Rest merkt sich milifi. null, wenn Thermal es nicht annimmt (gibt es schon, ungueltig) oder
     * es mehr braucht, als die Maschine kann.
     */
    @Nullable
    public static CentrifugeRecipe addRecipe(int energy, ItemStack input, List<ItemStack> outputs,
            @Nullable FluidStack first, @Nullable FluidStack second) {
        boolean extended = outputs.size() > THERMAL_OUTPUTS || second != null
                || first != null && first.amount > 4000;
        if (outputs.size() > THERMAL_OUTPUTS + EXTRA_SLOTS || extended && !patched()) {
            return null;
        }
        List<ItemStack> base = new ArrayList<>();
        List<ItemStack> more = new ArrayList<>();
        for (int i = 0; i < outputs.size(); i++) {
            (i < THERMAL_OUTPUTS ? base : more).add(outputs.get(i).copy());
        }
        List<Integer> chances = new ArrayList<>(Collections.nCopies(base.size(), 100));
        CentrifugeRecipe recipe = CentrifugeManager.addRecipe(energy, input, base, chances,
                first == null ? null : first.copy());
        if (recipe == null) {
            return null;
        }
        OWN.add(recipe);
        if (!more.isEmpty() || second != null) {
            EXTRAS.put(recipe, new Extra(more, second == null ? null : second.copy()));
        }
        return recipe;
    }

    /** Die Zusaetze eines Rezepts; null, wenn es keine hat. */
    @Nullable
    public static Extra extra(@Nullable CentrifugeRecipe recipe) {
        return recipe == null ? null : EXTRAS.get(recipe);
    }

    /** Stammt das Rezept von milifi? */
    public static boolean own(@Nullable CentrifugeRecipe recipe) {
        return recipe != null && OWN.contains(recipe);
    }

    // --- Haken in TileCentrifuge ---------------------------------------------------------------------------------

    /** canStart: zu Thermals Antwort ok muessen auch die Zusaetze Platz haben. */
    public static boolean canStart(boolean ok, TileEntity tile) {
        if (!ok || !(tile instanceof CentrifugeAccess)) {
            return ok;
        }
        CentrifugeAccess centrifuge = (CentrifugeAccess) tile;
        Extra extra = extra(centrifuge.milifi$recipe());
        if (extra == null) {
            return true;
        }
        if (extra.fluid != null && !centrifuge.milifi$secondaryNull()
                && centrifuge.milifi$tank2().fill(extra.fluid, false) != extra.fluid.amount) {
            return false;
        }
        ItemStack[] inventory = ((TileInventory) tile).inventory;
        for (int i = 0; i < extra.items.size(); i++) {
            if (!fits(inventory[FIRST_EXTRA + i], extra.items.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** Passt out zu dem, was schon im Platz liegt? Wie in Thermals canStart. */
    static boolean fits(ItemStack slot, ItemStack out) {
        return slot.isEmpty() || ItemHelper.itemsIdentical(slot, out)
                && slot.getCount() + out.getCount() <= out.getMaxStackSize();
    }

    /** processFinish, am Ende: die Ausgaben 6 und 7 und der zweite Tank. */
    public static void finish(TileEntity tile) {
        if (!(tile instanceof CentrifugeAccess)) {
            return;
        }
        CentrifugeAccess centrifuge = (CentrifugeAccess) tile;
        Extra extra = extra(centrifuge.milifi$recipe());
        if (extra == null) {
            return;
        }
        ItemStack[] inventory = ((TileInventory) tile).inventory;
        for (int i = 0; i < extra.items.size(); i++) {
            int slot = FIRST_EXTRA + i;
            ItemStack out = extra.items.get(i);
            if (inventory[slot].isEmpty()) {
                inventory[slot] = out.copy();
            } else if (ItemHelper.itemsIdentical(inventory[slot], out)) {
                inventory[slot].grow(Math.min(out.getCount(), out.getMaxStackSize() - inventory[slot].getCount()));
            }
        }
        if (extra.fluid != null) {
            centrifuge.milifi$tank2().fill(extra.fluid, true);
        }
    }

    /** readFromNBT, am Ende. */
    public static void read(TileEntity tile, NBTTagCompound nbt) {
        if (tile instanceof CentrifugeAccess) {
            FluidTankCore tank = ((CentrifugeAccess) tile).milifi$tank2();
            if (nbt.hasKey(NBT_TANK2)) {
                tank.readFromNBT(nbt.getCompoundTag(NBT_TANK2));
            } else {
                tank.setFluid(null);
            }
        }
    }

    /** writeToNBT, am Ende. */
    public static void write(TileEntity tile, NBTTagCompound nbt) {
        if (tile instanceof CentrifugeAccess) {
            nbt.setTag(NBT_TANK2, ((CentrifugeAccess) tile).milifi$tank2().writeToNBT(new NBTTagCompound()));
        }
    }

    /** getGuiPacket: nach Thermals Tank der zweite. */
    public static void addPacket(PacketBase packet, TileEntity tile) {
        if (tile instanceof CentrifugeAccess) {
            packet.addFluidStack(((CentrifugeAccess) tile).milifi$tank2().getFluid());
        }
    }

    /** handleGuiPacket: in derselben Reihenfolge. */
    public static void readPacket(TileEntity tile, PacketBase packet) {
        if (tile instanceof CentrifugeAccess) {
            ((CentrifugeAccess) tile).milifi$tank2().setFluid(packet.getFluidStack());
        }
    }

    /** getCapability: Rohre und Pumpen holen aus beiden Tanks - erst aus Thermals, dann aus dem zweiten. */
    public static IFluidHandler fluidHandler(IFluidHandler thermal, TileEntity tile, @Nullable EnumFacing side) {
        return tile instanceof CentrifugeAccess ? new BothTanks(thermal, tile, side) : thermal;
    }

    /** Beide Tanks nach aussen: nur Entnehmen, und nur auf Seiten, auf denen Thermal es fuer seinen Tank erlaubt. */
    static final class BothTanks implements IFluidHandler {

        private final IFluidHandler thermal;
        private final TileEntity tile;
        @Nullable
        private final EnumFacing side;

        BothTanks(IFluidHandler thermal, TileEntity tile, @Nullable EnumFacing side) {
            this.thermal = thermal;
            this.tile = tile;
            this.side = side;
        }

        private FluidTankCore second() {
            return ((CentrifugeAccess) this.tile).milifi$tank2();
        }

        private boolean mayDrain() {
            if (this.side == null) {
                return true;
            }
            SideConfig config = ((CentrifugeAccess) this.tile).milifi$sideConfig();
            byte[] cache = ((TileReconfigurable) this.tile).sideCache;
            return SideConfig.allowExtraction(config.sideTypes[cache[this.side.ordinal()]]);
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            IFluidTankProperties[] first = this.thermal.getTankProperties();
            IFluidTankProperties[] all = new IFluidTankProperties[first.length + 1];
            System.arraycopy(first, 0, all, 0, first.length);
            FluidTankCore second = this.second();
            all[first.length] = new FluidTankProperties(second.getFluid(), second.getCapacity(), false, true);
            return all;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return 0;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            FluidStack drained = this.thermal.drain(resource, doDrain);
            if (drained != null && drained.amount > 0) {
                return drained;
            }
            return this.mayDrain() ? this.second().drain(resource, doDrain) : null;
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            FluidStack drained = this.thermal.drain(maxDrain, doDrain);
            if (drained != null && drained.amount > 0) {
                return drained;
            }
            return this.mayDrain() ? this.second().drain(maxDrain, doDrain) : null;
        }
    }

    // --- Einstellungen, die alle Zentrifugen teilen -------------------------------------------------------------

    /**
     * Die Ausgaben 6 und 7 in alle Gruppen der Seiten, die die Ausgaben 1 bis 4 haben, und in die Platzregeln:
     * hineinlegen nein, herausholen ja. Nur nach dem Umbau - sonst gaebe es die Plaetze nicht.
     */
    public static void extendConfigs() {
        int type;
        try {
            type = type();
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Zentrifuge: Thermals Nummer der Maschine nicht gefunden - die Ausgaben 6 und 7 nur im Fenster.",
                    e);
            return;
        }
        int groups = 0;
        for (SideConfig config : new SideConfig[] {TileMachineBase.SIDE_CONFIGS[type],
                TileMachineBase.ALT_SIDE_CONFIGS[type]}) {
            if (config == null || config.slotGroups == null) {
                continue;
            }
            for (int i = 0; i < config.slotGroups.length; i++) {
                int[] group = config.slotGroups[i];
                if (group != null && contains(group, 1) && !contains(group, FIRST_EXTRA)) {
                    int[] longer = new int[group.length + EXTRA_SLOTS];
                    System.arraycopy(group, 0, longer, 0, group.length);
                    for (int extra = 0; extra < EXTRA_SLOTS; extra++) {
                        longer[group.length + extra] = FIRST_EXTRA + extra;
                    }
                    config.slotGroups[i] = longer;
                    groups++;
                }
            }
        }
        SlotConfig slots = TileMachineBase.SLOT_CONFIGS[type];
        if (slots != null) {
            slots.allowInsertionSlot = resize(slots.allowInsertionSlot, false);
            slots.allowExtractionSlot = resize(slots.allowExtractionSlot, true);
        }
        LOG.info("Zentrifuge: {} statt 6 Plaetze, beide Tanks {} mB - Ausgaben {} bis {} in {} Seitengruppen.", SLOTS,
                TANK, FIRST_EXTRA, SLOTS - 1, groups);
    }

    /** Thermals Nummer der Zentrifuge (TileCentrifuge.TYPE, privat) - unter ihr stehen die geteilten Einstellungen. */
    static int type() throws ReflectiveOperationException {
        Field field = TileCentrifuge.class.getDeclaredField("TYPE");
        field.setAccessible(true);
        return field.getInt(null);
    }

    /**
     * Die Maschine als Gegenstand (BlockMachine.machineCentrifuge, mit Thermals NBT) - fuer JEI; leer, wenn es sie
     * nicht gibt. Ueber Reflection: BlockMachine braucht beim Bauen CodeChickenLib.
     */
    public static ItemStack machine() {
        try {
            Object stack = Class.forName("cofh.thermalexpansion.block.machine.BlockMachine")
                    .getField("machineCentrifuge").get(null);
            return stack instanceof ItemStack ? ((ItemStack) stack).copy() : ItemStack.EMPTY;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return ItemStack.EMPTY;
        }
    }

    private static boolean contains(int[] group, int slot) {
        for (int s : group) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    /** Auf SLOTS Eintraege; die neuen Ausgaben bekommen extract. */
    private static boolean[] resize(boolean[] old, boolean extract) {
        boolean[] longer = new boolean[SLOTS];
        if (old != null) {
            System.arraycopy(old, 0, longer, 0, Math.min(old.length, SLOTS));
        }
        for (int slot = FIRST_EXTRA; slot < SLOTS; slot++) {
            longer[slot] = extract;
        }
        return longer;
    }

    // --- JEI ---------------------------------------------------------------------------------------------------

    /** Fuer Thermals JEI-Seite: alle Rezepte ausser denen von milifi - die zeigt milifis eigene Seite ganz. */
    public static CentrifugeRecipe[] teRecipeList() {
        CentrifugeRecipe[] all = CentrifugeManager.getRecipeList();
        if (OWN.isEmpty()) {
            return all;
        }
        List<CentrifugeRecipe> rest = new ArrayList<>(all.length);
        for (CentrifugeRecipe recipe : all) {
            if (!OWN.contains(recipe)) {
                rest.add(recipe);
            }
        }
        return rest.toArray(new CentrifugeRecipe[0]);
    }
}
