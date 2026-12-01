package net.milchmann77.milifi.compat.ic2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import ic2.api.reactor.IReactor;
import ic2.core.block.reactor.tileentity.TileEntityNuclearReactorElectric;
import ic2.core.block.reactor.tileentity.TileEntityReactorChamberElectric;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Forge Energy (FE) aus dem Reaktor von IC2 - fuer Mekanism, Thermal Dynamics,
 * Ender IO und alles andere, was FE kennt.
 *
 * Ueber IC2s Energienetz kommt nie mehr als 8192 EU/t heraus (der Reaktor ist
 * Stufe 5), und an die Kammern eines vollen Reaktors gehen fremde Kabel nicht.
 * Darum bekommt der Reaktor einen FE-Speicher; die Kammern reichen
 * Faehigkeiten, die sie selbst nicht haben, an ihren Reaktor weiter
 * (TileEntityReactorChamberElectric.getCapability) - so gehen die Kabel an
 * jede Kammer und an den Reaktor.
 *
 * - 1 EU = 1 FE: Im Modpack ist jede Energieeinheit gleich viel wert (siehe
 *   core/EnergyUnitTransformer), Mekanism rechnet dort 1 FE = 1 J = 1 EU.
 *   Mit IC2-Kabel und Mekanism-Kabel kommt also gleich viel an.
 * - Je Tick gibt es zusammen hoechstens, was der Reaktor gerade erzeugt
 *   (Leistung * 5 * "nuclear" aus der ic2.ini): Was IC2s Energienetz nimmt
 *   und was als FE abfliesst, teilt sich diese Menge (Ledger). Mehr Kabel
 *   heisst nicht mehr Energie. Dafuer sieht core/Ic2Transformer in IC2 nach:
 *   drawEnergy meldet, was das Energienetz genommen hat, und getOfferedEnergy
 *   bietet ihm nur noch an, was uebrig ist.
 * - Mekanisms Kabel ziehen selbst; Thermal Dynamics und andere ziehen nicht,
 *   sie wollen beliefert werden. Darum schiebt der Reaktor am Ende jedes Ticks,
 *   was dann noch uebrig ist, an alle Nachbarn seiner Seiten und Kammern, die
 *   FE annehmen (push).
 * - FE kennt nur ganze Einheiten, der Reaktor erzeugt Kommazahlen (etwa
 *   19.660,8 EU/t). Den Bruchteil, den FE in einem Tick nicht mitnehmen kann,
 *   nimmt der Reaktor in den naechsten Tick mit (Ledger.carry): Es fliessen im
 *   Wechsel 19.660 und 19.661 FE, im Schnitt genau 19.660,8. Ganze EU, die
 *   keiner nimmt, verfallen weiter - der Reaktor haelt hoechstens den
 *   Bruchteil einer EU zurueck.
 * - Mekanism rechnet selbst mit Kommazahlen: Seine Kabel und Maschinen bekommen
 *   beim Schieben Joule ueber Mekanisms eigene Schnittstelle (MekanismEnergy),
 *   jeden Tick genau 19.660,8.
 *
 * Nur registrieren, wenn IC2 da ist.
 */
public final class ReactorEnergy {

    static final ResourceLocation KEY = new ResourceLocation(Milchmann77Constants.MODID, "reactor_energy");

    /** Forge Energy je EU - im Modpack 1:1. */
    public static final int FE_PER_EU = 1;

    /** Rundungsspielraum fuer Kommazahlen. */
    static final double EPSILON = 1.0E-9D;

    /** Mit Mekanism bekommen seine Abnehmer Kommazahlen (MekanismEnergy). */
    private static final boolean MEKANISM = Loader.isModLoaded("mekanism");

    /** Alle Reaktoren mit FE-Speicher - schwach gehalten, verschwinden mit ihrer TileEntity. */
    private static final Map<TileEntity, Boolean> REACTORS =
            Collections.synchronizedMap(new WeakHashMap<TileEntity, Boolean>());

    private ReactorEnergy() {
    }

    @SubscribeEvent
    public static void onAttach(AttachCapabilitiesEvent<TileEntity> event) {
        if (event.getObject() instanceof TileEntityNuclearReactorElectric) {
            TileEntityNuclearReactorElectric reactor = (TileEntityNuclearReactorElectric) event.getObject();
            event.addCapability(KEY, new Provider(new Output(reactor)));
            REACTORS.put(reactor, Boolean.TRUE);
        }
    }

    // ------------------------------------------------------------------
    // Aufrufe aus IC2 (eingesetzt von core/Ic2Transformer)
    // ------------------------------------------------------------------

    /**
     * Am Ende von getOfferedEnergy: IC2s Energienetz bekommt nur angeboten, was
     * in diesem Tick noch nicht genommen ist.
     */
    public static double offered(double generated, Object reactor) {
        Output output = output(reactor);
        if (output == null) {
            return generated;
        }
        return output.ledger(generated).left();
    }

    /** Am Anfang von drawEnergy: so viel EU hat IC2s Energienetz gerade genommen. */
    public static void drawn(Object reactor, double eu) {
        Output output = output(reactor);
        if (output != null && eu > 0.0D) {
            output.ledger(output.generated()).ic2 += eu;
        }
    }

    /**
     * Statt getOfferedEnergy in getReactorEUEnergyOutput: Was der Reaktor
     * erzeugt, nicht was davon noch uebrig ist - fuer Anzeigen anderer Mods.
     */
    public static double generated(Object reactor) {
        if (!(reactor instanceof IReactor)) {
            return 0.0D;
        }
        return (double) (((IReactor) reactor).getReactorEnergyOutput() * FuelRods.EU_PER_PULSE
                * NuclearConfig.nuclear());
    }

    @Nullable
    private static Output output(Object reactor) {
        if (!(reactor instanceof TileEntity)) {
            return null;
        }
        try {
            IEnergyStorage storage = ((TileEntity) reactor).getCapability(CapabilityEnergy.ENERGY, null);
            return storage instanceof Output ? (Output) storage : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Der laufende Server-Tick - gleich fuer alle Welten und von Anfang bis Ende des Ticks. */
    static long serverTick() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        return server == null ? Long.MIN_VALUE : server.getTickCounter();
    }

    // ------------------------------------------------------------------
    // An Nachbarn schieben, die nicht selbst ziehen
    // ------------------------------------------------------------------

    /**
     * Am Ende des Welt-Ticks, nach IC2s Energienetz (das laeuft am Anfang oder
     * am Ende mit normaler Prioritaet): was uebrig ist, an die Nachbarn.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        List<TileEntity> reactors;
        synchronized (REACTORS) {
            if (REACTORS.isEmpty()) {
                return;
            }
            reactors = new ArrayList<TileEntity>(REACTORS.keySet());
        }
        for (TileEntity te : reactors) {
            if (te.getWorld() != event.world || te.isInvalid() || !event.world.isBlockLoaded(te.getPos())) {
                continue;
            }
            try {
                push((TileEntityNuclearReactorElectric) te);
            } catch (RuntimeException | LinkageError e) {
                TickGuard.fail("Reaktor-Energie", e);
            }
        }
    }

    static void push(TileEntityNuclearReactorElectric reactor) {
        Output output = output(reactor);
        if (output == null) {
            return;
        }
        World world = reactor.getWorld();
        BlockPos center = reactor.getPos();
        List<BlockPos> faces = new ArrayList<BlockPos>(7);
        faces.add(center);
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos pos = center.offset(side);
            if (world.isBlockLoaded(pos) && world.getTileEntity(pos) instanceof TileEntityReactorChamberElectric) {
                faces.add(pos);
            }
        }
        for (BlockPos from : faces) {
            for (EnumFacing side : EnumFacing.VALUES) {
                double left = output.left();
                if (left <= EPSILON) {
                    return;
                }
                BlockPos to = from.offset(side);
                if (!world.isBlockLoaded(to)) {
                    continue;
                }
                TileEntity neighbour = world.getTileEntity(to);
                if (neighbour == null || neighbour == reactor || neighbour instanceof TileEntityReactorChamberElectric
                        || neighbour instanceof TileEntityNuclearReactorElectric) {
                    continue;
                }
                EnumFacing face = side.getOpposite();
                if (MEKANISM) {
                    // Mekanism nimmt Kommazahlen - dann nicht auch noch FE an denselben Nachbarn
                    double taken = MekanismEnergy.push(neighbour, face, left);
                    if (taken > 0.0D) {
                        output.take(taken);
                        continue;
                    }
                }
                int whole = Output.fe(left);
                if (whole <= 0) {
                    continue;
                }
                IEnergyStorage target = receiver(neighbour, face);
                if (target == null) {
                    continue;
                }
                int accepted = target.receiveEnergy(whole, true);
                if (accepted > 0) {
                    int taken = output.extractEnergy(accepted, false);
                    target.receiveEnergy(taken, false);
                }
            }
        }
    }

    @Nullable
    private static IEnergyStorage receiver(TileEntity te, EnumFacing side) {
        try {
            if (!te.hasCapability(CapabilityEnergy.ENERGY, side)) {
                return null;
            }
            IEnergyStorage storage = te.getCapability(CapabilityEnergy.ENERGY, side);
            return storage != null && storage.canReceive() ? storage : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Speicher
    // ------------------------------------------------------------------

    /** Haengt den Speicher an. */
    static final class Provider implements ICapabilityProvider {
        final Output output;

        Provider(Output output) {
            this.output = output;
        }

        @Override
        public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
            return capability != null && capability == CapabilityEnergy.ENERGY;
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
            return capability != null && capability == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(output) : null;
        }
    }

    /**
     * Was in einem Tick schon genommen wurde, in EU: von IC2s Energienetz und
     * als FE (oder an Mekanism). Beginnt mit jedem Server-Tick bei null.
     */
    static final class Ledger {
        long tick = Long.MIN_VALUE;
        double generated;
        double ic2;
        double fe;
        /**
         * Der Bruchteil einer EU, der im Tick davor uebrig blieb, weil FE nur
         * ganze Einheiten nimmt - er kommt in diesem Tick dazu.
         */
        double carry;

        /** Was in diesem Tick noch zu haben ist, in EU. */
        double left() {
            return Math.max(0.0D, generated + carry - ic2 - fe);
        }
    }

    /**
     * Der FE-Speicher: zum Herausziehen, was der Reaktor in diesem Tick noch
     * abgeben kann. Hineinladen geht nicht.
     */
    static final class Output implements IEnergyStorage {
        private final TileEntity reactor;
        private final Ledger ledger = new Ledger();

        Output(TileEntity reactor) {
            this.reactor = reactor;
        }

        double generated() {
            double eu = ReactorEnergy.generated(reactor);
            return eu > 0.0D ? eu : 0.0D;
        }

        /**
         * Der Stand dieses Ticks - mit einem neuen Tick wieder bei null. Vom Tick
         * davor geht nur der Bruchteil mit, der unter einer EU blieb; ganze EU,
         * die keiner genommen hat, verfallen. Nach einer Luecke (Chunk entladen)
         * geht nichts mit.
         */
        Ledger ledger(double generated) {
            long now = serverTick();
            if (now != ledger.tick) {
                double rest = now == ledger.tick + 1 ? ledger.left() : 0.0D;
                double fraction = rest - Math.floor(rest + EPSILON);
                ledger.carry = fraction > EPSILON ? fraction : 0.0D;
                ledger.tick = now;
                ledger.ic2 = 0.0D;
                ledger.fe = 0.0D;
            }
            ledger.generated = generated > 0.0D ? generated : 0.0D;
            return ledger;
        }

        /** Was in diesem Tick noch zu haben ist, in EU, mit Bruchteil. */
        double left() {
            return ledger(generated()).left();
        }

        /** Als Kommazahl abgegeben (an Mekanism), in EU. */
        void take(double eu) {
            if (eu > 0.0D) {
                ledger(generated()).fe += eu;
            }
        }

        /** Ganze FE aus EU, abgerundet. */
        static int fe(double eu) {
            double fe = Math.floor(eu * FE_PER_EU + EPSILON);
            return fe >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0.0D, fe);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            if (maxExtract <= 0) {
                return 0;
            }
            Ledger now = ledger(generated());
            int extracted = Math.min(maxExtract, fe(now.left()));
            if (!simulate && extracted > 0) {
                now.fe += (double) extracted / FE_PER_EU;
            }
            return extracted;
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return fe(ledger(generated()).left());
        }

        @Override
        public int getMaxEnergyStored() {
            // + 1: mit dem Bruchteil aus dem Tick davor ist bis zu eine FE mehr da
            return Math.max(1, fe(generated() + 1.0D));
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }
}
