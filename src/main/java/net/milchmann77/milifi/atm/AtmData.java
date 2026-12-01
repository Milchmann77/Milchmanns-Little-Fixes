package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Die Konten des Geldautomaten: je Spieler (UUID) die Betraege, sein
 * Kontoauszug und Nachrichten ueber Ueberweisungen, die kamen, waehrend er
 * nicht da war. Liegt bei der Welt, data/milifi_atm.dat, fuer alle
 * Dimensionen dieselben. Betraege als Text - BigDecimal, genau.
 */
public class AtmData extends WorldSavedData {

    static final String NAME = "milifi_atm";

    /** So viele Eintraege behaelt der Kontoauszug. */
    public static final int HISTORY = 40;

    /** So viele Nachrichten warten hoechstens je Spieler. */
    static final int NOTICES = 40;

    // Arten der Eintraege im Kontoauszug
    public static final byte DEPOSIT = 1;
    public static final byte WITHDRAW = 2;
    public static final byte EXCHANGE = 3;
    public static final byte SENT = 4;
    public static final byte RECEIVED = 5;
    /** In die eigene Geldboerse ausgezahlt (AtmBank.toWallet). */
    public static final byte TO_WALLET = 6;

    /** Ein Eintrag im Kontoauszug. */
    public static final class Entry {
        public final long time;
        public final byte type;
        public final String keyA;
        public final String amountA;
        public final String keyB;
        public final String amountB;
        public final String partner;

        public Entry(long time, byte type, String keyA, String amountA, String keyB, String amountB, String partner) {
            this.time = time;
            this.type = type;
            this.keyA = keyA == null ? "" : keyA;
            this.amountA = amountA == null ? "" : amountA;
            this.keyB = keyB == null ? "" : keyB;
            this.amountB = amountB == null ? "" : amountB;
            this.partner = partner == null ? "" : partner;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("T", time);
            tag.setByte("Y", type);
            tag.setString("KA", keyA);
            tag.setString("A", amountA);
            tag.setString("KB", keyB);
            tag.setString("B", amountB);
            tag.setString("P", partner);
            return tag;
        }

        static Entry read(NBTTagCompound tag) {
            return new Entry(tag.getLong("T"), tag.getByte("Y"), tag.getString("KA"), tag.getString("A"),
                    tag.getString("KB"), tag.getString("B"), tag.getString("P"));
        }
    }

    private final Map<UUID, Map<String, BigDecimal>> balances = new HashMap<UUID, Map<String, BigDecimal>>();
    private final Map<UUID, List<Entry>> history = new HashMap<UUID, List<Entry>>();
    private final Map<UUID, List<Entry>> notices = new HashMap<UUID, List<Entry>>();

    public AtmData(String name) {
        super(name);
    }

    public static AtmData get(World world) {
        MapStorage storage = world.getMapStorage();
        AtmData data = (AtmData) storage.getOrLoadData(AtmData.class, NAME);
        if (data == null) {
            data = new AtmData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    public BigDecimal get(UUID player, String key) {
        Map<String, BigDecimal> mine = balances.get(player);
        BigDecimal value = mine == null ? null : mine.get(key);
        return value == null ? BigDecimal.ZERO : value;
    }

    public void set(UUID player, String key, BigDecimal value) {
        Map<String, BigDecimal> mine = balances.get(player);
        if (value == null || value.signum() <= 0) {
            if (mine != null && mine.remove(key) != null) {
                markDirty();
            }
            return;
        }
        if (mine == null) {
            mine = new LinkedHashMap<String, BigDecimal>();
            balances.put(player, mine);
        }
        mine.put(key, AtmMoney.exact(value));
        markDirty();
    }

    public void add(UUID player, String key, BigDecimal delta) {
        set(player, key, get(player, key).add(delta));
    }

    /** Alles, was milifi fuer diesen Spieler verwahrt (ohne den ganzzahligen Teil von EMC und ForgeEssentials). */
    public Map<String, BigDecimal> all(UUID player) {
        Map<String, BigDecimal> mine = balances.get(player);
        return mine == null ? Collections.<String, BigDecimal>emptyMap() : Collections.unmodifiableMap(mine);
    }

    public void log(UUID player, Entry entry) {
        List<Entry> list = history.get(player);
        if (list == null) {
            list = new ArrayList<Entry>();
            history.put(player, list);
        }
        list.add(entry);
        while (list.size() > HISTORY) {
            list.remove(0);
        }
        markDirty();
    }

    /** Der Kontoauszug, aeltester Eintrag zuerst. */
    public List<Entry> history(UUID player) {
        List<Entry> list = history.get(player);
        return list == null ? Collections.<Entry>emptyList() : Collections.unmodifiableList(list);
    }

    public void notice(UUID player, Entry entry) {
        List<Entry> list = notices.get(player);
        if (list == null) {
            list = new ArrayList<Entry>();
            notices.put(player, list);
        }
        list.add(entry);
        while (list.size() > NOTICES) {
            list.remove(0);
        }
        markDirty();
    }

    /** Holt die wartenden Nachrichten heraus. */
    public List<Entry> takeNotices(UUID player) {
        List<Entry> list = notices.remove(player);
        if (list == null) {
            return Collections.emptyList();
        }
        markDirty();
        return list;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        balances.clear();
        history.clear();
        notices.clear();
        NBTTagList players = nbt.getTagList("Players", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < players.tagCount(); i++) {
            NBTTagCompound p = players.getCompoundTagAt(i);
            if (!p.hasUniqueId("Id")) {
                continue;
            }
            UUID id = p.getUniqueId("Id");
            NBTTagCompound accounts = p.getCompoundTag("Accounts");
            Map<String, BigDecimal> mine = new LinkedHashMap<String, BigDecimal>();
            for (String key : accounts.getKeySet()) {
                BigDecimal value = AtmMoney.read(accounts.getString(key));
                if (value.signum() > 0) {
                    mine.put(key, value);
                }
            }
            if (!mine.isEmpty()) {
                balances.put(id, mine);
            }
            readList(p.getTagList("History", Constants.NBT.TAG_COMPOUND), id, history);
            readList(p.getTagList("Notices", Constants.NBT.TAG_COMPOUND), id, notices);
        }
    }

    private static void readList(NBTTagList tags, UUID id, Map<UUID, List<Entry>> into) {
        if (tags.tagCount() == 0) {
            return;
        }
        List<Entry> list = new ArrayList<Entry>();
        for (int i = 0; i < tags.tagCount(); i++) {
            list.add(Entry.read(tags.getCompoundTagAt(i)));
        }
        into.put(id, list);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        java.util.Set<UUID> ids = new java.util.LinkedHashSet<UUID>();
        ids.addAll(balances.keySet());
        ids.addAll(history.keySet());
        ids.addAll(notices.keySet());
        NBTTagList players = new NBTTagList();
        for (UUID id : ids) {
            NBTTagCompound p = new NBTTagCompound();
            p.setUniqueId("Id", id);
            NBTTagCompound accounts = new NBTTagCompound();
            Map<String, BigDecimal> mine = balances.get(id);
            if (mine != null) {
                for (Iterator<Map.Entry<String, BigDecimal>> it = mine.entrySet().iterator(); it.hasNext();) {
                    Map.Entry<String, BigDecimal> e = it.next();
                    accounts.setString(e.getKey(), AtmMoney.plain(e.getValue()));
                }
            }
            p.setTag("Accounts", accounts);
            p.setTag("History", writeList(history.get(id)));
            p.setTag("Notices", writeList(notices.get(id)));
            players.appendTag(p);
        }
        nbt.setTag("Players", players);
        return nbt;
    }

    private static NBTTagList writeList(List<Entry> list) {
        NBTTagList tags = new NBTTagList();
        if (list != null) {
            for (Entry e : list) {
                tags.appendTag(e.write());
            }
        }
        return tags;
    }
}
