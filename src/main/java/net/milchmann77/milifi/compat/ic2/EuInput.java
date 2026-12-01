package net.milchmann77.milifi.compat.ic2;

import ic2.api.energy.EnergyNet;
import ic2.api.energy.tile.IEnergyEmitter;
import ic2.api.energy.tile.IEnergySink;
import ic2.api.info.ILocatable;
import net.milchmann77.milifi.energy.LongEnergyStorage;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * EU von den Kabeln von IndustrialCraft 2 fuer einen Block mit FE-Speicher
 * (LongEnergyStorage) - 1 EU = 1 FE, wie IC2 und Mekanism es bei milifi auch
 * sonst halten. Zuerst fuer den Schwerionenbeschleuniger.
 *
 * Ein eigenes Objekt im EnergyNet von IC2 (ILocatable an der Stelle des
 * Blocks): So braucht der Block selbst keine Klassen von IC2 und laedt ohne
 * IC2 nie eine. Er haelt es als Object und ruft nur create, tick und remove.
 *
 *   - Angemeldet wird beim ersten Server-Tick (vorher ist die Welt nicht fertig),
 *     abgemeldet, wenn der Block verschwindet oder sein Chunk entladen wird.
 *   - Kabel an jeder Seite, jede Spannung: nichts explodiert (hoechste Stufe).
 *   - IC2 liefert auch Bruchteile von EU; die werden gesammelt, bis ein ganzes
 *     FE zusammen ist.
 */
public final class EuInput implements IEnergySink, ILocatable {

    private final TileEntity tile;
    private final LongEnergyStorage storage;
    private boolean added;
    /** Angenommen, aber noch kein ganzes FE: 0 <= carry < 1. */
    private double carry;

    private EuInput(TileEntity tile, LongEnergyStorage storage) {
        this.tile = tile;
        this.storage = storage;
    }

    /** Fuer den Block - als Object, damit er den Typ nicht kennen muss. */
    public static Object create(TileEntity tile, LongEnergyStorage storage) {
        return new EuInput(tile, storage);
    }

    /** Jeden Server-Tick: beim ersten Mal ins EnergyNet. */
    public static void tick(Object input) {
        if (input instanceof EuInput) {
            ((EuInput) input).join();
        }
    }

    /** Der Block verschwindet oder sein Chunk wird entladen. */
    public static void remove(Object input) {
        if (input instanceof EuInput) {
            ((EuInput) input).leave();
        }
    }

    private void join() {
        World world = tile.getWorld();
        if (added || EnergyNet.instance == null || tile.isInvalid() || world == null || world.isRemote) {
            return;
        }
        EnergyNet.instance.addTile(this);
        added = true;
    }

    private void leave() {
        if (!added || EnergyNet.instance == null) {
            return;
        }
        EnergyNet.instance.removeTile(this);
        added = false;
    }

    /** Freier Platz im Speicher, in EU. */
    double space() {
        return Math.max(0.0D, storage.getMaxEnergyStoredLong() - storage.getEnergyStoredLong() - carry);
    }

    @Override
    public double getDemandedEnergy() {
        return space();
    }

    @Override
    public int getSinkTier() {
        return Integer.MAX_VALUE;
    }

    /** Nimmt, was passt; zurueck geht, was nicht mehr hineinpasst. */
    @Override
    public double injectEnergy(EnumFacing side, double amount, double voltage) {
        if (amount <= 0.0D) {
            return 0.0D;
        }
        double accepted = Math.min(amount, space());
        carry += accepted;
        long whole = (long) carry;
        if (whole > 0L) {
            carry -= storage.receiveEnergyLong(whole, false);
            if (carry >= 1.0D) {
                carry = Math.min(carry, 0.999D);   // nicht mehr passiert - sollte nie vorkommen
            }
        }
        return amount - accepted;
    }

    @Override
    public boolean acceptsEnergyFrom(IEnergyEmitter emitter, EnumFacing side) {
        return true;
    }

    @Override
    public BlockPos getPosition() {
        return tile.getPos();
    }

    @Override
    public World getWorldObj() {
        return tile.getWorld();
    }
}
