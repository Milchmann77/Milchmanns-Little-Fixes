package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.init.MilifiBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Sucht den Platz fuer eine Pfuetze nach einem Missgeschick.
 *
 * Zuerst unter die Fuesse. Liegt dort schon eine Pfuetze oder ist sonst kein
 * Platz, kommt sie direkt daneben - auf die Seite, der man am naechsten steht,
 * zuerst. Wo es neben einem eine Stufe hinuntergeht, laeuft sie hinab, nach
 * oben nie. Ueber Eck kommt sie nur, wenn nicht beide Seiten dazwischen
 * zugemauert sind. Steht man im Wasser, gibt es gar keine Pfuetze.
 *
 * Eine vorhandene Pfuetze wird nie ersetzt - auch keine fremde.
 */
public final class PuddleSpot {

    /** Was die Suche ueber einen Block wissen muss. */
    interface Floor {

        /** Hier darf eine Pfuetze hin: ersetzbar, keine Pfuetze, keine Fluessigkeit. */
        boolean free(BlockPos pos);

        /** Darunter liegt fester Boden. */
        boolean supported(BlockPos pos);

        /** Hier kaeme Fluessiges hindurch - keine Wand. */
        boolean passable(BlockPos pos);

        /** Wasser, Lava und dergleichen. */
        boolean liquid(BlockPos pos);
    }

    private PuddleSpot() {
    }

    /**
     * @param feet der Block, in dem der Spieler steht
     * @param x    genaue Position des Spielers, fuer die Reihenfolge der Nachbarn
     * @param z    dito
     * @return wohin die Pfuetze kommt, oder null, wenn ringsum alles belegt ist
     */
    @Nullable
    public static BlockPos find(World world, BlockPos feet, double x, double z) {
        return find(floor(world), feet, x, z);
    }

    @Nullable
    static BlockPos find(Floor floor, BlockPos feet, final double x, final double z) {
        if (floor.liquid(feet)) {
            return null;   // im Wasser verteilt es sich
        }
        BlockPos spot = column(floor, feet);
        if (spot != null) {
            return spot;
        }

        List<BlockPos> around = new ArrayList<BlockPos>(8);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    around.add(feet.add(dx, 0, dz));
                }
            }
        }
        // Die naechsten zuerst: gerade Nachbarn liegen naeher als die schraegen,
        // und von zwei geraden der auf der Seite, auf der man steht.
        Collections.sort(around, new Comparator<BlockPos>() {
            @Override
            public int compare(BlockPos a, BlockPos b) {
                return Double.compare(distanceSq(a, x, z), distanceSq(b, x, z));
            }
        });

        for (BlockPos next : around) {
            boolean diagonal = next.getX() != feet.getX() && next.getZ() != feet.getZ();
            if (diagonal
                    && !floor.passable(new BlockPos(next.getX(), feet.getY(), feet.getZ()))
                    && !floor.passable(new BlockPos(feet.getX(), feet.getY(), next.getZ()))) {
                continue;   // zwischen zwei Waenden kommt nichts ueber Eck
            }
            spot = column(floor, next);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /** Freier Platz in dieser Spalte: auf gleicher Hoehe, oder - ohne Boden darunter - eine Stufe tiefer. */
    @Nullable
    private static BlockPos column(Floor floor, BlockPos pos) {
        if (!floor.free(pos)) {
            return null;
        }
        if (floor.supported(pos)) {
            return pos;
        }
        BlockPos below = pos.down();
        return floor.free(below) && floor.supported(below) ? below : null;
    }

    private static double distanceSq(BlockPos pos, double x, double z) {
        double dx = pos.getX() + 0.5D - x;
        double dz = pos.getZ() + 0.5D - z;
        return dx * dx + dz * dz;
    }

    /** Die echte Welt. Ungeladenes gilt als belegt. */
    private static Floor floor(final World world) {
        return new Floor() {
            @Override
            public boolean free(BlockPos pos) {
                if (!world.isBlockLoaded(pos)) {
                    return false;
                }
                IBlockState state = world.getBlockState(pos);
                return state.getBlock() != MilifiBlocks.puddle
                        && !state.getMaterial().isLiquid()
                        && state.getBlock().isReplaceable(world, pos);
            }

            @Override
            public boolean supported(BlockPos pos) {
                // Die dreistellige Form: der letzte Parameter ist die Antwort
                // fuer ungeladene Chunks.
                return world.isSideSolid(pos.down(), EnumFacing.UP, false);
            }

            @Override
            public boolean passable(BlockPos pos) {
                if (!world.isBlockLoaded(pos)) {
                    return false;
                }
                // Eine Pfuetze ist keine Wand, auch wenn sie sich nicht ersetzen laesst.
                IBlockState state = world.getBlockState(pos);
                return state.getBlock() == MilifiBlocks.puddle || state.getBlock().isReplaceable(world, pos);
            }

            @Override
            public boolean liquid(BlockPos pos) {
                return world.isBlockLoaded(pos) && world.getBlockState(pos).getMaterial().isLiquid();
            }
        };
    }
}
