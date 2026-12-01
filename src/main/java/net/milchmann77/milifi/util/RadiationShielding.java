package net.milchmann77.milifi.util;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Was Strahlung abhaelt: Blei, Wolfram und der Verstaerkte Stein von IC2 -
 * dazu immer die Blei- und die Wolframtruhe von milifi.
 *
 * Abschirmend ist, was in der Config steht (radiationShielding): ore:blockLead
 * meint jeden Bleiblock jeder Mod, ore:blockTungsten und ore:blockWolfram jeden
 * Wolframblock, ic2:resource:11 den Verstaerkten Stein (IC2s Stahlbeton) - dazu
 * geht modid:block oder modid:block:meta. Die
 * Liste entsteht beim ersten Gebrauch (dann steht das OreDict laengst fest) und
 * neu, wenn sich die Config aendert - eine unveraenderliche Tabelle Block ->
 * Metadaten, die ohne Sperre gelesen wird: Partikel und Strahlen fragen oft.
 *
 * Steht ein abschirmender Block auf der geraden Linie zwischen Quelle und
 * Spieler, kommt nichts an (blocked): keine Strahlung, kein Knacken. Die
 * gruenen Funken des Geigerzaehlers fliegen durch alles andere hindurch und
 * prallen an abschirmenden Bloecken ab (step).
 */
public final class RadiationShielding {

    /** Steht fuer "alle Metadaten". */
    private static final BitSet ALL = new BitSet();

    private static volatile Snapshot snapshot;

    private static final class Snapshot {
        final String[] from;
        final Map<Block, BitSet> blocks;

        Snapshot(String[] from, Map<Block, BitSet> blocks) {
            this.from = from;
            this.blocks = blocks;
        }
    }

    private RadiationShielding() {
    }

    /** Schirmt dieser Block ab? */
    public static boolean shields(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.AIR) {
            return false;
        }
        if (block instanceof net.milchmann77.milifi.chest.BlockShieldedChest) {
            return true;   // Blei- und Wolframtruhe schirmen ab wie ihr Metall
        }
        BitSet metas = blocks().get(block);
        if (metas == null) {
            return false;
        }
        if (metas == ALL) {
            return true;
        }
        return metas.get(block.getMetaFromState(state) & 0xFFFF) || metas.get(block.damageDropped(state) & 0xFFFF);
    }

    /** Abschirmend an dieser Stelle der Welt? Was nicht geladen ist, schirmt nicht. */
    public static Predicate<BlockPos> in(final World world) {
        return pos -> world.isBlockLoaded(pos) && shields(world.getBlockState(pos));
    }

    /** Neu aufbauen lassen. */
    public static void reset() {
        snapshot = null;
    }

    private static Map<Block, BitSet> blocks() {
        String[] config = Milchmann77ConfigHandler.radiationShielding;
        Snapshot current = snapshot;
        if (current == null || current.from != config) {
            // Die Config-Felder bekommen bei einer Aenderung ein neues Array.
            current = new Snapshot(config, build(config));
            snapshot = current;
        }
        return current.blocks;
    }

    /** Die Tabelle zu den Eintraegen: ore:name, modid:block, modid:block:meta, modid:block:*. */
    static Map<Block, BitSet> build(@Nullable String[] config) {
        Map<Block, BitSet> found = new IdentityHashMap<Block, BitSet>();
        if (config == null) {
            return found;
        }
        for (String raw : config) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String line = raw.trim();
            if (line.toLowerCase(Locale.ROOT).startsWith("ore:")) {
                String name = line.substring(4).trim();
                if (!name.isEmpty() && OreDictionary.doesOreNameExist(name)) {
                    for (ItemStack stack : OreDictionary.getOres(name, false)) {
                        Block block = Block.getBlockFromItem(stack.getItem());
                        int meta = stack.getMetadata();
                        add(found, block, meta == OreDictionary.WILDCARD_VALUE ? -1 : meta);
                    }
                }
                continue;
            }
            String[] parts = line.split(":");
            if (parts.length < 2 || parts.length > 3) {
                continue;
            }
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(parts[0].trim(), parts[1].trim()));
            int meta = -1;
            if (parts.length == 3 && !parts[2].trim().equals("*")) {
                try {
                    meta = Integer.parseInt(parts[2].trim());
                } catch (NumberFormatException e) {
                    continue;
                }
            }
            add(found, block, meta);
        }
        return found;
    }

    private static void add(Map<Block, BitSet> found, @Nullable Block block, int meta) {
        if (block == null || block == Blocks.AIR) {
            return;
        }
        BitSet metas = found.get(block);
        if (metas == ALL) {
            return;
        }
        if (meta < 0) {
            found.put(block, ALL);
            return;
        }
        if (metas == null) {
            metas = new BitSet();
            found.put(block, metas);
        }
        metas.set(meta & 0xFFFF);
    }

    // ------------------------------------------------------------------
    // Strahlen
    // ------------------------------------------------------------------

    /**
     * Liegt auf der Strecke von (x0, y0, z0) nach (x1, y1, z1) ein abschirmender
     * Block? Angesehen wird jeder Block, durch den die Strecke geht (Amanatides
     * und Woo), ausser dem Block der Quelle selbst (skip).
     */
    public static boolean blocked(Predicate<BlockPos> shields, double x0, double y0, double z0,
                                  double x1, double y1, double z1, @Nullable BlockPos skip) {
        int x = MathHelper.floor(x0);
        int y = MathHelper.floor(y0);
        int z = MathHelper.floor(z0);
        int endX = MathHelper.floor(x1);
        int endY = MathHelper.floor(y1);
        int endZ = MathHelper.floor(z1);
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        int stepX = dx > 0 ? 1 : dx < 0 ? -1 : 0;
        int stepY = dy > 0 ? 1 : dy < 0 ? -1 : 0;
        int stepZ = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double deltaX = stepX != 0 ? Math.abs(1.0D / dx) : Double.POSITIVE_INFINITY;
        double deltaY = stepY != 0 ? Math.abs(1.0D / dy) : Double.POSITIVE_INFINITY;
        double deltaZ = stepZ != 0 ? Math.abs(1.0D / dz) : Double.POSITIVE_INFINITY;
        double maxX = stepX > 0 ? (x + 1 - x0) / dx : stepX < 0 ? (x0 - x) / -dx : Double.POSITIVE_INFINITY;
        double maxY = stepY > 0 ? (y + 1 - y0) / dy : stepY < 0 ? (y0 - y) / -dy : Double.POSITIVE_INFINITY;
        double maxZ = stepZ > 0 ? (z + 1 - z0) / dz : stepZ < 0 ? (z0 - z) / -dz : Double.POSITIVE_INFINITY;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int steps = Math.abs(endX - x) + Math.abs(endY - y) + Math.abs(endZ - z);
        for (int i = 0; ; i++) {
            pos.setPos(x, y, z);
            if ((skip == null || !skip.equals(pos)) && shields.test(pos)) {
                return true;
            }
            if (i >= steps) {
                return false;
            }
            if (maxX < maxY && maxX < maxZ) {
                x += stepX;
                maxX += deltaX;
            } else if (maxY < maxZ) {
                y += stepY;
                maxY += deltaY;
            } else {
                z += stepZ;
                maxZ += deltaZ;
            }
        }
    }

    /** Dasselbe in der Welt. */
    public static boolean blocked(World world, double x0, double y0, double z0, double x1, double y1, double z1,
                                  @Nullable BlockPos skip) {
        return blocked(in(world), x0, y0, z0, x1, y1, z1, skip);
    }

    /**
     * Ein Schritt eines Funkens um motion weiter, Achse fuer Achse: Durch Bloecke,
     * die nicht abschirmen, fliegt er hindurch; vor einem abschirmenden prallt er
     * ab (die Geschwindigkeit dieser Achse kehrt sich um). Steckt er selbst in
     * einem abschirmenden Block, kommt er heraus. Weniger als ein Block je
     * Schritt und Achse.
     */
    public static void step(Predicate<BlockPos> shields, double[] position, double[] motion) {
        BlockPos.MutableBlockPos here = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos there = new BlockPos.MutableBlockPos();
        for (int axis = 0; axis < 3; axis++) {
            double next = position[axis] + motion[axis];
            int from = MathHelper.floor(position[axis]);
            int to = MathHelper.floor(next);
            if (from != to) {
                here.setPos(MathHelper.floor(position[0]), MathHelper.floor(position[1]), MathHelper.floor(position[2]));
                there.setPos(axis == 0 ? to : here.getX(), axis == 1 ? to : here.getY(), axis == 2 ? to : here.getZ());
                if (shields.test(there) && !shields.test(here)) {
                    motion[axis] = -motion[axis];
                    continue;
                }
            }
            position[axis] = next;
        }
    }
}
