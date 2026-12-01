package net.milchmann77.milifi.compat.gc;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import micdoodle8.mods.galacticraft.core.GCBlocks;
import micdoodle8.mods.galacticraft.core.energy.tile.EnergyStorage;
import micdoodle8.mods.galacticraft.planets.asteroids.items.ItemAtmosphericValve;
import micdoodle8.mods.galacticraft.planets.mars.inventory.ContainerGasLiquefier;
import micdoodle8.mods.galacticraft.planets.mars.tile.TileEntityGasLiquefier;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.machine.MachineNetwork;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.Loader;

/**
 * Der umgebaute Gasverfluessiger von Galacticraft. core/GalacticraftTransformer
 * laesst dessen update() nach Galacticrafts eigener Grundarbeit (Akku entladen,
 * Energie annehmen) hierher springen; der Rest der Maschine bleibt, wie er ist.
 *
 * Was er tut:
 *
 * - Aus der Luft: Liegt ein Atmosphaerenventil im Eingangsplatz und ist ueber
 *   ihm Luft, zieht er das gewaehlte Gas aus der Atmosphaere seiner Welt
 *   (Atmospheres). Die Liste im Fenster zeigt alle Gase dieser Welt.
 * - Aus dem Rohr: Kommt ein Gas per Rohr, Sauerstoffleitung oder Mekanism-
 *   Leitung (Galacticrafts Eingangsseite) oder aus einem Behaelter im
 *   Eingangsplatz, verfluessigt er zuerst dieses - 1 mB Gas, 1 mB Ausgabe.
 *   Kommt "Luft" (atmosphericgases), holt er daraus das gewaehlte Gas.
 *
 * Energie: Das haeufigste Gas einer Welt kostet liquefierRfPerBucket (90.000
 * RF) je 1000 mB, jedes andere im Verhaeltnis seines Anteils dazu:
 *     RF je 1000 mB = 90.000 * Anteil(haeufigstes) / Anteil(gewaehltes)
 * Auf der Erde: Stickstoff 90.000 RF, Sauerstoff 335.573 RF, Argon 7,52 Mio.
 * RF, Xenon 808 Mrd. RF. Gas aus dem Rohr ist schon getrennt und kostet
 * immer 90.000 RF. Er nimmt so viel Energie an, wie er gerade in Fluessigkeit
 * umsetzen kann, und setzt alles in diesem Tick um: doppelt so viel Energie,
 * doppelt so viel Ausgabe - je mB bleibt es gleich. Bruchteile eines mB hebt
 * er sich auf (milifiProgress).
 *
 * Ausgabe (LiquefierGases): eine Fluessigkeit in Galacticrafts Tank (2000 mB)
 * oder ein Mekanism-Gas in einen eigenen Speicher (GAS_CAPACITY). Beides gibt er
 * auf der Ausgabeseite ab (gegenueber der Eingangsseite): Fluessigkeit an
 * Galacticrafts Rohre und alles mit Fluessigkeitstank, Gas an Mekanisms
 * Leitungen und Maschinen; Mekanism kann es auch selbst herausziehen. Ein
 * Behaelter im Ausgabeplatz (Kanister, Eimer, Zelle) wird gefuellt.
 *
 * Was gewaehlt ist und was noch offen ist, steht in den Forge-Daten der
 * TileEntity und wird mit ihr gespeichert.
 */
public final class GasLiquefierHooks {

    /** So viel Mekanism-Gas haelt er vor. */
    public static final int GAS_CAPACITY = 8000;

    /** Alle so viele Ticks bekommt ein offenes Fenster den Stand. */
    static final int SYNC_TICKS = 4;

    /** Plaetze von Galacticrafts Container: Akku, Eingang (Ventil/Behaelter), Ausgabe (Kanister). */
    static final int SLOT_BATTERY = 0;
    static final int SLOT_INPUT = 1;
    static final int SLOT_OUTPUT = 2;

    static final String TAG_GAS = "milifiGas";
    static final String TAG_PROGRESS = "milifiProgress";
    static final String TAG_PROGRESS_GAS = "milifiProgressGas";
    static final String TAG_OUT_GAS = "milifiOutGas";
    static final String TAG_OUT_AMOUNT = "milifiOutAmount";

    /** Was das Fenster an Knoepfen schickt. */
    public static final int ACTION_SELECT = 1;

    /** Warum er gerade nicht arbeitet - oder dass er arbeitet. */
    public enum Status {
        IDLE, RUNNING, NO_VALVE, NO_AIR, NO_ATMOSPHERE, NO_OUTPUT, NO_ENERGY, OUTPUT_FULL, TANK_OTHER
    }

    /** Was nur im Speicher steht: fuer das Fenster. */
    static final class Runtime {
        Status status = Status.IDLE;
        double used;
        double produced;
        String product;
        boolean piped;
        int ticks;
    }

    private static final Map<TileEntity, Runtime> RUNTIME = new WeakHashMap<TileEntity, Runtime>();

    private GasLiquefierHooks() {
    }

    static double rfPerBucket() {
        return Math.max(1.0D, Milchmann77ConfigHandler.liquefierRfPerBucket);
    }

    // ------------------------------------------------------------------
    // Aufrufe aus Galacticraft (eingesetzt von core/GalacticraftTransformer)
    // ------------------------------------------------------------------

    /** Statt des Rests von TileEntityGasLiquefier.update(). */
    public static void update(Object tile) {
        if (!(tile instanceof TileEntityGasLiquefier)) {
            return;
        }
        TileEntityGasLiquefier te = (TileEntityGasLiquefier) tile;
        World world = te.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        try {
            tick(te);
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Gasverfluessiger", e);
        }
    }

    /** Mekanism-Leitungen auf der Eingangs- und der Ausgabeseite. */
    public static boolean canTubeConnect(Object tile, EnumFacing side) {
        if (!(tile instanceof TileEntityGasLiquefier) || side == null) {
            return false;
        }
        EnumFacing input = ((TileEntityGasLiquefier) tile).getGasInputDirection();
        return side == input || side == input.getOpposite();
    }

    /** Mekanism darf auf der Ausgabeseite das Gas herausziehen, das er gemacht hat. */
    public static boolean canDrawGas(Object tile, EnumFacing side, Object gas) {
        if (!(tile instanceof TileEntityGasLiquefier) || !Loader.isModLoaded("mekanism")) {
            return false;
        }
        TileEntityGasLiquefier te = (TileEntityGasLiquefier) tile;
        if (side != null && side != te.getGasInputDirection().getOpposite()) {
            return false;
        }
        NBTTagCompound data = te.getTileData();
        String stored = data.getString(TAG_OUT_GAS);
        return !stored.isEmpty() && data.getInteger(TAG_OUT_AMOUNT) > 0 && stored.equals(MekanismGases.name(gas));
    }

    /** Mekanism zieht Gas heraus. */
    @Nullable
    public static mekanism.api.gas.GasStack drawGas(Object tile, EnumFacing side, int amount, boolean doTransfer) {
        if (!(tile instanceof TileEntityGasLiquefier) || !Loader.isModLoaded("mekanism")) {
            return null;
        }
        TileEntityGasLiquefier te = (TileEntityGasLiquefier) tile;
        if (side != null && side != te.getGasInputDirection().getOpposite()) {
            return null;
        }
        NBTTagCompound data = te.getTileData();
        String stored = data.getString(TAG_OUT_GAS);
        int have = data.getInteger(TAG_OUT_AMOUNT);
        int taken = Math.min(amount, have);
        if (stored.isEmpty() || taken <= 0) {
            return null;
        }
        if (doTransfer) {
            setGas(data, stored, have - taken);
            te.markDirty();
        }
        return MekanismGases.stack(stored, taken);
    }

    // ------------------------------------------------------------------
    // Ablauf
    // ------------------------------------------------------------------

    static Runtime runtime(TileEntity te) {
        Runtime rt = RUNTIME.get(te);
        if (rt == null) {
            rt = new Runtime();
            RUNTIME.put(te, rt);
        }
        return rt;
    }

    static void tick(TileEntityGasLiquefier te) {
        World world = te.getWorld();
        Runtime rt = runtime(te);
        NBTTagCompound data = te.getTileData();
        EnergyStorage storage = te.storage;
        Atmospheres.Atmosphere air = Atmospheres.of(world);

        emptyInputContainer(te);
        fillOutputContainer(te);

        rt.used = 0.0D;
        rt.produced = 0.0D;
        rt.piped = false;

        // Was er machen soll und was es kostet
        FluidStack piped = te.gasTank.getFluid();
        boolean hasPiped = piped != null && piped.amount > 0 && piped.getFluid() != null;
        boolean pipedAir = hasPiped && "atmosphericgases".equals(piped.getFluid().getName());
        String product;
        double rfPerMb;
        double inputPerMb;     // so viel mB aus dem Gastank je mB Ausgabe (0: aus der Luft)
        if (hasPiped && !pipedAir) {
            product = LiquefierGases.gasOfFluid(piped.getFluid());
            rfPerMb = rfPerBucket() / 1000.0D;
            inputPerMb = 1.0D;
            rt.piped = true;
            if (product == null) {
                idle(te, rt, storage, Status.NO_OUTPUT);
                return;
            }
        } else {
            if (air.isEmpty()) {
                idle(te, rt, storage, Status.NO_ATMOSPHERE);
                return;
            }
            if (!pipedAir) {
                if (!(inventory(te).getStackInSlot(SLOT_INPUT).getItem() instanceof ItemAtmosphericValve)) {
                    idle(te, rt, storage, Status.NO_VALVE);
                    return;
                }
                if (!openAir(world, te)) {
                    idle(te, rt, storage, Status.NO_AIR);
                    return;
                }
            }
            product = selected(te, air);
            double share = share(air, product);
            if (product == null || share <= 0.0D) {
                idle(te, rt, storage, Status.NO_OUTPUT);
                return;
            }
            rfPerMb = rfPerBucket() * air.maxShare() / share / 1000.0D;
            // Aus Luft im Gastank: je mB des Gases so viel Luft, wie es Anteil daran hat.
            inputPerMb = pipedAir ? total(air) / share : 0.0D;
            rt.piped = pipedAir;
        }
        rt.product = product;
        LiquefierGases.Output out = LiquefierGases.output(product);
        if (out == null) {
            idle(te, rt, storage, Status.NO_OUTPUT);
            return;
        }

        // Wie viel noch hineinpasst
        int room;
        if (out.isGas()) {
            String stored = data.getString(TAG_OUT_GAS);
            int amount = data.getInteger(TAG_OUT_AMOUNT);
            if (amount > 0 && !stored.equals(out.gas)) {
                idle(te, rt, storage, Status.TANK_OTHER);
                return;
            }
            room = GAS_CAPACITY - amount;
        } else {
            FluidTank tank = te.liquidTank;
            FluidStack in = tank.getFluid();
            if (in != null && in.amount > 0 && in.getFluid() != out.fluid) {
                idle(te, rt, storage, Status.TANK_OTHER);
                return;
            }
            room = tank.getCapacity() - tank.getFluidAmount();
        }
        if (inputPerMb > 0.0D) {
            room = (int) Math.min(room, Math.floor(piped.amount / inputPerMb));
        }

        // Was offen ist, gehoert zu genau diesem Produkt
        double progress = data.getDouble(TAG_PROGRESS);
        if (!product.equals(data.getString(TAG_PROGRESS_GAS))) {
            progress = 0.0D;
            data.setString(TAG_PROGRESS_GAS, product);
        }
        double open = Math.max(0.0D, room - progress);
        double usable = open * rfPerMb;
        float stored = storage.getEnergyStoredGC();
        double use = Math.min(stored, usable);

        // So viel nimmt er bis zum naechsten Tick an: was er dann umsetzen kann.
        float headroom = (float) Math.min(1.0e30D, Math.max(0.0D, usable - (stored - use)));
        storage.setCapacity(Math.max(stored, (stored - (float) use) + headroom) + 1.0F);
        storage.setMaxReceive(Math.max(1.0F, headroom));

        if (room <= 0) {
            idle(te, rt, storage, Status.OUTPUT_FULL);
            push(te, out);
            return;
        }
        if (use <= 0.0D) {
            rt.status = Status.NO_ENERGY;
            push(te, out);
            sync(te, rt, air);
            return;
        }
        storage.extractEnergyGCnoMax((float) use, false);
        progress += use / rfPerMb;
        rt.used = use;
        rt.produced = use / rfPerMb;
        rt.status = Status.RUNNING;
        int whole = (int) Math.floor(progress + 1.0e-9D);
        if (whole > 0) {
            whole = Math.min(whole, room);
            if (out.isGas()) {
                setGas(data, out.gas, data.getInteger(TAG_OUT_AMOUNT) + whole);
            } else {
                te.liquidTank.fill(new FluidStack(out.fluid, whole), true);
            }
            if (inputPerMb > 0.0D) {
                te.gasTank.drain((int) Math.min(piped.amount, Math.ceil(whole * inputPerMb)), true);
            }
            progress -= whole;
        }
        data.setDouble(TAG_PROGRESS, Math.max(0.0D, progress));
        te.markDirty();
        push(te, out);
        sync(te, rt, air);
    }

    private static void idle(TileEntityGasLiquefier te, Runtime rt, EnergyStorage storage, Status why) {
        rt.status = why;
        // Nichts zu tun: keine Energie mehr annehmen, als schon da ist.
        float stored = storage.getEnergyStoredGC();
        storage.setCapacity(Math.max(stored, 1.0F));
        storage.setMaxReceive(0.0F);
        sync(te, rt, Atmospheres.of(te.getWorld()));
    }

    /** Ist ueber ihm Luft (oder Galacticrafts atembare Luft)? */
    static boolean openAir(World world, TileEntity te) {
        IBlockState above = world.getBlockState(te.getPos().up());
        Block block = above.getBlock();
        return above.getMaterial() == Material.AIR || block == GCBlocks.breatheableAir
                || block == GCBlocks.brightBreatheableAir;
    }

    /** Das gewaehlte Gas - wenn nichts (Gueltiges) gewaehlt ist, das haeufigste, das sich verfluessigen laesst. */
    @Nullable
    static String selected(TileEntityGasLiquefier te, Atmospheres.Atmosphere air) {
        String chosen = te.getTileData().getString(TAG_GAS);
        if (!chosen.isEmpty() && share(air, chosen) > 0.0D && LiquefierGases.output(chosen) != null) {
            return chosen;
        }
        for (Atmospheres.Part part : air.parts) {
            if (LiquefierGases.output(part.gas) != null) {
                return part.gas;
            }
        }
        return null;
    }

    static double share(Atmospheres.Atmosphere air, @Nullable String gas) {
        if (gas == null) {
            return 0.0D;
        }
        for (Atmospheres.Part part : air.parts) {
            if (part.gas.equals(gas)) {
                return part.share;
            }
        }
        return 0.0D;
    }

    static double total(Atmospheres.Atmosphere air) {
        double sum = 0.0D;
        for (Atmospheres.Part part : air.parts) {
            sum += part.share;
        }
        return sum;
    }

    static void setGas(NBTTagCompound data, String gas, int amount) {
        if (amount <= 0) {
            data.removeTag(TAG_OUT_GAS);
            data.removeTag(TAG_OUT_AMOUNT);
        } else {
            data.setString(TAG_OUT_GAS, gas);
            data.setInteger(TAG_OUT_AMOUNT, amount);
        }
    }

    // ------------------------------------------------------------------
    // Behaelter und Nachbarn
    // ------------------------------------------------------------------

    /** Galacticrafts Plaetze - ueber IInventory, wie Minecraft sie anspricht. */
    static net.minecraft.inventory.IInventory inventory(TileEntityGasLiquefier te) {
        return (net.minecraft.inventory.IInventory) te;
    }

    /** Ein Behaelter mit Gas im Eingangsplatz: in Galacticrafts Gastank. */
    private static void emptyInputContainer(TileEntityGasLiquefier te) {
        ItemStack stack = inventory(te).getStackInSlot(SLOT_INPUT);
        if (stack.isEmpty() || stack.getCount() != 1 || stack.getItem() instanceof ItemAtmosphericValve) {
            return;
        }
        FluidStack contained = FluidUtil.getFluidContained(stack);
        if (contained == null || LiquefierGases.gasOfFluid(contained.getFluid()) == null
                && !"atmosphericgases".equals(contained.getFluid().getName())) {
            return;
        }
        FluidActionResult result = FluidUtil.tryEmptyContainer(stack, te.gasTank, te.gasTank.getCapacity(), null, true);
        if (result.isSuccess()) {
            inventory(te).setInventorySlotContents(SLOT_INPUT, result.getResult());
        }
    }

    /** Ein Behaelter im Ausgabeplatz (Kanister, Eimer, Zelle) bekommt die Fluessigkeit. */
    private static void fillOutputContainer(TileEntityGasLiquefier te) {
        ItemStack stack = inventory(te).getStackInSlot(SLOT_OUTPUT);
        if (stack.isEmpty() || stack.getCount() != 1 || te.liquidTank.getFluidAmount() <= 0) {
            return;
        }
        FluidActionResult result = FluidUtil.tryFillContainer(stack, te.liquidTank, te.liquidTank.getFluidAmount(),
                null, true);
        if (result.isSuccess()) {
            inventory(te).setInventorySlotContents(SLOT_OUTPUT, result.getResult());
        }
    }

    private static Method produceOutput;
    private static boolean produceOutputSearched;

    /** Ausgabe auf der Ausgabeseite abgeben: Fluessigkeit und Mekanism-Gas. */
    static void push(TileEntityGasLiquefier te, LiquefierGases.Output out) {
        World world = te.getWorld();
        EnumFacing side = te.getGasInputDirection().getOpposite();
        if (te.liquidTank.getFluidAmount() > 0) {
            // Erst Galacticrafts eigene Rohre (die ziehen nicht selbst), dann alles mit Tank.
            gcProduceOutput(te, side);
            FluidStack fluid = te.liquidTank.getFluid();
            TileEntity next = world.getTileEntity(te.getPos().offset(side));
            if (fluid != null && fluid.amount > 0 && next != null) {
                IFluidHandler target = null;
                try {
                    if (next.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side.getOpposite())) {
                        target = next.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                                side.getOpposite());
                    }
                } catch (RuntimeException e) {
                    target = null;
                }
                if (target != null) {
                    int accepted = target.fill(fluid.copy(), false);
                    if (accepted > 0) {
                        FluidStack drained = te.liquidTank.drain(accepted, true);
                        if (drained != null) {
                            target.fill(drained, true);
                        }
                    }
                }
            }
        }
        NBTTagCompound data = te.getTileData();
        int gas = data.getInteger(TAG_OUT_AMOUNT);
        if (gas > 0 && Loader.isModLoaded("mekanism")) {
            String name = data.getString(TAG_OUT_GAS);
            int given = MekanismGases.push(world, te, side, name, gas);
            if (given > 0) {
                setGas(data, name, gas - given);
                te.markDirty();
            }
        }
    }

    private static void gcProduceOutput(TileEntityGasLiquefier te, EnumFacing side) {
        if (!produceOutputSearched) {
            produceOutputSearched = true;
            try {
                produceOutput = TileEntityGasLiquefier.class.getDeclaredMethod("produceOutput", EnumFacing.class);
                produceOutput.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                produceOutput = null;
            }
        }
        if (produceOutput != null) {
            try {
                produceOutput.invoke(te, side);
            } catch (ReflectiveOperationException | RuntimeException e) {
                produceOutput = null;
            }
        }
    }

    // ------------------------------------------------------------------
    // Fenster
    // ------------------------------------------------------------------

    private static Field containerTile;
    private static boolean containerTileSearched;

    /** Die Maschine hinter Galacticrafts Container - oder null. */
    @Nullable
    static TileEntityGasLiquefier tileOf(Container container) {
        if (!(container instanceof ContainerGasLiquefier)) {
            return null;
        }
        if (!containerTileSearched) {
            containerTileSearched = true;
            try {
                containerTile = ContainerGasLiquefier.class.getDeclaredField("tileEntity");
                containerTile.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                containerTile = null;
            }
        }
        try {
            Object te = containerTile == null ? null : containerTile.get(container);
            return te instanceof TileEntityGasLiquefier ? (TileEntityGasLiquefier) te : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Alle paar Ticks: wer das Fenster dieser Maschine offen hat, bekommt den Stand. */
    static void sync(TileEntityGasLiquefier te, Runtime rt, Atmospheres.Atmosphere air) {
        if (rt.ticks++ % SYNC_TICKS != 0) {
            return;
        }
        NBTTagCompound state = null;
        for (EntityPlayer player : te.getWorld().playerEntities) {
            if (player instanceof EntityPlayerMP && tileOf(player.openContainer) == te) {
                if (state == null) {
                    state = state(te, rt, air);
                }
                MachineNetwork.sendState((EntityPlayerMP) player, te.getPos(), state);
            }
        }
    }

    /** Was das Fenster anzeigt: Luft der Welt mit Preisen, Auswahl, Tanks, Energie, Status. */
    static NBTTagCompound state(TileEntityGasLiquefier te, Runtime rt, Atmospheres.Atmosphere air) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("Body", air.body);
        nbt.setDouble("Base", rfPerBucket());
        nbt.setBoolean("Measured", air.measured);
        NBTTagList gases = new NBTTagList();
        for (Atmospheres.Part part : air.parts) {
            NBTTagCompound gas = new NBTTagCompound();
            gas.setString("Key", part.gas);
            gas.setDouble("Share", part.share);
            gas.setDouble("RfPerBucket", rfPerBucket() * air.maxShare() / part.share);
            LiquefierGases.Output out = LiquefierGases.output(part.gas);
            if (out != null) {
                gas.setString("Out", out.isGas() ? "gas:" + out.gas : "fluid:" + out.fluid.getName());
            }
            gases.appendTag(gas);
        }
        nbt.setTag("Gases", gases);
        String selected = selected(te, air);
        nbt.setString("Selected", selected == null ? "" : selected);
        nbt.setString("Product", rt.product == null ? "" : rt.product);
        nbt.setBoolean("Piped", rt.piped);
        nbt.setByte("Status", (byte) rt.status.ordinal());
        nbt.setDouble("Used", rt.used);
        nbt.setDouble("Produced", rt.produced);
        nbt.setDouble("Progress", te.getTileData().getDouble(TAG_PROGRESS));
        nbt.setFloat("Energy", te.storage.getEnergyStoredGC());
        nbt.setTag("GasTank", te.gasTank.writeToNBT(new NBTTagCompound()));
        nbt.setTag("LiquidTank", te.liquidTank.writeToNBT(new NBTTagCompound()));
        NBTTagCompound data = te.getTileData();
        nbt.setString("OutGas", data.getString(TAG_OUT_GAS));
        nbt.setInteger("OutAmount", data.getInteger(TAG_OUT_AMOUNT));
        if (Loader.isModLoaded("mekanism") && !data.getString(TAG_OUT_GAS).isEmpty()) {
            String name = MekanismGases.localized(data.getString(TAG_OUT_GAS));
            if (name != null) {
                nbt.setString("OutGasName", name);
            }
        }
        return nbt;
    }

    /** Ein Knopf im Fenster - nur von jemandem, der genau dieses Fenster offen hat. */
    public static void action(EntityPlayerMP player, MachineNetwork.Action action) {
        TileEntity te = player.world.getTileEntity(action.pos);
        if (!(te instanceof TileEntityGasLiquefier) || tileOf(player.openContainer) != te) {
            return;
        }
        TileEntityGasLiquefier liquefier = (TileEntityGasLiquefier) te;
        if (action.action == ACTION_SELECT) {
            Atmospheres.Atmosphere air = Atmospheres.of(te.getWorld());
            if (action.value >= 0 && action.value < air.parts.size()) {
                String gas = air.parts.get(action.value).gas;
                if (LiquefierGases.output(gas) != null) {
                    liquefier.getTileData().setString(TAG_GAS, gas);
                    liquefier.markDirty();
                    Runtime rt = runtime(te);
                    rt.ticks = 0;
                    sync(liquefier, rt, air);
                }
            }
        }
    }

    /** Fuer das Fenster: eine Fluessigkeit nach Namen. */
    @Nullable
    public static Fluid fluid(String name) {
        return net.minecraftforge.fluids.FluidRegistry.getFluid(name);
    }
}
