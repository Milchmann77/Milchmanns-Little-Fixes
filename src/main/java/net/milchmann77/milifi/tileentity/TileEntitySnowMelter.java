package net.milchmann77.milifi.tileentity;

import java.util.Collections;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.block.BlockSnowMelter;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.milchmann77.milifi.util.SnowColumn;
import net.milchmann77.milifi.util.SnowSweep;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

/**
 * Der Schneeschmelzer.
 *
 * Er nimmt immer den naechsten Schnee: eine Spalte ganz frei, dann die
 * naechste, und neuer Schnee dicht bei ihm kommt vor altem weiter draussen
 * (siehe SnowSweep). Wie gross der freie Kreis um ihn ist, haengt so an
 * Schneefall und Energie. Die Config kann den Radius begrenzen; 0 heisst ohne
 * Grenze - so weit die Welt um ihn herum geladen ist.
 *
 * Von neuem Schnee erfaehrt er ueber die Block-Events, von wieder geladenen
 * Chunks ueber ChunkEvent.Load - beides ueber die Liste LOADED. Weil nicht
 * jede Blockaenderung ein Event ausloest, sucht er, sobald ringsum alles
 * abgesucht ist, alle RESCAN_TICKS noch einmal von innen nach aussen.
 *
 * Jeder Schritt nimmt eine Schicht weg und kostet ENERGY_PER_LAYER. Ein
 * Schneeblock zaehlt als acht Schichten: aus ihm wird eine Schneeschicht mit
 * 7 Schichten - fuer denselben Preis und mit derselben Ausbeute wie jede
 * andere Schicht.
 */
public class TileEntitySnowMelter extends TileEntity implements ITickable {

    private static final long ENERGY_PER_LAYER = 1000L;

    /** So viele Spalten sieht er sich je Tick hoechstens an ... */
    private static final int COLUMNS_PER_TICK = 256;

    /** ... und bei langem Arbeitsintervall nicht mehr als so viele auf einmal. */
    private static final int MAX_COLUMNS_PER_STEP = 8192;

    /** Ist ringsum alles abgesucht, faengt er nach so vielen Ticks wieder innen an. */
    private static final int RESCAN_TICKS = 200;

    /** Nachgluehen nach dem letzten Schmelzvorgang, zusaetzlich zum Arbeitsintervall. */
    private static final int HEAT_AFTERGLOW_TICKS = 20;

    /** Abstand zwischen zwei Partikelschueben waehrend des Heizens. */
    private static final int PARTICLE_INTERVAL_TICKS = 5;

    /**
     * Die geladenen Schmelzer, nur auf dem Server - damit neuer Schnee und
     * geladene Chunks sie erreichen. Schwach gehalten: ein vergessener Eintrag
     * haelt nichts im Speicher fest.
     */
    private static final Set<TileEntitySnowMelter> LOADED =
            Collections.newSetFromMap(new WeakHashMap<TileEntitySnowMelter, Boolean>());

    private final LongEnergyStorage energyStorage = new LongEnergyStorage(1_000_000L);
    private int tickCounter = 0;

    /** Restlaufzeit des Heizzustands in Ticks. > 0 heisst: Block leuchtet. */
    private int heatTicks = 0;

    /**
     * Wo er sucht und was ihm gemeldet wurde. Nicht gespeichert: nach dem
     * Laden beginnt er wieder innen.
     */
    private final SnowSweep sweep = new SnowSweep();

    /** Steht er in LOADED? */
    private boolean listed;

    /** Seit so vielen Ticks ist ringsum alles abgesucht. */
    private int parkedTicks = 0;

    /** Was der Weg ueber eine Spalte wissen muss - aus der echten Welt. */
    private final SnowSweep.Probe probe = new SnowSweep.Probe() {
        /** Am Rand des Geladenen gilt eine Spalte als ungeladen, siehe SnowColumn.changeable. */
        @Override
        public boolean loaded(int x, int z) {
            return SnowColumn.changeable(world, x, z);
        }

        @Override
        public BlockPos snowTop(int x, int z) {
            return SnowColumn.top(world, x, z);
        }
    };

    @Override
    public void update() {
        if (world == null || world.isRemote) return;

        if (!listed) {
            LOADED.add(this);
            listed = true;
        }

        // Der Heizzustand laeuft in JEDEM Tick herunter, nicht nur im
        // Arbeitsintervall - sonst haengt das Erloeschen an der Config.
        if (heatTicks > 0) {
            heatTicks--;
            if (heatTicks == 0) {
                setLit(false);
            } else if (heatTicks % PARTICLE_INTERVAL_TICKS == 0 && world instanceof WorldServer) {
                spawnCoilHeat((WorldServer) world);
            }
        }

        int interval = Math.max(1, Milchmann77ConfigHandler.snowRemoveInterval);
        tickCounter++;
        if (tickCounter % interval != 0) return;

        if (energyStorage.getEnergyStoredLong() < ENERGY_PER_LAYER) return;

        // Ringsum alles abgesucht: nach einer Weile noch einmal von innen -
        // fuer Schnee, von dem kein Event erzaehlt hat.
        if (sweep.parked()) {
            parkedTicks += interval;
            if (parkedTicks >= RESCAN_TICKS) {
                parkedTicks = 0;
                sweep.restart();
            }
        } else {
            parkedTicks = 0;
        }

        // Wer seltener arbeitet, darf je Schritt weiter schauen - so ist der
        // Kreis gleich schnell abgesucht, egal wie das Intervall steht.
        int budget = Math.min(MAX_COLUMNS_PER_STEP, COLUMNS_PER_TICK * interval);
        BlockPos targetPos = sweep.next(pos.getX(), pos.getZ(), probe, budget,
                Math.max(0, Milchmann77ConfigHandler.snowMelterRadius));
        if (targetPos == null) return;

        energyStorage.extractEnergyLong(ENERGY_PER_LAYER, false);
        markDirty();

        SnowColumn.meltOne(world, targetPos);

        ItemStack snowballs = new ItemStack(Items.SNOWBALL, 2);

        if (!tryInsertItem(snowballs)) {
            if (!tryFillTank()) {
                EntityItem entity = new EntityItem(world,
                        targetPos.getX() + 0.5,
                        targetPos.getY() + 0.5,
                        targetPos.getZ() + 0.5,
                        snowballs);
                world.spawnEntity(entity);
            }
        }

        // Heizzustand auffrischen: mindestens bis zum naechsten Arbeitstakt plus
        // Nachgluehen. So bleibt der Block bei laufender Arbeit durchgehend an,
        // egal wie gross snowRemoveInterval eingestellt ist.
        heatTicks = interval + HEAT_AFTERGLOW_TICKS;
        setLit(true);

        // Partikel laufen hier serverseitig. World.spawnParticle ist auf dem
        // Server eine leere Methode - die Effekte muessen ueber WorldServer an
        // die Clients geschickt werden.
        if (world instanceof WorldServer) {
            spawnMeltHeat((WorldServer) world, targetPos);
        }
    }

    // ------------------------------------------------------------------
    // Neuer Schnee, geladene Chunks
    // ------------------------------------------------------------------

    /** Schneefall, Winter Wonderland, Schneegolems - alles, was die Nachbarn benachrichtigt. */
    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        snowChanged(event.getWorld(), event.getPos(), event.getState());
    }

    /** Ein Spieler setzt Schnee - eine Schicht obendrauf benachrichtigt keine Nachbarn. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        snowChanged(event.getWorld(), event.getPos(), event.getPlacedBlock());
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        Chunk chunk = event.getChunk();
        chunkLoaded(event.getWorld(), chunk.x, chunk.z);
    }

    /** Hier hat sich ein Block geaendert. Ist er jetzt Schnee, erfahren es die Schmelzer dieser Welt. */
    public static void snowChanged(World world, BlockPos pos, IBlockState state) {
        // Kommt bei jeder Blockaenderung - zuerst das Billigste pruefen.
        if (!SnowColumn.isLayer(state) && !SnowColumn.isBlock(state) || world.isRemote || LOADED.isEmpty()) {
            return;
        }
        for (TileEntitySnowMelter melter : LOADED) {
            if (melter.world == world && !melter.isInvalid()) {
                melter.sweep.report(pos.getX() - melter.pos.getX(), pos.getZ() - melter.pos.getZ());
            }
        }
    }

    /**
     * Ein Chunk ist (wieder) geladen - was in ihm liegt, weiss noch kein
     * Schmelzer. Eine Spalte breiter: die Randspalten der Nachbarchunks
     * duerfen jetzt auch geschmolzen werden.
     */
    public static void chunkLoaded(World world, int chunkX, int chunkZ) {
        if (world.isRemote || LOADED.isEmpty()) {
            return;
        }
        int x0 = (chunkX << 4) - 1;
        int z0 = (chunkZ << 4) - 1;
        for (TileEntitySnowMelter melter : LOADED) {
            if (melter.world == world && !melter.isInvalid()) {
                int px = melter.pos.getX();
                int pz = melter.pos.getZ();
                melter.sweep.loaded(x0 - px, z0 - pz, x0 + 17 - px, z0 + 17 - pz);
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        unlist();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        unlist();
    }

    private void unlist() {
        if (listed) {
            LOADED.remove(this);
            listed = false;
        }
    }

    // ------------------------------------------------------------------
    // Heizzustand
    // ------------------------------------------------------------------

    /** Schaltet die LIT-Eigenschaft des eigenen Blocks um, falls noetig. */
    private void setLit(boolean lit) {
        IBlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof BlockSnowMelter)) return;
        if (state.getValue(BlockSnowMelter.LIT).booleanValue() == lit) return;
        world.setBlockState(pos, state.withProperty(BlockSnowMelter.LIT, Boolean.valueOf(lit)), 3);
    }

    /**
     * Ohne diese Ueberschreibung wuerde Minecraft die TileEntity beim Umschalten
     * von LIT wegwerfen und neu anlegen - der gespeicherte Energiestand waere
     * jedes Mal weg.
     */
    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    // ------------------------------------------------------------------
    // Partikel - ausschliesslich rot-orange
    // ------------------------------------------------------------------

    /** Hitzeschimmer an den vier Heizspulen, solange der Schmelzer laeuft. */
    private void spawnCoilHeat(WorldServer serverWorld) {
        Random rand = world.rand;

        for (int i = 0; i < 4; i++) {
            double along = 0.15D + rand.nextDouble() * 0.70D;
            double px;
            double pz;

            switch (rand.nextInt(4)) {
                case 0:  px = 0.06D;  pz = along; break; // West
                case 1:  px = 0.94D;  pz = along; break; // Ost
                case 2:  px = along;  pz = 0.06D; break; // Nord
                default: px = along;  pz = 0.94D; break; // Sued
            }

            spawnHeatDust(serverWorld,
                    pos.getX() + px,
                    pos.getY() + 0.15D + rand.nextDouble() * 0.70D,
                    pos.getZ() + pz,
                    rand);
        }
    }

    /** Zusaetzlicher Schub ueber dem Block, der gerade abgetragen wurde. */
    private void spawnMeltHeat(WorldServer serverWorld, BlockPos target) {
        Random rand = world.rand;

        for (int i = 0; i < 6; i++) {
            spawnHeatDust(serverWorld,
                    target.getX() + 0.2D + rand.nextDouble() * 0.6D,
                    target.getY() + 0.1D + rand.nextDouble() * 0.5D,
                    target.getZ() + 0.2D + rand.nextDouble() * 0.6D,
                    rand);
        }
    }

    /**
     * Ein rot-oranger Staubpartikel.
     *
     * Anzahl 0 heisst: der Client nimmt die drei Offsets mal Speed als
     * Geschwindigkeit - und bei REDSTONE ist genau das die Farbe. Rot bleibt
     * voll, Gruen wandert zwischen Tiefrot und Orange, Blau bleibt aus.
     */
    private static void spawnHeatDust(WorldServer serverWorld, double x, double y, double z, Random rand) {
        double green = 0.12D + rand.nextDouble() * 0.38D;
        serverWorld.spawnParticle(EnumParticleTypes.REDSTONE, x, y, z,
                0, 1.0D, green, 0.0D, 1.0D);
    }

    // ------------------------------------------------------------------
    // Nachbarn befuellen
    // ------------------------------------------------------------------

    private boolean tryInsertItem(ItemStack stack) {
        for (EnumFacing facing : EnumFacing.values()) {
            TileEntity neighbor = world.getTileEntity(pos.offset(facing));
            if (neighbor != null && neighbor.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, facing.getOpposite())) {
                IItemHandler handler = neighbor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, facing.getOpposite());
                if (handler != null) {
                    ItemStack remaining = stack;
                    for (int i = 0; i < handler.getSlots(); i++) {
                        remaining = handler.insertItem(i, remaining, false);
                        if (remaining.isEmpty()) return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean tryFillTank() {
        for (EnumFacing facing : EnumFacing.values()) {
            TileEntity neighbor = world.getTileEntity(pos.offset(facing));
            if (neighbor != null && neighbor.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, facing.getOpposite())) {
                FluidStack water = new FluidStack(FluidRegistry.WATER, 500);
                if (neighbor.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, facing.getOpposite())
                        .fill(water, true) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Energie
    // ------------------------------------------------------------------

    public long getEnergyStored() {
        return energyStorage.getEnergyStoredLong();
    }

    public long getMaxEnergyStored() {
        return energyStorage.getMaxEnergyStoredLong();
    }

    /** Die Energie, die ein mit dem Rollgabelschluessel abgebauter Schmelzer mitgebracht hat. */
    public void setEnergyStored(long energy) {
        energyStorage.setEnergy(energy);
        markDirty();
    }

    @Override
    public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> capability, EnumFacing facing) {
        return capability == net.minecraftforge.energy.CapabilityEnergy.ENERGY || super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(net.minecraftforge.common.capabilities.Capability<T> capability, EnumFacing facing) {
        if (capability == net.minecraftforge.energy.CapabilityEnergy.ENERGY) {
            return (T) energyStorage;
        }
        return super.getCapability(capability, facing);
    }

    // ------------------------------------------------------------------
    // NBT
    // ------------------------------------------------------------------

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setLong("Energy", energyStorage.getEnergyStoredLong());
        compound.setInteger("HeatTicks", heatTicks);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (compound.hasKey("Energy")) {
            energyStorage.setEnergy(compound.getLong("Energy"));
        }
        // Ohne den gespeicherten Wert bliebe ein beim Speichern leuchtender
        // Block nach dem Laden dauerhaft an, weil nichts mehr herunterzaehlt.
        heatTicks = compound.getInteger("HeatTicks");
    }
}
