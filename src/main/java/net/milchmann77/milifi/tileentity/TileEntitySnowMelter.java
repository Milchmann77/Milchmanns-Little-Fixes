package net.milchmann77.milifi.tileentity;

import java.util.Collections;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.block.BlockSnowMelter;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.milchmann77.milifi.util.MachinePermission;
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
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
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
 *
 * Was beim Schmelzen herauskommt: Nimmt ein Nachbar Gegenstaende an (Truhe,
 * Foerderband ...), zwei Schneebaelle. Sonst, wenn eine Roehre oder ein Tank
 * anliegt, 500 mB Wasser - in einen kleinen eigenen Tank, aus dem er jeden Tick
 * an die Nachbarn abgibt und aus dem Roehren auch selbst abpumpen koennen
 * (Mekanism, Thermal Dynamics, Immersive Engineering ...). Schaffen die das
 * Wasser nicht weg, wartet er mit dem Schmelzen, bis wieder 500 mB Platz sind.
 * Liegt gar nichts an, fallen die Schneebaelle auf den Boden.
 *
 * Ein Redstone-Signal schaltet ihn ab. Und er schmilzt nur, wo der Spieler,
 * der ihn aufgestellt hat, abbauen duerfte (ForgeEssentials, FTB Utilities -
 * siehe util/MachinePermission). Aeltere Schmelzer ohne Aufsteller duerfen
 * ueberall, wie bisher.
 */
public class TileEntitySnowMelter extends TileEntity implements ITickable {

    private static final long ENERGY_PER_LAYER = 1000L;

    /** So viel Wasser bringt eine Schicht. */
    static final int WATER_PER_LAYER = 500;

    /** Der eigene Tank: Platz fuer zwei Schichten. */
    static final int TANK_CAPACITY = 2 * WATER_PER_LAYER;

    /** So viel gibt er je Tick hoechstens an die Nachbarn ab. */
    static final int PUSH_PER_TICK = 1000;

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

    /** Wer ihn aufgestellt hat - mit dessen Rechten schmilzt er. */
    private UUID ownerId;
    private String ownerName = "";

    /** Was die Schutz-Mods zu den Spalten gesagt haben, siehe util/MachinePermission. */
    private final MachinePermission permission = new MachinePermission();

    /**
     * Das geschmolzene Wasser, bis Nachbarn es nehmen. Von aussen laesst er
     * sich nur leeren, nicht fuellen.
     */
    private final FluidTank tank = new FluidTank(TANK_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            markDirty();
        }
    };

    {
        tank.setCanFill(false);
        tank.setCanDrain(true);
    }

    /** Was der Weg ueber eine Spalte wissen muss - aus der echten Welt. */
    private final SnowSweep.Probe probe = new SnowSweep.Probe() {
        /** Am Rand des Geladenen gilt eine Spalte als ungeladen, siehe SnowColumn.changeable. */
        @Override
        public boolean loaded(int x, int z) {
            return SnowColumn.changeable(world, x, z);
        }

        /** Wo der Aufsteller nichts abbauen darf, gibt es fuer ihn keinen Schnee. */
        @Override
        public BlockPos snowTop(int x, int z) {
            BlockPos top = SnowColumn.top(world, x, z);
            if (top != null && !permission.mayBreak(world, top, ownerId, ownerName, true)) {
                return null;
            }
            return top;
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

        // Wasser an die Nachbarn - jeden Tick, auch wenn er gerade nicht schmilzt.
        pushWater();

        int interval = Math.max(1, Milchmann77ConfigHandler.snowRemoveInterval);
        tickCounter++;
        if (tickCounter % interval != 0) return;

        if (energyStorage.getEnergyStoredLong() < ENERGY_PER_LAYER) return;

        // Redstone schaltet ihn ab.
        if (world.isBlockPowered(pos)) return;

        // Schafft die Roehre das Wasser nicht weg, wird gewartet: erst wieder,
        // wenn 500 mB Platz sind. Ohne Roehre oder Tank geht es wie bisher.
        Output output = output();
        if (output == Output.WATER && tank.getCapacity() - tank.getFluidAmount() < WATER_PER_LAYER) return;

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

        if (output == Output.ITEMS && tryInsertItem(snowballs)) {
            // in die Truhe
        } else if (output == Output.WATER) {
            tank.fillInternal(new FluidStack(FluidRegistry.WATER, WATER_PER_LAYER), true);
            pushWater();
        } else {
            EntityItem entity = new EntityItem(world,
                    targetPos.getX() + 0.5,
                    targetPos.getY() + 0.5,
                    targetPos.getZ() + 0.5,
                    snowballs);
            world.spawnEntity(entity);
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

    /** Wohin das Geschmolzene geht. */
    enum Output { ITEMS, WATER, GROUND }

    /**
     * Erst Gegenstaende (wie bisher), dann Wasser, sonst auf den Boden. Wasser
     * heisst: irgendein Nachbar koennte Wasser nehmen - jetzt oder, wenn er
     * gerade voll ist, spaeter. Dann wartet der Schmelzer lieber, statt
     * Schneebaelle zu verstreuen.
     */
    private Output output() {
        if (canInsertItem(new ItemStack(Items.SNOWBALL, 2))) {
            return Output.ITEMS;
        }
        for (EnumFacing facing : EnumFacing.values()) {
            IFluidHandler handler = neighborFluid(facing);
            if (handler != null && takesWater(handler)) {
                return Output.WATER;
            }
        }
        return Output.GROUND;
    }

    /** Nimmt der Nachbar Wasser - oder wuerde er, wenn er Platz haette? */
    static boolean takesWater(IFluidHandler handler) {
        FluidStack water = new FluidStack(FluidRegistry.WATER, WATER_PER_LAYER);
        if (handler.fill(water, false) > 0) {
            return true;
        }
        IFluidTankProperties[] tanks = handler.getTankProperties();
        if (tanks == null) {
            return false;
        }
        for (IFluidTankProperties tank : tanks) {
            if (tank == null || !tank.canFill()) {
                continue;
            }
            FluidStack inside = tank.getContents();
            if (inside == null ? tank.canFillFluidType(water) : inside.getFluid() == FluidRegistry.WATER) {
                return true;   // voll, aber fuer Wasser gedacht
            }
        }
        return false;
    }

    /** Gibt Wasser aus dem eigenen Tank an die Nachbarn, reihum. */
    private void pushWater() {
        if (tank.getFluidAmount() <= 0) {
            return;
        }
        int budget = PUSH_PER_TICK;
        for (EnumFacing facing : EnumFacing.values()) {
            if (budget <= 0 || tank.getFluidAmount() <= 0) {
                break;
            }
            IFluidHandler handler = neighborFluid(facing);
            if (handler == null) {
                continue;
            }
            FluidStack offer = tank.drainInternal(Math.min(budget, tank.getFluidAmount()), false);
            if (offer == null || offer.amount <= 0) {
                break;
            }
            int taken = handler.fill(offer, true);
            if (taken > 0) {
                tank.drainInternal(taken, true);
                budget -= taken;
            }
        }
    }

    /** Der Fluessigkeits-Anschluss des Nachbarn auf dieser Seite, oder null. */
    private IFluidHandler neighborFluid(EnumFacing facing) {
        BlockPos at = pos.offset(facing);
        if (!world.isBlockLoaded(at)) {
            return null;
        }
        TileEntity neighbor = world.getTileEntity(at);
        if (neighbor == null || neighbor instanceof TileEntitySnowMelter
                || !neighbor.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, facing.getOpposite())) {
            return null;
        }
        return neighbor.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, facing.getOpposite());
    }

    /** Kaeme der Stapel ganz in einen Nachbarn? (Nur nachgesehen, nichts bewegt.) */
    private boolean canInsertItem(ItemStack stack) {
        for (EnumFacing facing : EnumFacing.values()) {
            TileEntity neighbor = world.getTileEntity(pos.offset(facing));
            if (neighbor != null && neighbor.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, facing.getOpposite())) {
                IItemHandler handler = neighbor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, facing.getOpposite());
                if (handler != null) {
                    ItemStack remaining = stack.copy();
                    for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
                        remaining = handler.insertItem(i, remaining, true);
                    }
                    if (remaining.isEmpty()) return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Aufsteller
    // ------------------------------------------------------------------

    /** Wer ihn aufgestellt hat - mit dessen Rechten schmilzt er von nun an. */
    public void setOwner(UUID id, String name) {
        this.ownerId = id;
        this.ownerName = name == null ? "" : name;
        permission.clear();
        markDirty();
    }

    @Nullable
    public UUID getOwnerId() {
        return ownerId;
    }

    public String getOwnerName() {
        return ownerName;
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

    /** Energie von allen Seiten; Wasser zum Abpumpen fuer Roehren, die selbst ziehen. */
    @Override
    public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> capability, EnumFacing facing) {
        return capability == net.minecraftforge.energy.CapabilityEnergy.ENERGY
                || capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
                || super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(net.minecraftforge.common.capabilities.Capability<T> capability, EnumFacing facing) {
        if (capability == net.minecraftforge.energy.CapabilityEnergy.ENERGY) {
            return (T) energyStorage;
        }
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            return (T) tank;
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
        compound.setTag("Water", tank.writeToNBT(new NBTTagCompound()));
        if (ownerId != null) {
            compound.setString("OwnerId", ownerId.toString());
            compound.setString("OwnerName", ownerName);
        }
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
        tank.readFromNBT(compound.getCompoundTag("Water"));
        ownerId = null;
        ownerName = compound.getString("OwnerName");
        if (compound.hasKey("OwnerId", 8)) {
            try {
                ownerId = UUID.fromString(compound.getString("OwnerId"));
            } catch (IllegalArgumentException e) {
                ownerId = null;   // kaputte UUID: dann wie ein alter Schmelzer ohne Aufsteller
            }
        }
    }
}
