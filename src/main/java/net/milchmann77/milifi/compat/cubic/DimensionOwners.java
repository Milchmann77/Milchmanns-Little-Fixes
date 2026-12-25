package net.milchmann77.milifi.compat.cubic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Wem eine Dimension gehoert, wenn die Mod, die sie anlegt, sich das nicht merkt -
 * bisher Mystcraft: Ein Zeitalter entsteht, wenn jemand ein neues Descriptive Book
 * zum ersten Mal benutzt (ItemAgebook.checkFirstLink); wer das tut, ist sein
 * Besitzer (core/CubeBillingTransformer haengt sich direkt hinter
 * DimensionUtils.createAge() ein). Vergibt Mystcraft die Nummer eines toten
 * Zeitalters neu, gilt der neue Besitzer.
 *
 * Liegt bei der Welt, data/milifi_dimension_owners.dat, fuer alle Dimensionen
 * dieselbe Liste. Gemerkt wird auch, wenn neue Wuerfel gerade nichts kosten - so
 * gilt es, sobald die Abrechnung (CubeBilling) eingeschaltet wird.
 */
public class DimensionOwners extends WorldSavedData {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String NAME = "milifi_dimension_owners";

    /** Ein Besitzer: UUID und der Name, den er beim Anlegen hatte. */
    public static final class Owner {
        public final UUID id;
        public final String name;

        public Owner(UUID id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }
    }

    private final Map<Integer, Owner> owners = new HashMap<Integer, Owner>();

    public DimensionOwners(String name) {
        super(name);
    }

    @Nullable
    static DimensionOwners get(@Nullable MinecraftServer server) {
        World overworld = server == null ? null : server.getWorld(0);
        MapStorage storage = overworld == null ? null : overworld.getMapStorage();
        if (storage == null) {
            return null;
        }
        DimensionOwners data = (DimensionOwners) storage.getOrLoadData(DimensionOwners.class, NAME);
        if (data == null) {
            data = new DimensionOwners(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    /** Der Besitzer einer Dimension, null, wenn keiner gemerkt ist. */
    @Nullable
    public static Owner of(@Nullable MinecraftServer server, int dimension) {
        DimensionOwners data = get(server);
        return data == null ? null : data.owners.get(dimension);
    }

    /**
     * Aus Mystcraft (ItemAgebook.checkFirstLink, core/CubeBillingTransformer): Ein
     * neues Zeitalter hat diese Nummer bekommen, creator hat das Buch benutzt.
     */
    public static void mystcraftAgeCreated(@Nullable Integer dimension, @Nullable Entity creator) {
        if (dimension == null || creator == null || creator.world == null || creator.world.isRemote) {
            return;
        }
        try {
            DimensionOwners data = get(creator.world.getMinecraftServer());
            if (data == null) {
                return;
            }
            if (!(creator instanceof EntityPlayer)) {
                if (data.owners.remove(dimension) != null) {
                    data.markDirty();
                }
                LOG.info("Mystcraft: Zeitalter {} ist ohne Spieler entstanden ({}) - es hat keinen Besitzer.",
                        dimension, creator.getName());
                return;
            }
            EntityPlayer player = (EntityPlayer) creator;
            data.owners.put(dimension, new Owner(player.getUniqueID(), player.getName()));
            data.markDirty();
            LOG.info("Mystcraft: Zeitalter {} angelegt von {} - es gehoert ihm.", dimension, player.getName());
        } catch (RuntimeException e) {
            LOG.error("Mystcraft: der Besitzer von Zeitalter {} liess sich nicht merken.", dimension, e);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        owners.clear();
        NBTTagList list = nbt.getTagList("Owners", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag.hasUniqueId("Id")) {
                owners.put(tag.getInteger("Dim"), new Owner(tag.getUniqueId("Id"), tag.getString("Name")));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Integer, Owner> e : owners.entrySet()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Dim", e.getKey());
            tag.setUniqueId("Id", e.getValue().id);
            tag.setString("Name", e.getValue().name);
            list.appendTag(tag);
        }
        nbt.setTag("Owners", list);
        return nbt;
    }
}
