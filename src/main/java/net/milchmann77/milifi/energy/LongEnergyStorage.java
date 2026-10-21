package net.milchmann77.milifi.energy;

import net.minecraftforge.energy.IEnergyStorage;

public class LongEnergyStorage implements IEnergyStorage {

    private long energy;
    private final long capacity;

    public LongEnergyStorage(long capacity) {
        this.capacity = capacity;
        this.energy = 0;
    }

    // ---- Interne Methoden ----
    public long receiveEnergyLong(long maxReceive, boolean simulate) {
        long energyReceived = Math.min(capacity - energy, maxReceive);
        if (!simulate) energy += energyReceived;
        return energyReceived;
    }

    public long extractEnergyLong(long maxExtract, boolean simulate) {
        long energyExtracted = Math.min(energy, maxExtract);
        if (!simulate) energy -= energyExtracted;
        return energyExtracted;
    }

    public long getEnergyStoredLong() {
        return energy;
    }

    public long getMaxEnergyStoredLong() {
        return capacity;
    }

    public void setEnergy(long energy) {
        this.energy = Math.min(energy, capacity);
        if (this.energy < 0) this.energy = 0;
    }
    
    // ---- Forge Energy Wrapper (int) ----
    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return (int) receiveEnergyLong(maxReceive, simulate);
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return (int) extractEnergyLong(maxExtract, simulate);
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, energy);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
