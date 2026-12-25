package net.milchmann77.milifi.tileentity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Das Unterwerk: speist die Oberleitung von Immersive Railroading, unter deren Mast (oder Gleis mit
 * Fahrdraht) es steht - das ganze damit verbundene Netz (compat/ir/CatenaryGrid).
 *
 * Aus dem Versorgungsnetz laedt es sich nur bis zur Ladegrenze (chargeLimit, ab Werk 2^30 von 2^31 RF):
 * es holt sich RF aus Energiebloecken nebenan und nimmt an, was Kabel bringen, beides von allen Seiten
 * und ohne Grenze je Tick. Der Platz darueber bleibt fuer die Energie bremsender Loks (feed,
 * compat/ir/ElectricTrains), bis es ganz voll ist. Solange mehr als die Ladegrenze drin ist, kommt
 * nichts Neues aus dem Versorgungsnetz.
 *
 * Mehrere Unterwerke am selben Netz zaehlen zusammen: Zuerst geht weg, was ueber ihrer Ladegrenze liegt,
 * dann gibt das der Lok naechste zuerst. Abgeben kann es nur an Loks - andere Mods koennen nichts
 * herausziehen. Die geladenen Unterwerke einer Welt stehen in einer Liste (nach Position), nur auf dem
 * Server.
 */
public class TileEntitySubstation extends TileEntity implements ITickable {

    private static final Map<World, Map<BlockPos, TileEntitySubstation>> LOADED =
            new WeakHashMap<World, Map<BlockPos, TileEntitySubstation>>();
    /** So viele Ticks Pause, wenn die Bloecke nebenan nichts hergaben. */
    static final int PULL_PAUSE = 10;

    private long energy;
    private int pullPause;
    /** Abgegeben im laufenden und im letzten Tick, und an wie viele Loks. */
    private long drawnNow;
    private long drawnLast;
    private int trainsNow;
    private int trainsLast;
    private long tickNow = -1;
    /** Von bremsenden Loks zurueckgespeist, insgesamt (RF). */
    private long recovered;

    private final IEnergyStorage input = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            long put = Math.max(0, Math.min(maxReceive, chargeLimit() - energy));
            if (!simulate && put > 0) {
                energy += put;
                markDirty();
            }
            return (int) put;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, energy);
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, capacity());
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };

    /** So viel RF passt hinein (ab Werk 2^31). */
    public static long capacity() {
        return Math.max(1000L, (long) Milchmann77ConfigHandler.irSubstationStorage);
    }

    /** Bis hierhin laedt es sich aus dem Versorgungsnetz (ab Werk die Haelfte, 2^30 RF). */
    public static long chargeLimit() {
        return capacity() * Math.max(0, Math.min(100, Milchmann77ConfigHandler.irSubstationChargePercent)) / 100;
    }

    public long getEnergy() {
        return energy;
    }

    /** Von bremsenden Loks insgesamt zurueckgespeist (RF). */
    public long getRecovered() {
        return recovered;
    }

    public long getDrawnLastTick() {
        roll();
        return world != null && world.getTotalWorldTime() - tickNow <= 1 ? drawnLast : 0;
    }

    public int getTrainsLastTick() {
        roll();
        return world != null && world.getTotalWorldTime() - tickNow <= 1 ? trainsLast : 0;
    }

    /** Fuellstand 0..15 fuer den Komparator. */
    public int comparator() {
        long cap = capacity();
        return energy <= 0 ? 0 : (int) Math.max(1, Math.min(15, energy * 15 / cap));
    }

    private void roll() {
        if (world == null) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (now != tickNow) {
            drawnLast = now - tickNow == 1 ? drawnNow : 0;
            trainsLast = now - tickNow == 1 ? trainsNow : 0;
            drawnNow = 0;
            trainsNow = 0;
            tickNow = now;
        }
    }

    private long give(long amount) {
        long put = Math.max(0, Math.min(amount, capacity() - energy));
        if (put > 0) {
            energy += put;
            recovered += put;
            markDirty();
        }
        return put;
    }

    private long take(long amount) {
        roll();
        long got = Math.min(energy, Math.max(0, amount));
        if (got > 0) {
            energy -= got;
            drawnNow += got;
            trainsNow++;
            markDirty();
        }
        return got;
    }

    // ------------------------------------------------------------------
    // Laden aus dem Versorgungsnetz
    // ------------------------------------------------------------------

    /** Unter der Ladegrenze: RF aus den Energiebloecken nebenan holen, bis sie wieder erreicht ist. */
    @Override
    public void update() {
        if (world == null || world.isRemote || --pullPause > 0) {
            return;
        }
        pullPause = 0;
        long missing = chargeLimit() - energy;
        if (missing <= 0) {
            return;
        }
        try {
            if (pull(missing) <= 0) {
                pullPause = PULL_PAUSE;
            }
        } catch (RuntimeException e) {
            pullPause = PULL_PAUSE;
            TickGuard.fail("Unterwerk", e);
        }
    }

    /** Holt bis zu amount RF aus den Bloecken an den sechs Seiten, die Forge Energy abgeben. */
    private long pull(long amount) {
        long got = 0;
        for (EnumFacing side : EnumFacing.VALUES) {
            if (got >= amount) {
                break;
            }
            BlockPos at = pos.offset(side);
            TileEntity tile = world.isBlockLoaded(at) ? world.getTileEntity(at) : null;
            EnumFacing face = side.getOpposite();
            if (tile == null || !tile.hasCapability(CapabilityEnergy.ENERGY, face)) {
                continue;
            }
            IEnergyStorage source = tile.getCapability(CapabilityEnergy.ENERGY, face);
            if (source == null || !source.canExtract()) {
                continue;
            }
            int taken = source.extractEnergy((int) Math.min(Integer.MAX_VALUE, amount - got), false);
            if (taken > 0) {
                got += taken;
                energy += taken;
                markDirty();
            }
        }
        return got;
    }

    // ------------------------------------------------------------------
    // Fuer die Loks
    // ------------------------------------------------------------------

    /** Positionen der geladenen Unterwerke dieser Welt. */
    public static Set<BlockPos> loadedPositions(World world) {
        Map<BlockPos, TileEntitySubstation> all = LOADED.get(world);
        return all == null ? Collections.<BlockPos>emptySet() : Collections.unmodifiableSet(all.keySet());
    }

    /** Die geladenen dieser Unterwerke, das naechste zu x/z zuerst. */
    static List<TileEntitySubstation> loaded(World world, BlockPos[] feeders, double x, double z) {
        Map<BlockPos, TileEntitySubstation> all = LOADED.get(world);
        if (all == null || all.isEmpty() || feeders == null || feeders.length == 0) {
            return Collections.emptyList();
        }
        List<TileEntitySubstation> found = new ArrayList<TileEntitySubstation>();
        List<Double> distances = new ArrayList<Double>();
        for (BlockPos feeder : feeders) {
            TileEntitySubstation s = feeder == null ? null : all.get(feeder);
            if (s == null || s.isInvalid()) {
                continue;
            }
            double dx = s.pos.getX() + 0.5 - x;
            double dz = s.pos.getZ() + 0.5 - z;
            double d = dx * dx + dz * dz;
            int i = 0;
            while (i < distances.size() && distances.get(i) <= d) {
                i++;
            }
            found.add(i, s);
            distances.add(i, Double.valueOf(d));
        }
        return found;
    }

    /**
     * Nimmt bis zu amount RF aus diesen Unterwerken (den geladenen). Zuerst, was ueber ihrer Ladegrenze
     * liegt - zurueckgespeiste Energie; so holt keins etwas Neues aus dem Versorgungsnetz, solange ein
     * anderes am selben Netz noch davon hat -, dann den Rest. Beides beim naechsten zuerst.
     */
    public static long draw(World world, BlockPos[] feeders, double x, double z, long amount) {
        if (amount <= 0) {
            return 0;
        }
        List<TileEntitySubstation> all = loaded(world, feeders, x, z);
        long[] share = new long[all.size()];
        long limit = chargeLimit();
        long left = amount;
        for (int i = 0; i < share.length && left > 0; i++) {
            share[i] = Math.min(left, Math.max(0, all.get(i).energy - limit));
            left -= share[i];
        }
        for (int i = 0; i < share.length && left > 0; i++) {
            long rest = Math.min(left, all.get(i).energy - share[i]);
            share[i] += rest;
            left -= rest;
        }
        long got = 0;
        for (int i = 0; i < share.length; i++) {
            got += all.get(i).take(share[i]);
        }
        return got;
    }

    /**
     * Bremsenergie einer Lok zurueck ins Netz: bis zu amount RF in diese Unterwerke (die geladenen, das
     * naechste zuerst, jedes bis es voll ist). Gibt zurueck, wie viel hineinging.
     */
    public static long feed(World world, BlockPos[] feeders, double x, double z, long amount) {
        long put = 0;
        if (amount <= 0 || feeders == null) {
            return 0;
        }
        for (TileEntitySubstation s : loaded(world, feeders, x, z)) {
            put += s.give(amount - put);
            if (put >= amount) {
                break;
            }
        }
        return put;
    }

    /** So viel RF haben diese Unterwerke bereit (nur die geladenen). */
    public static long available(World world, BlockPos[] feeders) {
        long sum = 0;
        for (TileEntitySubstation s : loaded(world, feeders, 0, 0)) {
            sum += s.energy;
        }
        return sum;
    }

    /** Wie viele dieser Unterwerke geladen sind. */
    public static int countLoaded(World world, BlockPos[] feeders) {
        return loaded(world, feeders, 0, 0).size();
    }

    // ------------------------------------------------------------------
    // TileEntity
    // ------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (world != null && !world.isRemote) {
            Map<BlockPos, TileEntitySubstation> map = LOADED.get(world);
            if (map == null) {
                map = new HashMap<BlockPos, TileEntitySubstation>();
                LOADED.put(world, map);
            }
            map.put(pos.toImmutable(), this);
        }
    }

    private void forget() {
        if (world != null) {
            Map<BlockPos, TileEntitySubstation> map = LOADED.get(world);
            if (map != null && map.get(pos) == this) {
                map.remove(pos);
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        forget();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        forget();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy = Math.max(0, Math.min(capacity(), tag.getLong("Energy")));
        recovered = Math.max(0, tag.getLong("Recovered"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setLong("Energy", energy);
        if (recovered > 0) {
            tag.setLong("Recovered", recovered);
        }
        return tag;
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) {
            return CapabilityEnergy.ENERGY.cast(input);
        }
        return super.getCapability(capability, facing);
    }
}
