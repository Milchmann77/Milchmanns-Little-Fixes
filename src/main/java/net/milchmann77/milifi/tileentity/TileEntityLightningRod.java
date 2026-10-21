package net.milchmann77.milifi.tileentity;

import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class TileEntityLightningRod extends TileEntity implements ITickable {

    private static final long CAPACITY = 5_000_000_000L;
    private static final int RADIUS = 64;

    private static final List<TileEntityLightningRod> ALL_RODS = new ArrayList<>();

    private final Random rand = new Random();
    private final LongEnergyStorage energyStorage = new LongEnergyStorage(CAPACITY);

    private long lastGeneratedEnergy = 0;
    private int weatherCooldown = 0;
    private boolean hasStruckThisStorm = false;

    public TileEntityLightningRod() {
        super();
        ALL_RODS.add(this);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        ALL_RODS.remove(this);
    }

    // Entfernen beim Chunk-Unload (sicherstellen, dass Liste sauber bleibt)
    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        ALL_RODS.remove(this);
    }

    @Override
    public void update() {
        if (world.isRemote) {
            if (lastGeneratedEnergy > 0) {
                spawnParticles(lastGeneratedEnergy);
                lastGeneratedEnergy = 0;
            }
            return;
        }

        // Wetter-Cooldown
        if (weatherCooldown > 0) weatherCooldown--;

        if (world.isThundering() && canActivate()) {
            // Nur ein Blitz pro Gewitter
            if (!hasStruckThisStorm) {
                strikeLightning();
                hasStruckThisStorm = true;
            }
        } else if (!world.isThundering()) {
            // Reset für nächste Gewitter
            hasStruckThisStorm = false;
        }

        distributeEnergy();
    }

    private void strikeLightning() {
        // Blitz erzeugen
        EntityLightningBolt bolt = new EntityLightningBolt(
                world,
                pos.getX() + 0.5,
                pos.getY(),
                pos.getZ() + 0.5,
                false
        );
        world.spawnEntity(bolt);
        world.addWeatherEffect(bolt);

        // Energie erzeugen
        long generated = 500_000_000L + (Math.abs(rand.nextLong()) % 4_500_000_000L);
        energyStorage.receiveEnergyLong(generated, false);
        lastGeneratedEnergy = generated;

        // Sound
        world.playSound(null, pos, net.minecraft.init.SoundEvents.ENTITY_LIGHTNING_THUNDER,
                net.minecraft.util.SoundCategory.BLOCKS, 100F, 1.0F);

        // Konsolen-Ausgabe
        System.out.println("[LightningRod] Blitz erzeugt bei " + pos + " -> " + generated + " RF");

        // Update an Client senden (nur notify, kein Blockstate-Change)
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);

        // Partikel-Feuerwerk
        WorldServer ws = (WorldServer) world;
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.0;
        double cz = pos.getZ() + 0.5;

        // Große Explosion
        ws.spawnParticle(net.minecraft.util.EnumParticleTypes.EXPLOSION_HUGE,
                cx, cy, cz,
                1,
                0, 0, 0,
                0.0);

        // Feuerwerks-Funken
        ws.spawnParticle(net.minecraft.util.EnumParticleTypes.FIREWORKS_SPARK,
                cx, cy, cz,
                100,
                1.0, 1.0, 1.0,
                0.2);

        // Magische Funken
        ws.spawnParticle(net.minecraft.util.EnumParticleTypes.CRIT_MAGIC,
                cx, cy, cz,
                80,
                0.6, 1.0, 0.6,
                0.2);

        // Rauchwolke
        ws.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_LARGE,
                cx, cy, cz,
                50,
                1.0, 0.8, 1.0,
                0.05);

        // Flammen
        ws.spawnParticle(net.minecraft.util.EnumParticleTypes.FLAME,
                cx, cy, cz,
                60,
                0.8, 0.6, 0.8,
                0.1);

        // Wetter ändern, falls Energie hoch genug
        if (energyStorage.getEnergyStoredLong() >= CAPACITY / 2 && weatherCooldown == 0) {
            world.getWorldInfo().setThundering(false);
            world.getWorldInfo().setRaining(true);
            weatherCooldown = 6000;
            System.out.println("[LightningRod] Gewitter beendet, Regen aktiviert.");
        }
    }

    private boolean canActivate() {
        if (energyStorage.getEnergyStoredLong() > 0) return false;
        if (!isSupported()) return false;

        TileEntityLightningRod highestRod = this;
        for (TileEntityLightningRod rod : ALL_RODS) {
            if (rod == this) continue;
            if (!rod.isInvalid() && rod.getWorld() == this.world) {
                double distSq = rod.getPos().distanceSq(this.pos);
                if (distSq <= (RADIUS * RADIUS) && rod.isSupported()) {
                    if (rod.getPos().getY() > highestRod.getPos().getY()) {
                        highestRod = rod;
                    }
                }
            }
        }
        return highestRod == this;
    }

    private boolean isSupported() {
        BlockPos below = pos.down();
        IBlockState stateBelow = world.getBlockState(below);
        return stateBelow.getMaterial() == Material.IRON;
    }

    private void distributeEnergy() {
        for (EnumFacing facing : EnumFacing.values()) {
            BlockPos neighborPos = pos.offset(facing);
            TileEntity te = world.getTileEntity(neighborPos);
            if (te != null && te.hasCapability(CapabilityEnergy.ENERGY, facing.getOpposite())) {
                IEnergyStorage storage = te.getCapability(CapabilityEnergy.ENERGY, facing.getOpposite());
                if (storage != null) {
                    int canExtract = (int) Math.min(Integer.MAX_VALUE,
                            energyStorage.extractEnergyLong(Integer.MAX_VALUE, true));
                    if (canExtract > 0) {
                        int received = storage.receiveEnergy(canExtract, false);
                        energyStorage.extractEnergyLong(received, false);

                        // Partikel & Sound
                        world.spawnParticle(net.minecraft.util.EnumParticleTypes.CRIT,
                                neighborPos.getX() + 0.5, neighborPos.getY() + 0.5, neighborPos.getZ() + 0.5,
                                0.0, 0.2, 0.0, 10);
                        world.playSound(null, neighborPos,
                                Milchmann77Sounds.PULSE,
                                net.minecraft.util.SoundCategory.BLOCKS, 0.1F, 1.0F);

                        IBlockState state = world.getBlockState(pos);
                        world.notifyBlockUpdate(pos, state, state, 3);
                    }
                }
            }
        }
    }

    // Getter für HUD
    public long getEnergyStored() {
        return energyStorage.getEnergyStoredLong();
    }

    // Forge Energy Capability
    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) return (T) energyStorage;
        return super.getCapability(capability, facing);
    }

    // Synchronisierung (bereits vorhanden)
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Energy", energyStorage.getEnergyStoredLong());
        return new SPacketUpdateTileEntity(pos, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        NBTTagCompound tag = pkt.getNbtCompound();
        long energy = tag.getLong("Energy");
        long current = energyStorage.getEnergyStoredLong();
        if (energy > current) energyStorage.receiveEnergyLong(energy - current, false);
        else if (energy < current) energyStorage.extractEnergyLong(current - energy, false);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = super.getUpdateTag();
        tag.setLong("Energy", energyStorage.getEnergyStoredLong());
        return tag;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);
        long energy = tag.getLong("Energy");
        long current = energyStorage.getEnergyStoredLong();
        if (energy > current) energyStorage.receiveEnergyLong(energy - current, false);
        else if (energy < current) energyStorage.extractEnergyLong(current - energy, false);
    }

    // --- Persistenz: write/read NBT ---
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setLong("Energy", energyStorage.getEnergyStoredLong());
        compound.setInteger("WeatherCooldown", weatherCooldown);
        compound.setBoolean("HasStruckThisStorm", hasStruckThisStorm);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (compound.hasKey("Energy")) {
            energyStorage.setEnergy(compound.getLong("Energy"));
        }
        if (compound.hasKey("WeatherCooldown")) {
            weatherCooldown = compound.getInteger("WeatherCooldown");
        }
        if (compound.hasKey("HasStruckThisStorm")) {
            hasStruckThisStorm = compound.getBoolean("HasStruckThisStorm");
        }
    }

    // ------------------- Partikel -------------------
    @SideOnly(Side.CLIENT)
    private void spawnParticles(long rfGained) {
        Random rand = this.rand;

        int sparks = 20 + (int)(80 * ((double) rfGained / CAPACITY));
        int smoke = 10 + (int)(40 * ((double) rfGained / CAPACITY));
        int miniBolts = 5 + (int)(20 * ((double) rfGained / CAPACITY));

        for (int i = 0; i < sparks; i++) {
            double dx = pos.getX() + 0.5;
            double dy = pos.getY() + 1.0;
            double dz = pos.getZ() + 0.5;
            double vx = (rand.nextDouble() - 0.5) * 0.6;
            double vy = rand.nextDouble() * 0.6;
            double vz = (rand.nextDouble() - 0.5) * 0.6;
            world.spawnParticle(net.minecraft.util.EnumParticleTypes.CRIT_MAGIC, dx, dy, dz, vx, vy, vz);
        }

        for (int i = 0; i < smoke; i++) {
            double dx = pos.getX() + 0.5 + (rand.nextDouble() - 0.5);
            double dy = pos.getY() + 1;
            double dz = pos.getZ() + 0.5 + (rand.nextDouble() - 0.5);
            double vy = 0.1 + rand.nextDouble() * 0.2;
            world.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, dx, dy, dz, 0, vy, 0);
        }

        for (int i = 0; i < miniBolts; i++) {
            double dx = pos.getX() + 0.5 + (rand.nextDouble() - 0.5) * 0.3;
            double dy = pos.getY() + 1 + rand.nextDouble() * 0.5;
            double dz = pos.getZ() + 0.5 + (rand.nextDouble() - 0.5) * 0.3;
            double vx = (rand.nextDouble() - 0.5) * 0.2;
            double vy = rand.nextDouble() * 0.2;
            double vz = (rand.nextDouble() - 0.5) * 0.2;
            world.spawnParticle(net.minecraft.util.EnumParticleTypes.SPELL_INSTANT, dx, dy, dz, vx, vy, vz);
        }
    }
}