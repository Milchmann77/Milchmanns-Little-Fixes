package net.milchmann77.milifi.tileentity;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.milchmann77.milifi.util.LightningGround;
import net.milchmann77.milifi.util.MilifiTime;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Der Blitzableiter.
 *
 * Bei Gewitter schlaegt der Blitz einmal je Gewitter in den hoechsten
 * Blitzableiter im Umkreis von 64 Bloecken ein - wenn er leer ist, auf einem
 * festen Block steht und geerdet ist (beides siehe util/LightningGround). Der
 * Einschlag bringt 0,5 bis 5 Milliarden RF und setzt rundherum Feuer: das von
 * Random Things (randomthings:blazingfire), das sich schneller ausbreitet, und
 * ohne Random Things gewoehnliches.
 *
 * Wann es zuletzt eingeschlagen hat und mit wie viel Energie, merkt er sich -
 * ein Rechtsklick zeigt es im Chat, Datum und Uhrzeit im Milifi-Format (siehe
 * util/MilifiTime).
 */
public class TileEntityLightningRod extends TileEntity implements ITickable {

    private static final long CAPACITY = 5_000_000_000L;
    private static final int RADIUS = 64;

    /** So lange gilt eine gepruefte Erdung, bevor neu gesucht wird. */
    private static final int GROUND_CHECK_TICKS = 200;

    private static final List<TileEntityLightningRod> ALL_RODS = new ArrayList<>();

    private final Random rand = new Random();
    private final LongEnergyStorage energyStorage = new LongEnergyStorage(CAPACITY);

    private long lastGeneratedEnergy = 0;
    private int weatherCooldown = 0;
    private boolean hasStruckThisStorm = false;

    /** Weltzeit des letzten Einschlags, -1 = noch keiner. */
    private long lastStrikeTime = -1L;
    /** Der Teil des laufenden Weltzeit-Ticks dabei (wichtig mit B3M). */
    private double lastStrikeFraction = 0.0D;
    /** Die Energie des letzten Einschlags in RF. */
    private long lastStrikeEnergy = 0L;

    /** Zuletzt gepruefte Erdung und wann (Laufzeit der Welt). */
    private boolean groundedCache;
    private long groundCheckedAt = Long.MIN_VALUE;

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

        // Fuer den Rechtsklick: wann und wie viel.
        lastStrikeTime = world.getWorldTime();
        lastStrikeFraction = MilifiTime.fraction(world, 0.0F);
        lastStrikeEnergy = generated;
        markDirty();

        // Feuer rundherum - das von Random Things, wenn es das gibt.
        setFire();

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
        if (!isGrounded()) return false;

        TileEntityLightningRod highestRod = this;
        for (TileEntityLightningRod rod : ALL_RODS) {
            if (rod == this) continue;
            if (!rod.isInvalid() && rod.getWorld() == this.world) {
                double distSq = rod.getPos().distanceSq(this.pos);
                if (distSq <= (RADIUS * RADIUS) && rod.isSupported() && rod.isGrounded()) {
                    if (rod.getPos().getY() > highestRod.getPos().getY()) {
                        highestRod = rod;
                    }
                }
            }
        }
        return highestRod == this;
    }

    /** Steht er auf einem festen Block? Frueher musste es Metall sein - jetzt reicht jeder feste. */
    public boolean isSupported() {
        return LightningGround.solid(world, pos.down());
    }

    /**
     * Fuehrt vom Unterbau eine leitende Kette bis auf Y=1? Die Suche kostet
     * etwas - das Ergebnis gilt deshalb GROUND_CHECK_TICKS lang.
     */
    public boolean isGrounded() {
        long now = world.getTotalWorldTime();
        if (groundCheckedAt == Long.MIN_VALUE || now - groundCheckedAt >= GROUND_CHECK_TICKS
                || now < groundCheckedAt) {
            groundedCache = LightningGround.grounded(world, pos);
            groundCheckedAt = now;
        }
        return groundedCache;
    }

    /** Erdung neu pruefen lassen, etwa nach einem Rechtsklick. */
    public void forgetGrounding() {
        groundCheckedAt = Long.MIN_VALUE;
    }

    // ------------------- Feuer -------------------

    /**
     * Feuer nach dem Einschlag: obendrauf und an bis zu vier zufaelligen
     * Stellen rundherum, so wie Minecraft es bei jedem Blitz tut. Was der Blitz
     * selbst schon an gewoehnlichem Feuer gelegt hat, wird zum Feuer von Random
     * Things. Nur mit doFireTick, wie bei Minecraft.
     */
    private void setFire() {
        if (!world.getGameRules().getBoolean("doFireTick")) {
            return;
        }
        Block fire = fireBlock();
        BlockPos top = pos.up();
        if (world.isAirBlock(top) && fire.canPlaceBlockAt(world, top)) {
            world.setBlockState(top, fire.getDefaultState(), 11);
        }
        for (int i = 0; i < 4; i++) {
            BlockPos spot = pos.add(rand.nextInt(3) - 1, rand.nextInt(3) - 1, rand.nextInt(3) - 1);
            if (world.isAirBlock(spot) && fire.canPlaceBlockAt(world, spot)) {
                world.setBlockState(spot, fire.getDefaultState(), 11);
            }
        }
        if (fire != Blocks.FIRE) {
            for (BlockPos spot : BlockPos.getAllInBoxMutable(pos.add(-1, -1, -1), pos.add(1, 2, 1))) {
                if (world.getBlockState(spot).getBlock() == Blocks.FIRE) {
                    world.setBlockState(spot.toImmutable(), fire.getDefaultState(), 11);
                }
            }
        }
    }

    /** Das Feuer aus der Config, sonst das gewoehnliche. */
    static Block fireBlock() {
        String name = Milchmann77ConfigHandler.lightningRodFire;
        if (name != null && !name.trim().isEmpty()) {
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name.trim()));
            if (block != null && block != Blocks.AIR) {
                return block;
            }
        }
        return Blocks.FIRE;
    }

    // ------------------- Rechtsklick -------------------

    /** Der letzte Einschlag fuer den Chat - oder dass es noch keinen gab. */
    public ITextComponent describeLastStrike() {
        ITextComponent text;
        if (lastStrikeTime < 0) {
            text = new TextComponentTranslation("milifi.lightning_rod.none");
        } else {
            LocalDateTime at = MilifiTime.at(lastStrikeTime, lastStrikeFraction);
            text = new TextComponentTranslation("milifi.lightning_rod.last",
                    new TextComponentTranslation(MilifiTime.weekdayKey(at)),
                    MilifiTime.date(at), MilifiTime.time(at),
                    String.format(Locale.GERMANY, "%,d", lastStrikeEnergy));
        }
        text.getStyle().setColor(TextFormatting.YELLOW);
        return text;
    }

    /** Was ihn gerade vom Einschlag abhaelt, oder null, wenn er bereit ist. */
    public ITextComponent describeProblem() {
        String key = null;
        if (!isSupported()) {
            key = "milifi.lightning_rod.unsupported";
        } else if (!isGrounded()) {
            key = "milifi.lightning_rod.ungrounded";
        } else if (energyStorage.getEnergyStoredLong() > 0) {
            key = "milifi.lightning_rod.full";
        }
        if (key == null) {
            return null;
        }
        ITextComponent text = new TextComponentTranslation(key);
        text.getStyle().setColor(TextFormatting.GOLD);
        return text;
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
        compound.setLong("LastStrikeTime", lastStrikeTime);
        compound.setDouble("LastStrikeFraction", lastStrikeFraction);
        compound.setLong("LastStrikeEnergy", lastStrikeEnergy);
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
        lastStrikeTime = compound.hasKey("LastStrikeTime") ? compound.getLong("LastStrikeTime") : -1L;
        lastStrikeFraction = compound.getDouble("LastStrikeFraction");
        lastStrikeEnergy = compound.getLong("LastStrikeEnergy");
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