package net.milchmann77.milifi.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.Block;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Unterbau und Erdung des Blitzableiters.
 *
 * Unterbau: Unter dem Blitzableiter muss ein fester Block liegen - irgendeiner,
 * frueher musste es Metall sein. Fest heisst: festes Material und eine volle
 * Oberseite (Stein, Holz, Glas, eine obere Stufe ...).
 *
 * Erdung: Vom Unterbau muss eine ununterbrochene Kette leitender Bloecke bis
 * hinunter auf Y=1 fuehren - auch um Ecken und ueber Umwege. Welche Bloecke
 * leiten, steht in der Config; ist die Liste leer, leitet jeder feste Block.
 * Ein Blitzableiter auf festem Boden ist dann immer geerdet, einer auf einer
 * schwebenden Plattform nicht.
 *
 * Gesucht wird zuerst nach unten, dann zur Seite und erst zuletzt nach oben -
 * auf festem Boden ist der Weg so nach wenigen Dutzend Bloecken gefunden. Wie
 * viele Bloecke die Suche hoechstens ansieht, steht in der Config. Ungeladene
 * Chunks leiten nicht: geladen wird fuer die Suche nichts.
 */
public final class LightningGround {

    /** Ob ein Block leitet - fuer die Suche, ohne Welt pruefbar. */
    public interface Conductor {
        boolean conducts(BlockPos pos);
    }

    /** Auf dieser Hoehe ist der Boden erreicht. */
    public static final int GROUND_Y = 1;

    private static String[] parsedFrom;
    private static final List<Entry> ENTRIES = new ArrayList<Entry>();
    private static final Map<IBlockState, Boolean> CACHE = new IdentityHashMap<IBlockState, Boolean>();

    private LightningGround() {
    }

    // ------------------------------------------------------------------
    // Unterbau
    // ------------------------------------------------------------------

    /** Ist dieser Block ein fester Unterbau? */
    public static boolean solid(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        IBlockState state = world.getBlockState(pos);
        return state.getMaterial().isSolid()
                && state.getBlockFaceShape(world, pos, EnumFacing.UP) == BlockFaceShape.SOLID;
    }

    // ------------------------------------------------------------------
    // Erdung
    // ------------------------------------------------------------------

    /** Fuehrt vom Unterbau unter rod eine leitende Kette bis auf Y=1? */
    public static boolean grounded(final World world, BlockPos rod) {
        return grounded(rod.down(), new Conductor() {
            @Override
            public boolean conducts(BlockPos pos) {
                return LightningGround.conducts(world, pos);
            }
        }, Math.max(1, Milchmann77ConfigHandler.lightningRodGroundSearch));
    }

    /**
     * Die Suche selbst: Tiefensuche, nach unten zuerst.
     *
     * @param start der Unterbau
     * @param limit hoechstens so viele Bloecke ansehen
     */
    public static boolean grounded(BlockPos start, Conductor conductor, int limit) {
        if (start.getY() < 0 || !conductor.conducts(start)) {
            return false;
        }
        Deque<BlockPos> open = new ArrayDeque<BlockPos>();
        Set<Long> seen = new HashSet<Long>();
        open.push(start);
        seen.add(start.toLong());
        int visited = 0;
        while (!open.isEmpty() && visited < limit) {
            BlockPos pos = open.pop();
            visited++;
            if (pos.getY() <= GROUND_Y) {
                return true;
            }
            // Was zuletzt auf den Stapel kommt, ist als Naechstes dran: unten.
            visit(pos.up(), conductor, open, seen);
            visit(pos.north(), conductor, open, seen);
            visit(pos.south(), conductor, open, seen);
            visit(pos.west(), conductor, open, seen);
            visit(pos.east(), conductor, open, seen);
            visit(pos.down(), conductor, open, seen);
        }
        return false;
    }

    private static void visit(BlockPos pos, Conductor conductor, Deque<BlockPos> open, Set<Long> seen) {
        if (pos.getY() >= 0 && pos.getY() < 256 && seen.add(pos.toLong()) && conductor.conducts(pos)) {
            open.push(pos);
        }
    }

    /** Leitet der Block an dieser Stelle? Ungeladenes leitet nicht. */
    public static boolean conducts(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        IBlockState state = world.getBlockState(pos);
        if (!state.getMaterial().isSolid()) {
            return false;
        }
        String[] config = Milchmann77ConfigHandler.lightningRodConductors;
        if (config == null || config.length == 0) {
            return true;   // ohne Liste leitet alles, was fest ist
        }
        synchronized (CACHE) {
            if (config != parsedFrom) {
                parse(config);
            }
            Boolean known = CACHE.get(state);
            if (known == null) {
                known = Boolean.valueOf(matches(state));
                CACHE.put(state, known);
            }
            return known.booleanValue();
        }
    }

    // ------------------------------------------------------------------
    // Config: modid:block, modid:block:meta, ore:name
    // ------------------------------------------------------------------

    private static final class Entry {
        final ResourceLocation block;
        final int meta;            // -1 = jede
        final String ore;          // oder null

        Entry(ResourceLocation block, int meta, String ore) {
            this.block = block;
            this.meta = meta;
            this.ore = ore;
        }
    }

    private static void parse(String[] config) {
        parsedFrom = config;
        ENTRIES.clear();
        CACHE.clear();
        for (String raw : config) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String line = raw.trim();
            if (line.toLowerCase(Locale.ROOT).startsWith("ore:")) {
                ENTRIES.add(new Entry(null, -1, line.substring(4).trim()));
                continue;
            }
            String[] parts = line.split(":");
            if (parts.length < 2) {
                continue;
            }
            int meta = -1;
            if (parts.length >= 3) {
                try {
                    meta = Integer.parseInt(parts[2].trim());
                } catch (NumberFormatException e) {
                    meta = -1;
                }
            }
            ENTRIES.add(new Entry(new ResourceLocation(parts[0].trim(), parts[1].trim()), meta, null));
        }
    }

    private static boolean matches(IBlockState state) {
        Block block = state.getBlock();
        int meta = block.getMetaFromState(state);
        int[] oreIds = null;
        for (Entry entry : ENTRIES) {
            if (entry.ore != null) {
                if (oreIds == null) {
                    Item item = Item.getItemFromBlock(block);
                    oreIds = item == null || item == net.minecraft.init.Items.AIR ? new int[0]
                            : OreDictionary.getOreIDs(new ItemStack(item, 1, block.damageDropped(state)));
                }
                if (!OreDictionary.doesOreNameExist(entry.ore)) {
                    continue;   // getOreID wuerde den Namen sonst anlegen
                }
                int wanted = OreDictionary.getOreID(entry.ore);
                for (int id : oreIds) {
                    if (id == wanted) {
                        return true;
                    }
                }
            } else if (entry.block.equals(block.getRegistryName()) && (entry.meta < 0 || entry.meta == meta)) {
                return true;
            }
        }
        return false;
    }
}
