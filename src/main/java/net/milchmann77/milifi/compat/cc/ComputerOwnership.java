package net.milchmann77.milifi.compat.cc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Wem welcher Computer gehoert - nach seiner Computer-ID, fuer die ganze Welt
 * (data/milifi_computer_owners.dat im Hauptordner).
 *
 * Die ID bleibt dem Computer, wenn er abgebaut und anderswo aufgestellt wird,
 * und einer Turtle, wenn sie faehrt. Ein frisch hergestellter Computer hat
 * aber noch keine: die bekommt er erst beim ersten Start. Bis dahin merkt sich
 * die Liste, wer an welcher Stelle einen aufgestellt hat (pending), und
 * ordnet es beim ersten Aufruf der ID zu.
 *
 * Wer einen Computer aufstellt, dem gehoert er - auch einer, der vorher
 * jemand anderem gehoerte. Computer von vor dieser Liste gehoeren dem ersten,
 * der sie oeffnet. Taschencomputer gehoeren dem, der sie gerade haelt.
 */
public class ComputerOwnership extends WorldSavedData {

    public static final String NAME = "milifi_computer_owners";

    private final Map<Integer, UUID> byId = new HashMap<Integer, UUID>();
    private final Map<String, UUID> pending = new HashMap<String, UUID>();

    public ComputerOwnership(String name) {
        super(name);
    }

    /** Die Liste gilt fuer alle Dimensionen - jede Welt fuehrt zur selben. */
    public static ComputerOwnership get(World world) {
        MapStorage storage = world.getMapStorage();
        ComputerOwnership data = (ComputerOwnership) storage.getOrLoadData(ComputerOwnership.class, NAME);
        if (data == null) {
            data = new ComputerOwnership(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    static String key(World world, BlockPos pos) {
        return world.provider.getDimension() + "," + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    /** Aufgestellt: ID bekannt, oder bis zum ersten Start nach der Stelle. */
    public void placed(World world, BlockPos pos, int id, UUID owner) {
        if (id >= 0) {
            byId.put(Integer.valueOf(id), owner);
        } else {
            pending.put(key(world, pos), owner);
        }
        markDirty();
    }

    /** Abgebaut, bevor er eine ID hatte. */
    public void forgetPending(World world, BlockPos pos) {
        if (pending.remove(key(world, pos)) != null) {
            markDirty();
        }
    }

    /** Wer ihn oeffnet, bekommt einen Computer ohne Besitzer. */
    public void claim(int id, UUID owner) {
        if (id >= 0 && !byId.containsKey(Integer.valueOf(id))) {
            byId.put(Integer.valueOf(id), owner);
            markDirty();
        }
    }

    /** Der Besitzer des Computers mit dieser ID - gegebenenfalls aus der Warteliste. */
    @Nullable
    public UUID ownerOf(int id, @Nullable World world, @Nullable BlockPos pos) {
        UUID owner = byId.get(Integer.valueOf(id));
        if (owner == null && id >= 0 && world != null && pos != null) {
            owner = pending.remove(key(world, pos));
            if (owner != null) {
                byId.put(Integer.valueOf(id), owner);
                markDirty();
            }
        }
        return owner;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        byId.clear();
        pending.clear();
        NBTTagList list = tag.getTagList("computers", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            try {
                byId.put(Integer.valueOf(entry.getInteger("id")), UUID.fromString(entry.getString("owner")));
            } catch (IllegalArgumentException e) {
                // kaputter Eintrag - der Computer hat dann eben keinen Besitzer
            }
        }
        NBTTagList waiting = tag.getTagList("pending", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < waiting.tagCount(); i++) {
            NBTTagCompound entry = waiting.getCompoundTagAt(i);
            try {
                pending.put(entry.getString("at"), UUID.fromString(entry.getString("owner")));
            } catch (IllegalArgumentException e) {
                // dito
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Integer, UUID> entry : byId.entrySet()) {
            NBTTagCompound e = new NBTTagCompound();
            e.setInteger("id", entry.getKey().intValue());
            e.setString("owner", entry.getValue().toString());
            list.appendTag(e);
        }
        tag.setTag("computers", list);
        NBTTagList waiting = new NBTTagList();
        for (Map.Entry<String, UUID> entry : pending.entrySet()) {
            NBTTagCompound e = new NBTTagCompound();
            e.setString("at", entry.getKey());
            e.setString("owner", entry.getValue().toString());
            waiting.appendTag(e);
        }
        tag.setTag("pending", waiting);
        return tag;
    }
}
