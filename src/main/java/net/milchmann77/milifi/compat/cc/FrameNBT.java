package net.milchmann77.milifi.compat.cc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.FrameAddress;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityCommandBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Liest und schreibt die NBT-Daten fremder Bilderrahmen, ohne deren Klassen zu
 * kennen.
 *
 * Der Weg ist bei TileEntities zuverlaessiger als bei Capabilities: schreiben,
 * aendern, wieder einlesen. Weil dabei das VOLLSTAENDIGE Abbild zurueckgegeben
 * wird und nur ein Wert darin ersetzt ist, kann readFromNBT nichts verlieren.
 *
 * Alle Methoden hier gehoeren auf den Serverthread. Der Aufrufer sorgt dafuer.
 */
public final class FrameNBT {

    private FrameNBT() {
    }

    // ------------------------------------------------------------------
    // Erkennung
    // ------------------------------------------------------------------

    /**
     * Ist das ein Bilderrahmen?
     *
     * Steht in der Config eine Blockliste, gilt nur die. Ist sie leer, wird
     * anhand der Daten geraten: eine TileEntity, deren NBT einen der bekannten
     * URL-Schluessel oder irgendeinen String mit http enthaelt. Damit sind
     * LittleFrames und CreativeFrames gleichermassen abgedeckt, ohne dass eine
     * der beiden Mods zur Uebersetzungszeit vorliegen muss.
     */
    public static boolean isFrame(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return false;
        }

        String[] whitelist = Milchmann77ConfigHandler.frameBlocks;
        if (whitelist != null && whitelist.length > 0) {
            ResourceLocation name = world.getBlockState(pos).getBlock().getRegistryName();
            if (name == null) {
                return false;
            }
            String id = name.toString().toLowerCase(Locale.ROOT);
            for (String entry : whitelist) {
                if (entry != null && id.equals(entry.trim().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
            return false;
        }

        return findUrlKey(snapshot(te)) != null;
    }

    /**
     * Ist das ein Bilderrahmen, in den die Lua-Aufrufe schreiben duerfen?
     * Strenger als isFrame: Steht in der Config eine Blockliste, gilt nur die;
     * sonst muss die TileEntity einen der konfigurierten URL-Schluessel als
     * Text fuehren - leer darf er sein, ein neuer Rahmen hat noch kein Bild.
     * Eine Adresse irgendwo in den Daten genuegt hier nicht (eine Truhe, die
     * jemand "https://..." getauft hat, ist kein Rahmen), und Befehlsbloecke
     * sind nie einer.
     */
    public static boolean isWritableFrame(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null || te instanceof TileEntityCommandBlock) {
            return false;
        }
        String[] whitelist = Milchmann77ConfigHandler.frameBlocks;
        if (whitelist != null && whitelist.length > 0) {
            return isFrame(world, pos);
        }
        NBTTagCompound tag = snapshot(te);
        for (String candidate : Milchmann77ConfigHandler.frameUrlKeys) {
            if (candidate != null && !candidate.trim().isEmpty() && tag.hasKey(candidate.trim(), 8)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Lesen
    // ------------------------------------------------------------------

    /** Vollstaendiges NBT-Abbild der TileEntity. Nie null. */
    public static NBTTagCompound snapshot(TileEntity te) {
        NBTTagCompound tag = new NBTTagCompound();
        try {
            te.writeToNBT(tag);
        } catch (Throwable t) {
            return new NBTTagCompound();
        }
        return tag;
    }

    /**
     * Der Schluessel, unter dem die Bild-URL steckt - oder null.
     *
     * Zuerst werden die konfigurierten Namen probiert, dann wird nach einem
     * beliebigen String gesucht, der nach einer Adresse aussieht.
     */
    public static String findUrlKey(NBTTagCompound tag) {
        for (String candidate : Milchmann77ConfigHandler.frameUrlKeys) {
            if (candidate == null) {
                continue;
            }
            String key = candidate.trim();
            if (!key.isEmpty() && tag.hasKey(key, 8) && !tag.getString(key).isEmpty()) {
                return key;
            }
        }

        for (String key : tag.getKeySet()) {
            if (tag.hasKey(key, 8)) {
                String value = tag.getString(key).toLowerCase(Locale.ROOT);
                if (value.startsWith("http://") || value.startsWith("https://")) {
                    return key;
                }
            }
        }
        return null;
    }

    /** Aktuelle Bild-URL, oder null wenn keine gefunden wurde. */
    public static String getUrl(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return null;
        }
        NBTTagCompound tag = snapshot(te);
        String key = findUrlKey(tag);
        return key == null ? null : tag.getString(key);
    }

    // ------------------------------------------------------------------
    // Schreiben
    // ------------------------------------------------------------------

    /**
     * Setzt die Bild-URL.
     *
     * @return null bei Erfolg, sonst der Grund fuer das Scheitern
     */
    public static String setUrl(World world, BlockPos pos, String url) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return "no tile entity at that position";
        }

        NBTTagCompound tag = snapshot(te);
        String key = findUrlKey(tag);

        if (key == null) {
            // Noch kein Bild gesetzt: den ersten konfigurierten Namen nehmen.
            for (String candidate : Milchmann77ConfigHandler.frameUrlKeys) {
                if (candidate != null && !candidate.trim().isEmpty()) {
                    key = candidate.trim();
                    break;
                }
            }
        }
        if (key == null) {
            return "no url field found - use getNBT() to look at the raw data";
        }

        return setString(world, pos, key, url);
    }

    /**
     * Setzt einen beliebigen Zeichenketten-Schluessel im NBT der TileEntity.
     *
     * @return null bei Erfolg, sonst der Grund fuer das Scheitern
     */
    public static String setString(World world, BlockPos pos, String key, String value) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return "no tile entity at that position";
        }
        if (!FrameAddress.fits(value)) {
            // Laenger geht nicht ins NBT - der ganze Chunk liesse sich dann nicht mehr speichern.
            return "text too long - at most 65535 bytes fit into a frame";
        }

        NBTTagCompound tag = snapshot(te);
        if (tag.hasNoTags()) {
            return "tile entity did not hand out any data";
        }
        tag.setString(key, value);

        try {
            te.readFromNBT(tag);
        } catch (Throwable t) {
            return "tile entity refused the change: " + t;
        }

        te.markDirty();

        // Ohne das Blockupdate bliebe die Aenderung serverseitig liegen - der
        // Client laedt das neue Bild erst, wenn ihn jemand darueber informiert.
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);

        // Gegenprobe: manche TileEntities ignorieren readFromNBT still.
        String written = snapshot(te).getString(key);
        if (!value.equals(written)) {
            return "change did not stick - the frame mod may ignore readFromNBT";
        }
        return null;
    }

    // ------------------------------------------------------------------
    // NBT nach Lua
    // ------------------------------------------------------------------

    /**
     * Wandelt NBT in etwas um, das ComputerCraft als Lua-Tabelle weitergibt.
     * Zahlen werden zu Double, weil Lua nur einen Zahlentyp kennt.
     */
    public static Map<String, Object> toLua(NBTTagCompound tag) {
        Map<String, Object> result = new HashMap<String, Object>();
        for (String key : tag.getKeySet()) {
            Object value = toLua(tag.getTag(key));
            if (value != null) {
                result.put(key, value);
            }
        }
        return result;
    }

    private static Object toLua(NBTBase nbt) {
        if (nbt == null) {
            return null;
        }
        switch (nbt.getId()) {
            case 1:  // Byte
            case 2:  // Short
            case 3:  // Int
            case 4:  // Long
            case 5:  // Float
            case 6:  // Double
                return Double.valueOf(((net.minecraft.nbt.NBTPrimitive) nbt).getDouble());
            case 8:
                return ((NBTTagString) nbt).getString();
            case 10:
                return toLua((NBTTagCompound) nbt);
            case 9: {
                NBTTagList list = (NBTTagList) nbt;
                Map<Double, Object> out = new HashMap<Double, Object>();
                for (int i = 0; i < list.tagCount(); i++) {
                    Object value = toLua(list.get(i));
                    if (value != null) {
                        out.put(Double.valueOf(i + 1), value); // Lua zaehlt ab 1
                    }
                }
                return out;
            }
            case 7: {
                byte[] bytes = ((NBTTagByteArray) nbt).getByteArray();
                Map<Double, Object> out = new HashMap<Double, Object>();
                for (int i = 0; i < bytes.length; i++) {
                    out.put(Double.valueOf(i + 1), Double.valueOf(bytes[i]));
                }
                return out;
            }
            case 11: {
                int[] ints = ((NBTTagIntArray) nbt).getIntArray();
                Map<Double, Object> out = new HashMap<Double, Object>();
                for (int i = 0; i < ints.length; i++) {
                    out.put(Double.valueOf(i + 1), Double.valueOf(ints[i]));
                }
                return out;
            }
            default:
                return null;
        }
    }

    // ------------------------------------------------------------------
    // Suchen
    // ------------------------------------------------------------------

    /** Alle Rahmen im Umkreis, als Lua-Liste aus {x, y, z, url}. */
    public static Map<Double, Object> listFrames(World world, BlockPos center, int radius) {
        Map<Double, Object> result = new HashMap<Double, Object>();
        List<BlockPos> found = new ArrayList<BlockPos>();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos pos = center.add(dx, dy, dz);
                    // Keine Chunks nachladen - was nicht geladen ist, zaehlt nicht.
                    if (!world.isBlockLoaded(pos)) {
                        continue;
                    }
                    if (world.getTileEntity(pos) != null && isFrame(world, pos)) {
                        found.add(pos);
                    }
                }
            }
        }

        int index = 1;
        for (BlockPos pos : found) {
            Map<String, Object> entry = new HashMap<String, Object>();
            entry.put("x", Double.valueOf(pos.getX()));
            entry.put("y", Double.valueOf(pos.getY()));
            entry.put("z", Double.valueOf(pos.getZ()));
            String url = getUrl(world, pos);
            if (url != null) {
                entry.put("url", url);
            }
            result.put(Double.valueOf(index++), entry);
        }
        return result;
    }
}
