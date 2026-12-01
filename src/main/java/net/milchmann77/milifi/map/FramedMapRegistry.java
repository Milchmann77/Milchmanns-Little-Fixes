package net.milchmann77.milifi.map;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * Welche Karten in einem Rahmen haengen - gespeichert in der Welt
 * (data/milifi_framed_maps.dat), damit sie auch weiter aktualisiert werden,
 * wenn der Rahmen gerade nicht geladen ist, und das auch nach einem Neustart.
 *
 * Liegt wie die Karten selbst im gemeinsamen Speicher aller Dimensionen.
 */
public class FramedMapRegistry extends WorldSavedData {

    public static final String NAME = "milifi_framed_maps";

    private final Set<Integer> ids = new TreeSet<Integer>();

    public FramedMapRegistry() {
        this(NAME);
    }

    /** Fuer Minecraft, das gespeicherte Daten ueber diesen Konstruktor anlegt. */
    public FramedMapRegistry(String name) {
        super(name);
    }

    static FramedMapRegistry get(World world) {
        MapStorage storage = world.getMapStorage();
        FramedMapRegistry registry = (FramedMapRegistry) storage.getOrLoadData(FramedMapRegistry.class, NAME);
        if (registry == null) {
            registry = new FramedMapRegistry(NAME);
            storage.setData(NAME, registry);
        }
        return registry;
    }

    Set<Integer> ids() {
        return Collections.unmodifiableSet(ids);
    }

    boolean add(int id) {
        if (ids.add(Integer.valueOf(id))) {
            markDirty();
            return true;
        }
        return false;
    }

    boolean remove(int id) {
        if (ids.remove(Integer.valueOf(id))) {
            markDirty();
            return true;
        }
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        ids.clear();
        for (int id : nbt.getIntArray("maps")) {
            ids.add(Integer.valueOf(id));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        int[] out = new int[ids.size()];
        int i = 0;
        for (Integer id : ids) {
            out[i++] = id.intValue();
        }
        nbt.setIntArray("maps", out);
        return nbt;
    }
}
