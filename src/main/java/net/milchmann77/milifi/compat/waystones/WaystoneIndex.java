package net.milchmann77.milifi.compat.waystones;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * Die Waystones, die der Server in dieser Welt (Dimension) schon gesehen hat, und die Orte, an
 * denen keiner steht - gespeichert in data/milifi_waystones.dat der Dimension.
 *
 * Waystones selbst merkt sich nur, welche Waystones ein Spieler aktiviert hat. Der
 * Waystone-Kompass braucht aber alle: WaystoneEvents traegt jeden Waystone ein, der in einem
 * geladenen Chunk steht, und streicht ihn wieder, wenn sein Chunk geladen ist und er dort
 * MISSING_SCANS Mal hintereinander fehlt (abgebaut, gesprengt).
 *
 * Positionen als BlockPos, nicht als BlockPos.toLong: in Cubic-Chunks-Welten liegt y weit
 * ausserhalb der 12 Bit, die toLong fuer y hat.
 */
public final class WaystoneIndex extends WorldSavedData {

    static final String NAME = "milifi_waystones";
    /** So oft muss ein Waystone in seinem geladenen Chunk fehlen, bis er gestrichen wird. */
    static final int MISSING_SCANS = 2;

    /** Ein bekannter Waystone. */
    static final class Stone {
        final int x;
        final int y;
        final int z;
        final String name;

        Stone(int x, int y, int z, String name) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.name = name == null ? "" : name;
        }

        BlockPos pos() {
            return new BlockPos(x, y, z);
        }
    }

    private final Map<BlockPos, Stone> stones = new LinkedHashMap<BlockPos, Stone>();
    /** Ortspunkte (x, z) ohne Waystone, siehe WaystoneTargets.checkEmptyTown. */
    private final Set<Long> emptyTowns = new HashSet<Long>();
    /** Nicht gespeichert: wie oft ein Waystone hintereinander in seinem geladenen Chunk gefehlt hat. */
    private final Map<BlockPos, Integer> missing = new HashMap<BlockPos, Integer>();

    public WaystoneIndex() {
        super(NAME);
    }

    public WaystoneIndex(String name) {
        super(name);
    }

    /** Die Liste dieser Welt (Dimension); legt sie an, gespeichert wird sie erst mit Inhalt. */
    public static WaystoneIndex get(World world) {
        MapStorage storage = world.getPerWorldStorage();
        WaystoneIndex index = (WaystoneIndex) storage.getOrLoadData(WaystoneIndex.class, NAME);
        if (index == null) {
            index = new WaystoneIndex();
            storage.setData(NAME, index);
        }
        return index;
    }

    /** Alle bekannten Waystones (Kopie). */
    List<Stone> stones() {
        return new ArrayList<Stone>(stones.values());
    }

    /** Hier steht ein Waystone mit diesem Namen. true: neu oder umbenannt. */
    boolean put(BlockPos pos, String name) {
        Stone old = stones.get(pos);
        String clean = name == null ? "" : name;
        missing.remove(pos);
        if (old != null && old.name.equals(clean)) {
            return false;
        }
        stones.put(pos.toImmutable(), new Stone(pos.getX(), pos.getY(), pos.getZ(), clean));
        markDirty();
        return true;
    }

    /** Steht hier ein bekannter Waystone? */
    boolean contains(int x, int y, int z) {
        return stones.containsKey(new BlockPos(x, y, z));
    }

    /**
     * Nach einem Durchgang ueber die geladenen TileEntities: present sind die Waystones, die da
     * waren. Fehlt ein bekannter in seinem geladenen Chunk MISSING_SCANS Mal hintereinander,
     * fliegt er raus. Liegt sein Chunk nicht geladen, bleibt er, wie er ist.
     */
    int seen(Predicate<BlockPos> loaded, Set<BlockPos> present) {
        int removed = 0;
        for (Iterator<Map.Entry<BlockPos, Stone>> it = stones.entrySet().iterator(); it.hasNext();) {
            BlockPos pos = it.next().getKey();
            if (present.contains(pos) || !loaded.test(pos)) {
                missing.remove(pos);
                continue;
            }
            Integer count = missing.get(pos);
            int now = count == null ? 1 : count + 1;
            if (now >= MISSING_SCANS) {
                it.remove();
                missing.remove(pos);
                removed++;
            } else {
                missing.put(pos, now);
            }
        }
        if (removed > 0) {
            markDirty();
        }
        return removed;
    }

    static long townKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    boolean isEmptyTown(int x, int z) {
        return emptyTowns.contains(townKey(x, z));
    }

    void markEmptyTown(int x, int z) {
        if (emptyTowns.add(townKey(x, z))) {
            markDirty();
        }
    }

    Set<Long> emptyTowns() {
        return Collections.unmodifiableSet(emptyTowns);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        stones.clear();
        emptyTowns.clear();
        missing.clear();
        NBTTagList list = tag.getTagList("Stones", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            Stone stone = new Stone(entry.getInteger("X"), entry.getInteger("Y"), entry.getInteger("Z"),
                    entry.getString("Name"));
            stones.put(stone.pos(), stone);
        }
        int[] towns = tag.getIntArray("EmptyTowns");
        for (int i = 0; i + 1 < towns.length; i += 2) {
            emptyTowns.add(townKey(towns[i], towns[i + 1]));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Stone stone : stones.values()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("X", stone.x);
            entry.setInteger("Y", stone.y);
            entry.setInteger("Z", stone.z);
            entry.setString("Name", stone.name);
            list.appendTag(entry);
        }
        tag.setTag("Stones", list);
        int[] towns = new int[emptyTowns.size() * 2];
        int i = 0;
        for (long key : emptyTowns) {
            towns[i++] = (int) (key >> 32);
            towns[i++] = (int) key;
        }
        tag.setIntArray("EmptyTowns", towns);
        return tag;
    }
}
