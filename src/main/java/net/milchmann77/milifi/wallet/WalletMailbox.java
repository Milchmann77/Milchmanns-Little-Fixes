package net.milchmann77.milifi.wallet;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Nachrichten fuer Besitzer, die gerade nicht online waren, als jemand ihre
 * Geldboerse aufgehoben hat. Liegt bei der Welt (data/milifi_wallet_mail.dat)
 * und wird beim naechsten Einloggen zugestellt.
 */
public class WalletMailbox extends WorldSavedData {

    static final String NAME = "milifi_wallet_mail";

    /** Hoechstens so viele Nachrichten je Besitzer - die aeltesten fallen weg. */
    static final int MAX_PER_OWNER = 20;

    private final List<Letter> letters = new ArrayList<Letter>();

    static final class Letter {
        final UUID owner;
        final String finder;

        Letter(UUID owner, String finder) {
            this.owner = owner;
            this.finder = finder;
        }
    }

    public WalletMailbox(String name) {
        super(name);
    }

    /** Das Postfach der Welt - fuer alle Dimensionen dasselbe. */
    public static WalletMailbox get(World world) {
        MapStorage storage = world.getMapStorage();
        WalletMailbox box = (WalletMailbox) storage.getOrLoadData(WalletMailbox.class, NAME);
        if (box == null) {
            box = new WalletMailbox(NAME);
            storage.setData(NAME, box);
        }
        return box;
    }

    public void add(UUID owner, String finder) {
        int mine = 0;
        for (Letter letter : letters) {
            if (letter.owner.equals(owner)) {
                mine++;
            }
        }
        if (mine >= MAX_PER_OWNER) {
            for (Iterator<Letter> it = letters.iterator(); it.hasNext();) {
                if (it.next().owner.equals(owner)) {
                    it.remove();
                    break;
                }
            }
        }
        letters.add(new Letter(owner, finder));
        markDirty();
    }

    /** Holt die Finder fuer diesen Besitzer heraus, aelteste zuerst. */
    public List<String> take(UUID owner) {
        List<String> finders = new ArrayList<String>();
        for (Iterator<Letter> it = letters.iterator(); it.hasNext();) {
            Letter letter = it.next();
            if (letter.owner.equals(owner)) {
                finders.add(letter.finder);
                it.remove();
            }
        }
        if (!finders.isEmpty()) {
            markDirty();
        }
        return finders;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        letters.clear();
        NBTTagList list = nbt.getTagList("Letters", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag.hasUniqueId("Owner")) {
                letters.add(new Letter(tag.getUniqueId("Owner"), tag.getString("Finder")));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Letter letter : letters) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setUniqueId("Owner", letter.owner);
            tag.setString("Finder", letter.finder);
            list.appendTag(tag);
        }
        nbt.setTag("Letters", list);
        return nbt;
    }
}
