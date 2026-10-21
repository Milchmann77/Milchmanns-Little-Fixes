package net.milchmann77.milifi.needs;

import javax.annotation.Nullable;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Ein Eintrag aus der Config, der auf ein Item oder einen Block passt.
 *
 * Schreibweise:
 *   modid:name                      alles egal ausser dem Namen
 *   modid:name:3                    nur mit dieser Metadata
 *   modid:name:*                    Metadata ausdruecklich beliebig
 *   modid:name{BlockType:320}       zusaetzlich NBT-Bedingung - der saubere
 *                                   Weg, wenn man den Feldnamen kennt
 *   modid:name:3#320                Notnagel: irgendwo in den Daten der
 *                                   TileEntity steht die Zahl 320
 *
 * Zahlen werden beim NBT-Abgleich ueber Typgrenzen hinweg verglichen, eine 320
 * passt also auch auf ein Short oder Byte mit demselben Wert.
 *
 * Die #-Form ist fuer Deko-Mods gedacht, die hunderte Moebel in einen einzigen
 * Block stecken und nur ueber eine Nummer unterscheiden, deren Feldnamen man
 * nicht kennt. Sie ist die schlechtere Wahl: x, y, z, id und Arrays werden zwar
 * ausgelassen, aber jedes andere Zahlenfeld zaehlt mit. Wer den Namen kennt,
 * nimmt die geschweiften Klammern - "/harndrang block" zeigt ihn.
 *
 * Die NBT-Bedingung ist eine TEILMENGE: es muss alles vorkommen, was hier
 * steht, das Gegenueber darf aber mehr haben. Sonst wuerde jedes angebrochene
 * Getraenk durchfallen.
 */
public final class MatchSpec {

    public static final int ANY_META = -1;

    private final ResourceLocation name;
    private final int meta;
    private final NBTTagCompound nbt;
    private final Long number;

    private MatchSpec(ResourceLocation name, int meta, @Nullable NBTTagCompound nbt,
                      @Nullable Long number) {
        this.name = name;
        this.meta = meta;
        this.nbt = nbt;
        this.number = number;
    }

    /**
     * Liest einen Eintrag ein.
     *
     * @return der Eintrag, oder null wenn die Zeile nicht lesbar war
     */
    @Nullable
    public static MatchSpec parse(String text) {
        if (text == null) {
            return null;
        }
        String rest = text.trim();
        if (rest.isEmpty() || rest.startsWith("#")) {
            return null;
        }

        NBTTagCompound nbt = null;
        int brace = rest.indexOf('{');
        if (brace >= 0) {
            String raw = rest.substring(brace).trim();
            rest = rest.substring(0, brace).trim();
            try {
                nbt = JsonToNBT.getTagFromJson(raw);
            } catch (NBTException e) {
                return null;
            }
        }

        Long number = null;
        int hash = rest.indexOf('#');
        if (hash >= 0) {
            try {
                number = Long.valueOf(Long.parseLong(rest.substring(hash + 1).trim()));
            } catch (NumberFormatException e) {
                return null;
            }
            rest = rest.substring(0, hash).trim();
        }

        String[] parts = rest.split(":");
        if (parts.length < 2 || parts.length > 3) {
            return null;
        }
        if (parts[0].trim().isEmpty() || parts[1].trim().isEmpty()) {
            return null;
        }

        int meta = ANY_META;
        if (parts.length == 3) {
            String m = parts[2].trim();
            if (!m.equals("*")) {
                try {
                    meta = Integer.parseInt(m);
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }

        return new MatchSpec(new ResourceLocation(parts[0].trim(), parts[1].trim()),
                meta, nbt, number);
    }

    /** Genauere Eintraege sollen zuerst geprueft werden. */
    public int specificity() {
        return (this.nbt != null ? 2 : 0)
                + (this.number != null ? 2 : 0)
                + (this.meta != ANY_META ? 1 : 0);
    }

    // ------------------------------------------------------------------
    // Vergleiche
    // ------------------------------------------------------------------

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item.getRegistryName() == null || !item.getRegistryName().equals(this.name)) {
            return false;
        }
        if (this.meta != ANY_META && stack.getMetadata() != this.meta) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (this.nbt != null && (tag == null || !contains(tag, this.nbt))) {
            return false;
        }
        if (this.number != null && (tag == null || !hasNumber(tag, this.number.longValue()))) {
            return false;
        }
        return true;
    }

    public boolean matches(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        ResourceLocation id = state.getBlock().getRegistryName();
        if (id == null || !id.equals(this.name)) {
            return false;
        }
        if (this.meta != ANY_META && state.getBlock().getMetaFromState(state) != this.meta) {
            return false;
        }
        if (this.nbt == null && this.number == null) {
            return true;
        }

        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return false;
        }
        NBTTagCompound tag = new NBTTagCompound();
        try {
            te.writeToNBT(tag);
        } catch (Throwable t) {
            return false;
        }

        if (this.nbt != null && !contains(tag, this.nbt)) {
            return false;
        }
        if (this.number != null && !hasNumber(tag, this.number.longValue())) {
            return false;
        }
        return true;
    }

    /**
     * Steckt diese Zahl irgendwo in den Daten?
     *
     * Ort und Kennung der TileEntity werden uebersprungen, sonst waere jeder
     * Block an x=320 eine Toilette.
     */
    public static boolean hasNumber(NBTTagCompound tag, long wanted) {
        for (String key : tag.getKeySet()) {
            if ("x".equals(key) || "y".equals(key) || "z".equals(key) || "id".equals(key)) {
                continue;
            }
            if (searchNumber(tag.getTag(key), wanted)) {
                return true;
            }
        }
        return false;
    }

    private static boolean searchNumber(@Nullable NBTBase tag, long wanted) {
        if (tag == null) {
            return false;
        }
        if (tag instanceof NBTPrimitive) {
            return ((NBTPrimitive) tag).getLong() == wanted;
        }
        if (tag instanceof NBTTagCompound) {
            NBTTagCompound compound = (NBTTagCompound) tag;
            for (String key : compound.getKeySet()) {
                if (searchNumber(compound.getTag(key), wanted)) {
                    return true;
                }
            }
            return false;
        }
        if (tag instanceof NBTTagList) {
            NBTTagList list = (NBTTagList) tag;
            for (int i = 0; i < list.tagCount(); i++) {
                if (searchNumber(list.get(i), wanted)) {
                    return true;
                }
            }
            return false;
        }
        // Int- und Byte-Arrays werden bewusst NICHT durchsucht: dort stehen in
        // aller Regel Koordinaten oder Rohdaten. DecoCraft legt unter "slaves"
        // die Position des Nachbarblocks ab - ohne diese Ausnahme waere jedes
        // Moebel neben einem Block bei 320 eine Toilette.
        return false;
    }

    /**
     * Steckt alles aus <code>needle</code> auch in <code>haystack</code>?
     *
     * Eigene Umsetzung statt NBTUtil, damit ueber die Bedeutung kein Zweifel
     * besteht: Teilmenge, nicht Gleichheit.
     */
    public static boolean contains(NBTTagCompound haystack, NBTTagCompound needle) {
        for (String key : needle.getKeySet()) {
            NBTBase want = needle.getTag(key);
            NBTBase have = haystack.getTag(key);
            if (!matchTag(have, want)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchTag(@Nullable NBTBase have, NBTBase want) {
        if (have == null) {
            return false;
        }
        if (want instanceof NBTTagCompound) {
            return have instanceof NBTTagCompound
                    && contains((NBTTagCompound) have, (NBTTagCompound) want);
        }
        if (want instanceof NBTTagList) {
            if (!(have instanceof NBTTagList)) {
                return false;
            }
            NBTTagList wantList = (NBTTagList) want;
            NBTTagList haveList = (NBTTagList) have;
            for (int i = 0; i < wantList.tagCount(); i++) {
                boolean found = false;
                for (int j = 0; j < haveList.tagCount() && !found; j++) {
                    found = matchTag(haveList.get(j), wantList.get(i));
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        }
        if (want instanceof NBTPrimitive && have instanceof NBTPrimitive) {
            // Zahlen ueber Typgrenzen hinweg vergleichen: eine 320 aus der
            // Config ist ein Int, die Mod haelt sie vielleicht als Short.
            NBTPrimitive a = (NBTPrimitive) want;
            NBTPrimitive b = (NBTPrimitive) have;
            if (isDecimal(want) || isDecimal(have)) {
                return a.getDouble() == b.getDouble();
            }
            return a.getLong() == b.getLong();
        }
        return want.equals(have);
    }

    private static boolean isDecimal(NBTBase tag) {
        return tag instanceof NBTTagFloat || tag instanceof NBTTagDouble;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(this.name.toString());
        if (this.meta != ANY_META) {
            sb.append(':').append(this.meta);
        }
        if (this.number != null) {
            sb.append('#').append(this.number);
        }
        if (this.nbt != null) {
            sb.append(this.nbt);
        }
        return sb.toString();
    }
}
