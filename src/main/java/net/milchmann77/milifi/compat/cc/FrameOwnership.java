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
 * Wem welcher Bilderrahmen gehoert - je Welt, in data/milifi_frame_owners.dat.
 *
 * Die Rahmen gehoeren fremden Mods; in deren Daten laesst sich nichts
 * dazuschreiben, was beim Speichern bliebe. Deshalb fuehrt milifi die Liste
 * selbst: Wer einen Rahmen aufstellt, dem gehoert er; wird er abgebaut, faellt
 * der Eintrag weg. Rahmen von vor dieser Liste haben keinen Besitzer und
 * bleiben fuer alle Computer offen, wie bisher.
 */
public class FrameOwnership extends WorldSavedData {

    public static final String NAME = "milifi_frame_owners";

    private final Map<Long, UUID> owners = new HashMap<Long, UUID>();

    public FrameOwnership(String name) {
        super(name);
    }

    public static FrameOwnership get(World world) {
        MapStorage storage = world.getPerWorldStorage();
        FrameOwnership data = (FrameOwnership) storage.getOrLoadData(FrameOwnership.class, NAME);
        if (data == null) {
            data = new FrameOwnership(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    @Nullable
    public UUID owner(BlockPos pos) {
        return owners.get(Long.valueOf(pos.toLong()));
    }

    public void set(BlockPos pos, UUID owner) {
        owners.put(Long.valueOf(pos.toLong()), owner);
        markDirty();
    }

    public void remove(BlockPos pos) {
        if (owners.remove(Long.valueOf(pos.toLong())) != null) {
            markDirty();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        owners.clear();
        NBTTagList list = tag.getTagList("frames", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            try {
                owners.put(Long.valueOf(entry.getLong("pos")), UUID.fromString(entry.getString("owner")));
            } catch (IllegalArgumentException e) {
                // kaputter Eintrag - der Rahmen ist dann eben wieder offen
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Long, UUID> entry : owners.entrySet()) {
            NBTTagCompound e = new NBTTagCompound();
            e.setLong("pos", entry.getKey().longValue());
            e.setString("owner", entry.getValue().toString());
            list.appendTag(e);
        }
        tag.setTag("frames", list);
        return tag;
    }
}
