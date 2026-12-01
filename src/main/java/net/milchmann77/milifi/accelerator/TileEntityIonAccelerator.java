package net.milchmann77.milifi.accelerator;

import javax.annotation.Nullable;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Der Schwerionenbeschleuniger: verschmilzt zwei Elemente zu zwei des Elements
 * mit der Summe ihrer Ordnungszahlen (IonFusion).
 *
 * Zwei Eingaenge A und B, je ein Platz fuer Barren oder Staub und ein Tank fuer
 * Gase und Fluessigkeiten: Eimer, Zellen und Tanks im Platz werden in den Tank
 * geleert, Rohre fuellen ihn direkt (erst A, dann B - siehe Pipes.fill). Mit
 * Mekanism hat jeder Eingang dazu einen Gasspeicher (GasStore): Gastanks im
 * Platz werden hineingeleert, Druckrohre fuellen ihn (MekanismGas). Ein Eingang
 * hat immer nur eins - Fluessigkeit oder Gas. Was herauskommt, landet im
 * Ausgabeplatz (feste Elemente) oder im Ausgabetank (Gase, Fluessigkeiten);
 * ein leerer Behaelter im Fuellplatz wird daraus gefuellt (auch ein Gastank,
 * wenn es das Element bei Mekanism als Gas gibt), und der Tank gibt jeden
 * Tick an Nachbarn ab, die Fluessigkeit annehmen.
 *
 * Mit dem Rollgabelschluessel abgebaut nimmt er Energie, Tanks und Gase mit
 * (storedContents, BlockIonAccelerator); die Gegenstaende fallen heraus.
 *
 * Je Seite laesst sich im Fenster einstellen, was dort hinein- und herausgeht
 * (SideMode): automatisch, nur Eingang A, nur Eingang B, A und B zugleich, nur
 * Ausgabe oder gesperrt - so fuellen zwei Rohre mit Wasserstoff beide Eingaenge
 * (H + H = He), oder eins an einer Seite "A und B": Was dort hereinkommt, wird so
 * auf beide verteilt, dass sie immer gleich voll sind (fillBoth).
 *
 * Energie (FE/RF) von allen Seiten, so viel gerade kommt, bis CAPACITY - mit
 * IndustrialCraft 2 auch EU von dessen Kabeln, 1 EU = 1 FE (compat/ic2/EuInput). Je Tick
 * braucht ein Durchgang Fusion.perTick(); reicht es nicht, wartet er. Wechselt
 * die Kombination, beginnt der Durchgang von vorn.
 */
public class TileEntityIonAccelerator extends TileEntity implements ITickable {

    public static final int SLOT_A = 0;
    public static final int SLOT_B = 1;
    public static final int SLOT_OUT = 2;
    public static final int SLOT_FILL = 3;

    /** Inhalt der Eingangstanks und des Ausgabetanks. */
    public static final int TANK_CAPACITY = 8000;
    public static final int OUT_CAPACITY = 16000;

    /** Energiespeicher - reicht fuer jeden Durchgang. */
    public static final long CAPACITY = 20000000L;

    /** Alle so viele Ticks bekommt ein offenes Fenster den Stand. */
    static final int SYNC_TICKS = 4;

    /** Ist Mekanism da? Nur dann gibt es Gase (MekanismGas). */
    public static final boolean MEKANISM = Loader.isModLoaded("mekanism");

    /** Ist IC2 da? Dann nimmt er auch EU von Kabeln (compat/ic2/EuInput). */
    public static final boolean IC2 = Loader.isModLoaded("ic2");

    final ItemStackHandler items = new ItemStackHandler(4) {
        @Override
        protected void onContentsChanged(int slot) {
            markDirty();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot == SLOT_OUT) {
                return false;
            }
            if (slot == SLOT_FILL) {
                return FluidUtil.getFluidHandler(stack) != null || (MEKANISM && MekanismGas.isGasItem(stack));
            }
            return (slot == SLOT_A ? inputA : inputB).accepts(stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }
    };

    final FluidTank tankA = new Tank(TANK_CAPACITY);
    final FluidTank tankB = new Tank(TANK_CAPACITY);
    final FluidTank tankOut = new Tank(OUT_CAPACITY);
    /** Die Gase von Mekanism in A und B - leer, solange der Tank des Eingangs etwas hat. */
    final GasStore gasA = new GasStore(TANK_CAPACITY, this::markDirty);
    final GasStore gasB = new GasStore(TANK_CAPACITY, this::markDirty);
    /** Eingang A und B, je Platz, Tank und Gasspeicher zusammen. */
    final Input inputA = new Input(SLOT_A, tankA, gasA);
    final Input inputB = new Input(SLOT_B, tankB, gasB);
    final LongEnergyStorage energy = new LongEnergyStorage(CAPACITY) {
        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }
    };

    /** Was gerade laeuft - fuer Anzeige und um einen Wechsel zu merken. */
    int progress;
    @Nullable
    private String running;
    /** Was der letzte Tick versucht hat - fuer das Fenster (Status). */
    Status status = Status.IDLE;
    /** Was im letzten Tick an Energie verbraucht wurde. */
    long usedLastTick;
    /** Der Anschluss ans EnergyNet von IC2 - als Object, damit ohne IC2 keine seiner Klassen geladen wird. */
    @Nullable
    private Object euInput;

    private final IItemHandler automation = new Automation();
    private final IItemHandler onlyA = new SlotView(SLOT_A);
    private final IItemHandler onlyB = new SlotView(SLOT_B);
    private final IItemHandler onlyOut = new OutView();
    private final IItemHandler bothSlots = new BothView();
    private final IFluidHandler pipes = new Pipes();
    private final IFluidHandler pipesOut = new PipesOut();
    private final IFluidHandler pipesBoth = new PipesBoth();
    /** Der Anschluss fuer Druckrohre (MekanismGas.Handler) - erst gebaut, wenn jemand fragt. */
    @Nullable
    private Object gasHandler;

    /**
     * Was an einer Seite hinein- und herausgeht - fuer Gegenstaende,
     * Fluessigkeiten und Gase gleich; Energie immer.
     *
     *   AUTO  hinein in den Eingang, der das Element schon hat, sonst einen freien
     *         (target), heraus die Ausgabe
     *   A, B  nur in diesen Eingang, heraus nichts (ausser leeren Behaeltern)
     *   AB    in beide Eingaenge, immer so, dass sie gleich voll sind (fillBoth),
     *         heraus nichts (ausser leeren Behaeltern)
     *   OUT   nur heraus: Ausgabeplatz, gefuellte Behaelter, Ausgabetank
     *   OFF   gar nichts - Rohre verbinden sich dort nicht
     *
     * AB steht hinten, damit gespeicherte Einstellungen (NBT "Sides") ihre
     * Bedeutung behalten; im Fenster kommt es gleich nach B (CYCLE).
     */
    public enum SideMode {
        AUTO, A, B, OUT, OFF, AB;

        /** Reihenfolge der Knoepfe im Fenster. */
        private static final SideMode[] CYCLE = {AUTO, A, B, AB, OUT, OFF};

        public static SideMode of(int index) {
            return index >= 0 && index < values().length ? values()[index] : AUTO;
        }

        /** Der naechste (step 1) oder vorige (step -1) Knopfzustand im Fenster. */
        public SideMode step(int step) {
            int at = 0;
            while (at < CYCLE.length && CYCLE[at] != this) {
                at++;
            }
            return CYCLE[Math.floorMod(at + step, CYCLE.length)];
        }
    }

    /** Je Seite (EnumFacing.getIndex) ein SideMode. */
    final byte[] sides = new byte[6];

    /** Knopf im Fenster: Seite (value >> 4) auf SideMode (value & 15). */
    public static final int ACTION_SIDE = 1;

    /** Warum er gerade nicht arbeitet - oder dass er arbeitet. */
    public enum Status {
        IDLE, RUNNING, NO_ENERGY, TOO_HEAVY, NO_PRODUCT, OUTPUT_FULL, MISSING_INPUT
    }

    private class Tank extends FluidTank {
        Tank(int capacity) {
            super(capacity);
        }

        @Override
        protected void onContentsChanged() {
            markDirty();
        }
    }

    // ------------------------------------------------------------------
    // Ablauf
    // ------------------------------------------------------------------

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        if (IC2) {
            if (euInput == null) {
                euInput = net.milchmann77.milifi.compat.ic2.EuInput.create(this, energy);
            }
            net.milchmann77.milifi.compat.ic2.EuInput.tick(euInput);
        }
        long before = energy.getEnergyStoredLong();
        emptyContainer(inputA);
        emptyContainer(inputB);
        fillContainer();
        work();
        pushFluid();
        usedLastTick = Math.max(0L, before - energy.getEnergyStoredLong());
    }

    /** Abgebaut oder ersetzt: raus aus dem EnergyNet von IC2. */
    @Override
    public void invalidate() {
        super.invalidate();
        leaveEnergyNet();
    }

    /** Der Chunk wird entladen: ebenso. */
    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        leaveEnergyNet();
    }

    private void leaveEnergyNet() {
        if (euInput != null) {
            net.milchmann77.milifi.compat.ic2.EuInput.remove(euInput);
        }
    }

    /** Das Element von Eingang A oder B: Barren/Staub im Platz vor dem Tank, der vor dem Gas. */
    @Nullable
    Element input(int slot, FluidTank tank, GasStore gas) {
        Element solid = ElementUnits.of(items.getStackInSlot(slot));
        if (solid != null) {
            return solid;
        }
        FluidStack fluid = tank.getFluid();
        if (fluid != null && fluid.amount >= ElementUnits.FLUID_UNIT) {
            return ElementUnits.of(fluid);
        }
        if (gas.amount() >= ElementUnits.FLUID_UNIT) {
            return gas.element();
        }
        return null;
    }

    /** Was A und B gerade ergeben wuerden - null, wenn einer fehlt oder es zu schwer wird. */
    @Nullable
    public IonFusion.Fusion fusion() {
        return IonFusion.of(input(SLOT_A, tankA, gasA), input(SLOT_B, tankB, gasB));
    }

    private void work() {
        Element a = input(SLOT_A, tankA, gasA);
        Element b = input(SLOT_B, tankB, gasB);
        if (a == null || b == null) {
            reset(Status.MISSING_INPUT);
            return;
        }
        IonFusion.Fusion fusion = IonFusion.of(a, b);
        if (fusion == null) {
            reset(Status.TOO_HEAVY);
            return;
        }
        String key = a.key() + "+" + b.key();
        if (!key.equals(running)) {
            running = key;
            progress = 0;
        }
        if (!ElementUnits.available(fusion.product)) {
            status = Status.NO_PRODUCT;
            return;
        }
        if (!fits(fusion.product)) {
            status = Status.OUTPUT_FULL;
            return;
        }
        long need = Math.min(fusion.perTick(), Math.max(1L, fusion.energy - (long) progress * fusion.perTick()));
        if (energy.getEnergyStoredLong() < need) {
            status = Status.NO_ENERGY;
            return;
        }
        energy.extractEnergyLong(need, false);
        status = Status.RUNNING;
        progress++;
        if (progress >= fusion.ticks) {
            consume(SLOT_A, tankA, gasA);
            consume(SLOT_B, tankB, gasB);
            produce(fusion.product);
            progress = 0;
        }
        markDirty();
    }

    private void reset(Status why) {
        status = why;
        if (running != null || progress != 0) {
            running = null;
            progress = 0;
            markDirty();
        }
    }

    /**
     * Passen zwei des Produkts hinein? Beim Ausgabeplatz direkt nachsehen -
     * items.insertItem hilft da nicht: Der Platz nimmt von aussen nichts an
     * (isItemValid), haette also jedes feste Produkt als "Ausgabe voll" gemeldet.
     */
    boolean fits(Element product) {
        if (ElementUnits.asFluid(product)) {
            Fluid fluid = ElementUnits.fluidOf(product);
            return fluid != null
                    && tankOut.fill(new FluidStack(fluid, 2 * ElementUnits.FLUID_UNIT), false) == 2 * ElementUnits.FLUID_UNIT;
        }
        return fitsOutput(items.getStackInSlot(SLOT_OUT), ElementUnits.item(product, 2), items.getSlotLimit(SLOT_OUT));
    }

    /** Passt out zu dem, was schon im Ausgabeplatz liegt (current), ohne die Grenzen zu sprengen? */
    static boolean fitsOutput(ItemStack current, ItemStack out, int slotLimit) {
        if (out.isEmpty()) {
            return false;
        }
        if (current.isEmpty()) {
            return out.getCount() <= Math.min(out.getMaxStackSize(), slotLimit);
        }
        return ItemHandlerHelper.canItemStacksStack(current, out)
                && current.getCount() + out.getCount() <= Math.min(current.getMaxStackSize(), slotLimit);
    }

    private void consume(int slot, FluidTank tank, GasStore gas) {
        if (ElementUnits.of(items.getStackInSlot(slot)) != null) {
            items.getStackInSlot(slot).shrink(1);
            items.setStackInSlot(slot, items.getStackInSlot(slot));
        } else if (tank.getFluidAmount() >= ElementUnits.FLUID_UNIT) {
            tank.drain(ElementUnits.FLUID_UNIT, true);
        } else {
            gas.drain(ElementUnits.FLUID_UNIT);
        }
    }

    private void produce(Element product) {
        if (ElementUnits.asFluid(product)) {
            Fluid fluid = ElementUnits.fluidOf(product);
            if (fluid != null) {
                tankOut.fill(new FluidStack(fluid, 2 * ElementUnits.FLUID_UNIT), true);
            }
            return;
        }
        ItemStack out = ElementUnits.item(product, 2);
        ItemStack current = items.getStackInSlot(SLOT_OUT);
        if (current.isEmpty()) {
            items.setStackInSlot(SLOT_OUT, out);
        } else {
            current.grow(out.getCount());
            items.setStackInSlot(SLOT_OUT, current);
        }
    }

    // ------------------------------------------------------------------
    // Behaelter und Nachbarn
    // ------------------------------------------------------------------

    /** Das Element der Fluessigkeit in einem Behaelter - sonst null. */
    @Nullable
    static Element fluidElement(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        FluidStack fluid = FluidUtil.getFluidContained(stack);
        Element e = ElementUnits.of(fluid);
        return e != null && ElementUnits.fluid(e) ? e : null;
    }

    /** Das Element des Gases in einem Gasbehaelter von Mekanism - sonst (und ohne Mekanism) null. */
    @Nullable
    static Element gasElement(ItemStack stack) {
        return MEKANISM && !stack.isEmpty() ? MekanismGas.element(stack) : null;
    }

    /**
     * Ein voller Behaelter im Eingangsplatz: in den Eingang (Input.fill) - eine
     * Fluessigkeit oder ein Gas von Mekanism, in die Form, die schon darin ist.
     * Ein einzelner bleibt leer liegen; von einem Stapel wandert der leere in den
     * Fuellplatz, wenn dort Platz ist - so geht auch ein Stapel Zellen nach und
     * nach hinein.
     */
    private void emptyContainer(Input in) {
        int slot = in.slot;
        ItemStack stack = items.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return;
        }
        if (MEKANISM && MekanismGas.isGasItem(stack)) {
            if (MekanismGas.drain(stack, in)) {
                items.setStackInSlot(slot, stack);   // NBT des Tanks geaendert: speichern und dem Fenster zeigen
            }
            return;
        }
        if (fluidElement(stack) == null) {
            return;
        }
        FluidTank tank = in.tank;
        ItemStack one = stack.copy();
        one.setCount(1);
        FluidActionResult simulated = FluidUtil.tryEmptyContainer(one, in, tank.getCapacity(), null, false);
        if (!simulated.isSuccess()) {
            return;
        }
        if (stack.getCount() == 1) {
            FluidActionResult result = FluidUtil.tryEmptyContainer(one, in, tank.getCapacity(), null, true);
            if (result.isSuccess()) {
                items.setStackInSlot(slot, result.getResult());
            }
            return;
        }
        ItemStack empty = simulated.getResult();
        if (!empty.isEmpty() && !items.insertItem(SLOT_FILL, empty, true).isEmpty()) {
            return;   // kein Platz fuer den leeren Behaelter
        }
        FluidActionResult result = FluidUtil.tryEmptyContainer(one, in, tank.getCapacity(), null, true);
        if (result.isSuccess()) {
            stack.shrink(1);
            items.setStackInSlot(slot, stack);
            if (!result.getResult().isEmpty()) {
                items.insertItem(SLOT_FILL, result.getResult(), false);
            }
        }
    }

    /** Ein Behaelter im Fuellplatz bekommt, was im Ausgabetank ist - ein Gastank als Gas. */
    private void fillContainer() {
        ItemStack stack = items.getStackInSlot(SLOT_FILL);
        if (stack.getCount() != 1 || tankOut.getFluidAmount() <= 0) {
            return;
        }
        if (MEKANISM && MekanismGas.fill(stack, tankOut)) {
            items.setStackInSlot(SLOT_FILL, stack);
            return;
        }
        FluidActionResult result = FluidUtil.tryFillContainer(stack, tankOut, tankOut.getFluidAmount(), null, true);
        if (result.isSuccess()) {
            items.setStackInSlot(SLOT_FILL, result.getResult());
        }
    }

    /** Was im Ausgabetank ist, an die Nachbarn, die es nehmen. */
    private void pushFluid() {
        if (tankOut.getFluidAmount() <= 0) {
            return;
        }
        for (EnumFacing side : EnumFacing.VALUES) {
            FluidStack fluid = tankOut.getFluid();
            if (fluid == null || fluid.amount <= 0) {
                return;
            }
            SideMode mode = side(side);
            if (mode != SideMode.AUTO && mode != SideMode.OUT) {
                continue;
            }
            TileEntity te = world.getTileEntity(pos.offset(side));
            if (te == null || te instanceof TileEntityIonAccelerator) {
                continue;
            }
            IFluidHandler target;
            try {
                target = te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side.getOpposite())
                        ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side.getOpposite()) : null;
            } catch (RuntimeException e) {
                target = null;
            }
            if (target == null) {
                continue;
            }
            int accepted = target.fill(fluid.copy(), false);
            if (accepted > 0) {
                FluidStack drained = tankOut.drain(accepted, true);
                if (drained != null) {
                    target.fill(drained, true);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Faehigkeiten
    // ------------------------------------------------------------------

    @Override
    public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) {
            return true;
        }
        boolean transport = capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                || capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
                || (MEKANISM && MekanismGas.isHandler(capability));
        if (transport) {
            // Gesperrte Seite: kein Anschluss. Gase gibt es nur hinein - an einer Ausgabeseite also auch nicht.
            SideMode mode = side(facing);
            return mode != SideMode.OFF && !(mode == SideMode.OUT && MEKANISM && MekanismGas.isHandler(capability));
        }
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) {
            return CapabilityEnergy.ENERGY.cast(energy);
        }
        SideMode mode = side(facing);
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            if (facing == null) {
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(items);
            }
            switch (mode) {
                case A:
                    return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(onlyA);
                case B:
                    return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(onlyB);
                case AB:
                    return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(bothSlots);
                case OUT:
                    return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(onlyOut);
                case OFF:
                    return null;
                default:
                    return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(automation);
            }
        }
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            switch (mode) {
                case A:
                    return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(inputA);
                case B:
                    return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(inputB);
                case AB:
                    return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(pipesBoth);
                case OUT:
                    return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(pipesOut);
                case OFF:
                    return null;
                default:
                    return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(pipes);
            }
        }
        if (MEKANISM && MekanismGas.isHandler(capability)) {
            if (mode == SideMode.OFF || mode == SideMode.OUT) {
                return null;
            }
            if (gasHandler == null) {
                gasHandler = MekanismGas.handler(this);
            }
            @SuppressWarnings("unchecked")
            T handler = (T) gasHandler;   // ein IGasHandler - der Typ gehoert Mekanism
            return handler;
        }
        return super.getCapability(capability, facing);
    }

    /** Wie diese Seite eingestellt ist - ohne Seite (null): automatisch. */
    public SideMode side(@Nullable EnumFacing facing) {
        return facing == null ? SideMode.AUTO : SideMode.of(sides[facing.getIndex()]);
    }

    /** Stellt eine Seite um; Rohre und Leitungen daneben schauen neu nach, ob sie anschliessen. */
    public void setSide(EnumFacing facing, SideMode mode) {
        if (sides[facing.getIndex()] == (byte) mode.ordinal()) {
            return;
        }
        sides[facing.getIndex()] = (byte) mode.ordinal();
        markDirty();
        if (world != null && !world.isRemote) {
            world.notifyNeighborsOfStateChange(pos, getBlockType(), true);
        }
    }

    /** Ein Knopf im Fenster (MachineNetwork.Action) - nur von dem, der es gerade offen hat. */
    public void action(EntityPlayer player, int action, int value) {
        if (!(player.openContainer instanceof ContainerIonAccelerator)
                || ((ContainerIonAccelerator) player.openContainer).tile() != this) {
            return;
        }
        if (action == ACTION_SIDE) {
            int side = (value >> 4) & 7;
            if (side < EnumFacing.VALUES.length) {
                setSide(EnumFacing.getFront(side), SideMode.of(value & 15));
            }
        }
    }

    /**
     * Wohin ein Gas von dieser Seite kommt - nach ihrer Einstellung. null:
     * nirgends, oder die Seite ist "A und B" (dann fillGasFrom).
     */
    @Nullable
    Input inputFor(@Nullable EnumFacing facing, @Nullable Element e) {
        switch (side(facing)) {
            case A:
                return e != null ? inputA : null;
            case B:
                return e != null ? inputB : null;
            case AUTO:
                return target(e);
            default:
                return null;
        }
    }

    /** Ein Gas von Mekanism, das von dieser Seite kommt - bei "A und B" auf beide verteilt. */
    int fillGasFrom(@Nullable EnumFacing facing, String name, Element e, int amount, boolean doFill) {
        if (side(facing) == SideMode.AB) {
            return fillBoth(e, amount, doFill, (in, n, really) -> in.fillGas(name, e, n, really));
        }
        Input target = inputFor(facing, e);
        return target == null ? 0 : target.fillGas(name, e, amount, doFill);
    }

    /** Nimmt diese Seite ein Gas dieses Elements an? */
    boolean takesGasFrom(@Nullable EnumFacing facing, @Nullable Element e) {
        if (e == null) {
            return false;
        }
        if (side(facing) == SideMode.AB) {
            return inputA.takes(e) || inputB.takes(e);
        }
        return inputFor(facing, e) != null;
    }

    /** Fuellt einen Eingang mit so viel mB - Fluessigkeit oder Gas. */
    interface Filler {
        int fill(Input in, int amount, boolean doFill);
    }

    /**
     * Seite "A und B": verteilt, was kommt, so auf beide Eingaenge, dass sie
     * danach gleich voll sind - erst bekommt der leerere so viel, bis er den
     * volleren eingeholt hat, der Rest geht halb und halb (ein ungerades
     * Millibucket an A). Nimmt nur einer das Element (der andere hat ein
     * anderes oder einen Barren im Platz), bekommt dieser alles.
     */
    int fillBoth(Element e, int amount, boolean doFill, Filler filler) {
        if (e == null || amount <= 0) {
            return 0;
        }
        boolean a = inputA.takes(e);
        boolean b = inputB.takes(e);
        if (!a && !b) {
            return 0;
        }
        if (!b) {
            return filler.fill(inputA, amount, doFill);
        }
        if (!a) {
            return filler.fill(inputB, amount, doFill);
        }
        int[] split = split(amount, inputA.level(), filler.fill(inputA, amount, false),
                inputB.level(), filler.fill(inputB, amount, false));
        if (!doFill) {
            return split[0] + split[1];
        }
        int done = 0;
        if (split[0] > 0) {
            done += filler.fill(inputA, split[0], true);
        }
        if (split[1] > 0) {
            done += filler.fill(inputB, split[1], true);
        }
        return done;
    }

    /**
     * Wie viel von amount an A und an B geht, damit beide danach moeglichst
     * gleich viel haben - levelA/levelB: was sie schon haben, spaceA/spaceB:
     * wie viel noch hineinpasst.
     */
    static int[] split(int amount, int levelA, int spaceA, int levelB, int spaceB) {
        spaceA = Math.max(0, spaceA);
        spaceB = Math.max(0, spaceB);
        int give = Math.max(0, Math.min(amount, spaceA + spaceB));
        int toA = 0;
        int toB = 0;
        if (levelA < levelB) {
            toA = Math.min(give, Math.min(levelB - levelA, spaceA));
        } else if (levelB < levelA) {
            toB = Math.min(give, Math.min(levelA - levelB, spaceB));
        }
        int rest = give - toA - toB;
        int halfA = Math.min(rest - rest / 2, spaceA - toA);
        int halfB = Math.min(rest - halfA, spaceB - toB);
        int left = rest - halfA - halfB;
        if (left > 0) {
            halfA += Math.min(left, spaceA - toA - halfA);   // B ist voll: der Rest an A
        }
        return new int[] {toA + halfA, toB + halfB};
    }

    /**
     * Wohin eine Fluessigkeit oder ein Gas aus Rohren kommt: in den Eingang, der
     * das Element schon hat (als Fluessigkeit, als Gas oder in einem Behaelter
     * im Platz), sonst in einen freien - erst A, dann B. null: nirgends.
     */
    @Nullable
    Input target(@Nullable Element e) {
        if (e == null) {
            return null;
        }
        if (inputA.holds(e)) {
            return inputA;
        }
        if (inputB.holds(e)) {
            return inputB;
        }
        if (inputA.free()) {
            return inputA;
        }
        return inputB.free() ? inputB : null;
    }

    /**
     * Eingang A oder B: Platz, Tank und Gasspeicher. Ein Eingang hat immer nur
     * ein Element. Was an Fluessigkeit oder Gas dazukommt, muss dasselbe Element
     * sein und kommt in die Form, die schon darin ist - 317 mB IC2-Wasserstoff
     * zu 683 mB Wasserstoffgas von Mekanism werden 1000 mB Gas, und umgekehrt
     * (Deuterium und Tritium zaehlen als Wasserstoff, ElementUnits.named).
     */
    final class Input implements IFluidHandler {
        final int slot;
        final FluidTank tank;
        final GasStore gas;

        Input(int slot, FluidTank tank, GasStore gas) {
            this.slot = slot;
            this.tank = tank;
            this.gas = gas;
        }

        /** Wie viel Fluessigkeit oder Gas der Eingang gerade hat, in mB. */
        int level() {
            return tank.getFluidAmount() + gas.amount();
        }

        /** Nimmt der Eingang dieses Element aus Rohren an - hat er es schon, oder ist er frei? */
        boolean takes(Element e) {
            return holds(e) || free();
        }

        /** Das Element in Tank oder Gasspeicher - null, wenn beide leer sind. */
        @Nullable
        Element stored() {
            FluidStack fluid = tank.getFluid();
            if (fluid != null && fluid.amount > 0) {
                return ElementUnits.of(fluid);
            }
            return gas.element();
        }

        /** Das Element eines Behaelters im Platz (Fluessigkeit oder Gas) - kein Barren, kein Staub. */
        @Nullable
        Element waiting() {
            ItemStack stack = items.getStackInSlot(slot);
            Element inside = fluidElement(stack);
            return inside != null ? inside : gasElement(stack);
        }

        /** Hat der Eingang dieses Element schon - im Tank, als Gas oder im Behaelter, der gleich hineinlaeuft? */
        boolean holds(Element e) {
            Element stored = stored();
            if (stored != null) {
                return stored == e;
            }
            return ElementUnits.of(items.getStackInSlot(slot)) == null && waiting() == e;
        }

        /**
         * Hat er noch gar nichts - keine Fluessigkeit, kein Gas, und im Platz
         * weder Barren oder Staub noch einen Behaelter mit einem Element? Liegt
         * dort etwa Osmium, kommt der Wasserstoff aus dem Rohr nach B - in A
         * haette er nichts genuetzt, der Barren geht vor.
         */
        boolean free() {
            if (tank.getFluidAmount() > 0 || !gas.isEmpty()) {
                return false;
            }
            ItemStack stack = items.getStackInSlot(slot);
            return stack.isEmpty() || (ElementUnits.of(stack) == null && waiting() == null);
        }

        /**
         * Darf das in den Platz? Hat der Eingang schon ein Element als
         * Fluessigkeit oder Gas, nur noch Behaelter mit demselben Element - ein
         * Barren dort wuerde den Tank verdecken, und die Maschine stuende.
         */
        boolean accepts(ItemStack stack) {
            Element held = stored();
            if (held == null) {
                return ElementUnits.of(stack) != null || fluidElement(stack) != null || gasElement(stack) != null;
            }
            Element inside = fluidElement(stack);
            if (inside == null) {
                inside = gasElement(stack);
            }
            return inside == held;
        }

        /** Eine Fluessigkeit dieses Elements - in der Form, die schon darin ist. */
        @Override
        public int fill(@Nullable FluidStack resource, boolean doFill) {
            if (resource == null || resource.amount <= 0) {
                return 0;
            }
            Element e = ElementUnits.of(resource);
            if (e == null || !ElementUnits.fluid(e)) {
                return 0;
            }
            Element held = stored();
            if (held != null && held != e) {
                return 0;
            }
            if (!gas.isEmpty()) {
                return gas.fillAs(resource.amount, doFill);
            }
            FluidStack inside = tank.getFluid();
            if (inside != null && inside.amount > 0 && !inside.isFluidEqual(resource)) {
                return tank.fill(new FluidStack(inside, resource.amount), doFill);
            }
            return tank.fill(resource, doFill);
        }

        /** Ein Gas von Mekanism dieses Elements - in der Form, die schon darin ist. */
        int fillGas(String name, Element e, int amount, boolean doFill) {
            if (e == null || amount <= 0) {
                return 0;
            }
            Element held = stored();
            if (held != null && held != e) {
                return 0;
            }
            FluidStack inside = tank.getFluid();
            if (inside != null && inside.amount > 0) {
                return tank.fill(new FluidStack(inside, amount), doFill);
            }
            if (!gas.isEmpty()) {
                return gas.fillAs(amount, doFill);
            }
            return gas.fill(name, amount, doFill);
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[] {new FluidTankProperties(tank.getFluid(), tank.getCapacity(), true, false)};
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return null;
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return null;
        }
    }

    /**
     * Fuer Trichter und Rohre: Eingaenge nur hinein (heraus nur, was kein
     * Element ist - etwa leere Eimer), Ausgabe nur heraus.
     */
    private class Automation implements IItemHandler {
        @Override
        public int getSlots() {
            return items.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot == SLOT_OUT) {
                return stack;
            }
            return items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = items.getStackInSlot(slot);
            if (slot == SLOT_A || slot == SLOT_B) {
                if (ElementUnits.of(stack) != null || fluidElement(stack) != null || gasElement(stack) != null) {
                    return ItemStack.EMPTY;
                }
            }
            if (slot == SLOT_FILL && FluidUtil.getFluidContained(stack) == null
                    && !(MEKANISM && MekanismGas.hasGas(stack))) {
                return ItemStack.EMPTY;   // noch leer: bleibt zum Fuellen
            }
            return items.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }
    }

    /** Seite "nur Eingang A/B": ein Platz, hinein nur dort, heraus nur leere Behaelter. */
    private class SlotView implements IItemHandler {
        private final int slot;

        SlotView(int slot) {
            this.slot = slot;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index == 0 ? items.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
            return index == 0 ? items.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int index, int amount, boolean simulate) {
            return index == 0 ? automation.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int index) {
            return items.getSlotLimit(slot);
        }
    }

    /** Seite "nur Ausgabe": der Ausgabeplatz und gefuellte Behaelter aus dem Fuellplatz - nur heraus. */
    private class OutView implements IItemHandler {
        private final int[] slots = {SLOT_OUT, SLOT_FILL};

        @Override
        public int getSlots() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index >= 0 && index < slots.length ? items.getStackInSlot(slots[index]) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int index, int amount, boolean simulate) {
            return index >= 0 && index < slots.length ? automation.extractItem(slots[index], amount, simulate)
                    : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int index) {
            return 64;
        }
    }

    /**
     * Seite "A und B" fuer Trichter und Rohre: ein einziger Platz nach aussen.
     * Barren und Staub werden so auf A und B verteilt, dass beide gleich viele
     * haben; ein Behaelter (Eimer, Zelle, Gastank) kommt in den Eingang, dessen
     * Tank gerade weniger hat - so bleiben auch die Tanks gleich voll, bis auf
     * hoechstens einen Behaelter. Heraus nur leere Behaelter, erst aus A, dann B.
     */
    private class BothView implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            if (index != 0) {
                return ItemStack.EMPTY;
            }
            // Was ein Rohr hier sieht: der Platz, in den als Naechstes etwas kaeme.
            ItemStack a = items.getStackInSlot(SLOT_A);
            ItemStack b = items.getStackInSlot(SLOT_B);
            return a.getCount() <= b.getCount() ? a : b;
        }

        @Override
        public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
            if (index != 0 || stack.isEmpty()) {
                return stack;
            }
            boolean a = items.isItemValid(SLOT_A, stack);
            boolean b = items.isItemValid(SLOT_B, stack);
            if (!a && !b) {
                return stack;
            }
            if (!b) {
                return items.insertItem(SLOT_A, stack, simulate);
            }
            if (!a) {
                return items.insertItem(SLOT_B, stack, simulate);
            }
            if (ElementUnits.of(stack) == null) {
                // Ein Behaelter: in den Eingang, der weniger hat.
                int first = inputA.level() <= inputB.level() ? SLOT_A : SLOT_B;
                ItemStack rest = items.insertItem(first, stack, simulate);
                return rest.getCount() < stack.getCount() ? rest
                        : items.insertItem(first == SLOT_A ? SLOT_B : SLOT_A, stack, simulate);
            }
            int spaceA = stack.getCount() - items.insertItem(SLOT_A, stack, true).getCount();
            int spaceB = stack.getCount() - items.insertItem(SLOT_B, stack, true).getCount();
            int[] split = split(stack.getCount(), items.getStackInSlot(SLOT_A).getCount(), spaceA,
                    items.getStackInSlot(SLOT_B).getCount(), spaceB);
            int placed = 0;
            for (int i = 0; i < 2; i++) {
                if (split[i] <= 0) {
                    continue;
                }
                ItemStack part = ItemHandlerHelper.copyStackWithSize(stack, split[i]);
                placed += split[i] - items.insertItem(i == 0 ? SLOT_A : SLOT_B, part, simulate).getCount();
            }
            return placed >= stack.getCount() ? ItemStack.EMPTY
                    : ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - placed);
        }

        @Override
        public ItemStack extractItem(int index, int amount, boolean simulate) {
            if (index != 0) {
                return ItemStack.EMPTY;
            }
            ItemStack out = automation.extractItem(SLOT_A, amount, simulate);
            return out.isEmpty() ? automation.extractItem(SLOT_B, amount, simulate) : out;
        }

        @Override
        public int getSlotLimit(int index) {
            return items.getSlotLimit(SLOT_A);
        }
    }

    /** Seite "A und B" fuer Rohre: in beide Eingaenge, gleich verteilt (fillBoth); heraus nichts. */
    private class PipesBoth implements IFluidHandler {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[] {
                    new FluidTankProperties(tankA.getFluid(), tankA.getCapacity(), true, false),
                    new FluidTankProperties(tankB.getFluid(), tankB.getCapacity(), true, false)};
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            Element e = ElementUnits.of(resource);
            if (resource == null || e == null || !ElementUnits.fluid(e)) {
                return 0;
            }
            return fillBoth(e, resource.amount, doFill, (in, n, really) -> in.fill(new FluidStack(resource, n), really));
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return null;
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return null;
        }
    }

    /** Seite "nur Ausgabe" fuer Rohre: herauspumpen, nichts hinein. */
    private class PipesOut implements IFluidHandler {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[] {
                    new FluidTankProperties(tankOut.getFluid(), tankOut.getCapacity(), false, true)};
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return 0;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return pipes.drain(resource, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return pipes.drain(maxDrain, doDrain);
        }
    }

    /**
     * Rohre fuellen den Eingang, der das Element schon hat, sonst einen freien
     * (target); herausgepumpt wird nur der Ausgabetank.
     */
    private class Pipes implements IFluidHandler {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[] {
                    new FluidTankProperties(tankA.getFluid(), tankA.getCapacity(), true, false),
                    new FluidTankProperties(tankB.getFluid(), tankB.getCapacity(), true, false),
                    new FluidTankProperties(tankOut.getFluid(), tankOut.getCapacity(), false, true)};
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            Element e = ElementUnits.of(resource);
            if (e == null || !ElementUnits.fluid(e)) {
                return 0;
            }
            Input target = target(e);
            return target == null ? 0 : target.fill(resource, doFill);
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            if (resource == null || tankOut.getFluid() == null || !tankOut.getFluid().isFluidEqual(resource)) {
                return null;
            }
            return tankOut.drain(resource.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return tankOut.drain(maxDrain, doDrain);
        }
    }

    // ------------------------------------------------------------------
    // Speichern und Anzeige
    // ------------------------------------------------------------------

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        items.deserializeNBT(nbt.getCompoundTag("Items"));
        tankA.readFromNBT(nbt.getCompoundTag("TankA"));
        tankB.readFromNBT(nbt.getCompoundTag("TankB"));
        tankOut.readFromNBT(nbt.getCompoundTag("TankOut"));
        gasA.readFromNBT(nbt.getCompoundTag("GasA"));
        gasB.readFromNBT(nbt.getCompoundTag("GasB"));
        energy.setEnergy(nbt.getLong("Energy"));
        progress = nbt.getInteger("Progress");
        running = nbt.hasKey("Running") ? nbt.getString("Running") : null;
        readSides(nbt);
    }

    private void readSides(NBTTagCompound nbt) {
        byte[] stored = nbt.getByteArray("Sides");
        java.util.Arrays.fill(sides, (byte) 0);
        System.arraycopy(stored, 0, sides, 0, Math.min(stored.length, sides.length));
    }

    private boolean anySide() {
        for (byte mode : sides) {
            if (mode != 0) {
                return true;
            }
        }
        return false;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setTag("Items", items.serializeNBT());
        nbt.setTag("TankA", tankA.writeToNBT(new NBTTagCompound()));
        nbt.setTag("TankB", tankB.writeToNBT(new NBTTagCompound()));
        nbt.setTag("TankOut", tankOut.writeToNBT(new NBTTagCompound()));
        nbt.setTag("GasA", gasA.writeToNBT(new NBTTagCompound()));
        nbt.setTag("GasB", gasB.writeToNBT(new NBTTagCompound()));
        nbt.setLong("Energy", energy.getEnergyStoredLong());
        nbt.setInteger("Progress", progress);
        if (running != null) {
            nbt.setString("Running", running);
        }
        nbt.setByteArray("Sides", sides.clone());
        return nbt;
    }

    /**
     * Was der Rollgabelschluessel mitnimmt (BlockIonAccelerator): Energie, die
     * drei Tanks und die Gase - nur, was nicht leer ist. Die Gegenstaende nicht,
     * die fallen heraus. null: nichts.
     */
    @Nullable
    public NBTTagCompound storedContents() {
        NBTTagCompound nbt = new NBTTagCompound();
        if (energy.getEnergyStoredLong() > 0) {
            nbt.setLong("Energy", energy.getEnergyStoredLong());
        }
        if (tankA.getFluidAmount() > 0) {
            nbt.setTag("TankA", tankA.writeToNBT(new NBTTagCompound()));
        }
        if (tankB.getFluidAmount() > 0) {
            nbt.setTag("TankB", tankB.writeToNBT(new NBTTagCompound()));
        }
        if (tankOut.getFluidAmount() > 0) {
            nbt.setTag("TankOut", tankOut.writeToNBT(new NBTTagCompound()));
        }
        if (!gasA.isEmpty()) {
            nbt.setTag("GasA", gasA.writeToNBT(new NBTTagCompound()));
        }
        if (!gasB.isEmpty()) {
            nbt.setTag("GasB", gasB.writeToNBT(new NBTTagCompound()));
        }
        if (anySide()) {
            nbt.setByteArray("Sides", sides.clone());   // die Einstellung der Seiten reist mit
        }
        return nbt.hasNoTags() ? null : nbt;
    }

    /** Ein frisch aufgestellter Beschleuniger bekommt, was er beim Abbauen mitgenommen hat. */
    public void restoreContents(@Nullable NBTTagCompound nbt) {
        if (nbt == null || nbt.hasNoTags()) {
            return;
        }
        if (nbt.hasKey("Energy")) {
            energy.setEnergy(Math.max(0L, Math.min(CAPACITY, nbt.getLong("Energy"))));
        }
        if (nbt.hasKey("TankA")) {
            tankA.readFromNBT(nbt.getCompoundTag("TankA"));
        }
        if (nbt.hasKey("TankB")) {
            tankB.readFromNBT(nbt.getCompoundTag("TankB"));
        }
        if (nbt.hasKey("TankOut")) {
            tankOut.readFromNBT(nbt.getCompoundTag("TankOut"));
        }
        if (nbt.hasKey("GasA")) {
            gasA.readFromNBT(nbt.getCompoundTag("GasA"));
        }
        if (nbt.hasKey("GasB")) {
            gasB.readFromNBT(nbt.getCompoundTag("GasB"));
        }
        if (nbt.hasKey("Sides")) {
            readSides(nbt);
        }
        markDirty();
    }

    /** Was das Fenster braucht, ohne die Gegenstaende (die synchronisiert der Container). */
    NBTTagCompound guiState() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("TankA", tankA.writeToNBT(new NBTTagCompound()));
        nbt.setTag("TankB", tankB.writeToNBT(new NBTTagCompound()));
        nbt.setTag("TankOut", tankOut.writeToNBT(new NBTTagCompound()));
        nbt.setTag("GasA", gasA.writeToNBT(new NBTTagCompound()));
        nbt.setTag("GasB", gasB.writeToNBT(new NBTTagCompound()));
        nbt.setLong("Energy", energy.getEnergyStoredLong());
        nbt.setInteger("Progress", progress);
        nbt.setByte("Status", (byte) status.ordinal());
        nbt.setLong("Used", usedLastTick);
        nbt.setByteArray("Sides", sides.clone());
        return nbt;
    }

    /** Auf dem Client: der Stand vom Server. */
    void readGuiState(NBTTagCompound nbt) {
        tankA.setFluid(null);
        tankB.setFluid(null);
        tankOut.setFluid(null);
        tankA.readFromNBT(nbt.getCompoundTag("TankA"));
        tankB.readFromNBT(nbt.getCompoundTag("TankB"));
        tankOut.readFromNBT(nbt.getCompoundTag("TankOut"));
        gasA.readFromNBT(nbt.getCompoundTag("GasA"));
        gasB.readFromNBT(nbt.getCompoundTag("GasB"));
        energy.setEnergy(nbt.getLong("Energy"));
        progress = nbt.getInteger("Progress");
        int s = nbt.getByte("Status");
        status = s >= 0 && s < Status.values().length ? Status.values()[s] : Status.IDLE;
        usedLastTick = nbt.getLong("Used");
        readSides(nbt);
    }

    /** Auf dem Client, fuer das Fenster: der Stand vom Server. */
    public void readGuiStateClient(NBTTagCompound nbt) {
        readGuiState(nbt);
    }

    /** Das Element in Eingang A - null: keins. */
    @Nullable
    public Element inputA() {
        return input(SLOT_A, tankA, gasA);
    }

    /** Das Element in Eingang B - null: keins. */
    @Nullable
    public Element inputB() {
        return input(SLOT_B, tankB, gasB);
    }

    public GasStore gasA() {
        return gasA;
    }

    public GasStore gasB() {
        return gasB;
    }

    public FluidTank tankA() {
        return tankA;
    }

    public FluidTank tankB() {
        return tankB;
    }

    public FluidTank tankOut() {
        return tankOut;
    }

    public LongEnergyStorage energy() {
        return energy;
    }

    public int progress() {
        return progress;
    }

    public Status status() {
        return status;
    }

    public long usedLastTick() {
        return usedLastTick;
    }

    public ItemStackHandler items() {
        return items;
    }
}
