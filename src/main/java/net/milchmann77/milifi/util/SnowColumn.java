package net.milchmann77.milifi.util;

import javax.annotation.Nullable;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Schnee in einer Spalte: wo er oben liegt, wie tief er ist, eine Schicht
 * wegnehmen, volle Schichten zu Bloecken machen.
 *
 * Schnee liegt immer oben in seiner Spalte. Winter Wonderland stapelt dabei
 * ganze Schneeschichten uebereinander (8 + 8 + 3), und darunter koennen
 * Schneebloecke liegen. Gesucht wird ueber die Niederschlagshoehe - die
 * Stelle, an der Regen und Schnee in dieser Spalte landen -, nicht durch die
 * ganze Hoehe der Welt: Eine Schneeschicht haelt keinen Niederschlag auf und
 * liegt deshalb genau dort, ein Schneeblock haelt ihn auf und liegt direkt
 * darunter.
 *
 * Nichts hier laedt einen Chunk nach. Geaendert wird nur, wo auch die
 * Nachbarn geladen sind (changeable): jede Aenderung benachrichtigt die sechs
 * Nachbarbloecke, und ein Nachbar in einem ungeladenen Chunk wuerde dabei
 * geladen - gibt es ihn noch nicht, sogar neu erzeugt. Am Rand des geladenen
 * Gebiets wuerde sich das sonst Chunk um Chunk weiterfressen.
 */
public final class SnowColumn {

    /** So viele Schichten ist ein Schneeblock wert. */
    public static final int LAYERS_PER_BLOCK = 8;

    private SnowColumn() {
    }

    /**
     * Darf in dieser Spalte Schnee geaendert werden, ohne dass die
     * Nachbar-Updates einen Chunk laden? Nur wenn sie selbst und alles um sie
     * herum geladen ist.
     */
    public static boolean changeable(World world, int x, int z) {
        return world.isAreaLoaded(new BlockPos(x, 64, z), 1);
    }

    /** Eine Schneeschicht - minecraft:snow_layer oder eine Mod-Schicht mit derselben Eigenschaft. */
    public static boolean isLayer(IBlockState state) {
        return state.getBlock() instanceof BlockSnow
                && state.getPropertyKeys().contains(BlockSnow.LAYERS);
    }

    /** Ein Schneeblock, minecraft:snow. */
    public static boolean isBlock(IBlockState state) {
        return state.getBlock() == Blocks.SNOW;
    }

    /** Eine volle Schneeschicht: minecraft:snow_layer mit 8 Schichten. */
    public static boolean isFull(IBlockState state) {
        return state.getBlock() == Blocks.SNOW_LAYER
                && state.getValue(BlockSnow.LAYERS).intValue() == LAYERS_PER_BLOCK;
    }

    /** minecraft:snow_layer mit so vielen Schichten. */
    public static IBlockState layers(int layers) {
        return Blocks.SNOW_LAYER.getDefaultState().withProperty(BlockSnow.LAYERS, Integer.valueOf(layers));
    }

    /**
     * Der oberste Schnee der Spalte - eine Schneeschicht oder ein
     * Schneeblock -, oder null. Auch null, wenn der Chunk nicht geladen ist.
     */
    @Nullable
    public static BlockPos top(World world, int x, int z) {
        BlockPos probe = new BlockPos(x, 0, z);
        if (!world.isBlockLoaded(probe)) {
            return null;
        }
        BlockPos pos = world.getPrecipitationHeight(probe);
        int height = world.getHeight();
        if (pos.getY() < height && isLayer(world.getBlockState(pos))) {
            // Uebereinandergestapelte Schichten: die oberste.
            BlockPos up = pos.up();
            while (up.getY() < height && isLayer(world.getBlockState(up))) {
                pos = up;
                up = up.up();
            }
            return pos;
        }
        BlockPos below = pos.down();
        if (below.getY() >= 0 && below.getY() < height && isBlock(world.getBlockState(below))) {
            return below;
        }
        return null;
    }

    /** Wie viele Schichten liegen von hier abwaerts - ein Schneeblock zaehlt 8. */
    public static int depth(World world, BlockPos top) {
        int layers = 0;
        for (BlockPos pos = top; pos.getY() >= 0; pos = pos.down()) {
            IBlockState state = world.getBlockState(pos);
            if (isBlock(state)) {
                layers += LAYERS_PER_BLOCK;
            } else if (isLayer(state)) {
                layers += state.getValue(BlockSnow.LAYERS).intValue();
            } else {
                break;
            }
        }
        return layers;
    }

    /**
     * Nimmt eine Schicht weg. Aus einem Schneeblock wird eine Schneeschicht
     * mit 7 Schichten - auch dabei geht ein Achtel weg. Die letzte Schicht
     * wird zu etwas Schmelzwasser, das von selbst versiegt; liegt darunter
     * noch Schnee, versickert sie einfach darin, damit der naechste Blick
     * den Schnee darunter gleich findet.
     */
    public static void meltOne(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (isBlock(state)) {
            world.setBlockState(pos, layers(LAYERS_PER_BLOCK - 1), 3);
            return;
        }
        if (!isLayer(state)) {
            return;
        }
        int layers = state.getValue(BlockSnow.LAYERS).intValue();
        if (layers > 1) {
            world.setBlockState(pos, state.withProperty(BlockSnow.LAYERS, Integer.valueOf(layers - 1)), 3);
        } else {
            IBlockState below = world.getBlockState(pos.down());
            if (isBlock(below) || isLayer(below)) {
                world.setBlockToAir(pos);
            } else {
                world.setBlockState(pos, Blocks.FLOWING_WATER.getDefaultState()
                        .withProperty(BlockLiquid.LEVEL, Integer.valueOf(7)), 3);
            }
        }
    }

    /**
     * Macht volle Schneeschichten in dieser Spalte zu Schneebloecken, von
     * unten nach oben durch den Stapel. Hoechstens budget Stueck. Am Rand des
     * geladenen Gebiets nichts (siehe changeable).
     *
     * @return wie viele es waren
     */
    public static int compactColumn(World world, int x, int z, int budget) {
        if (budget <= 0 || !changeable(world, x, z)) {
            return 0;
        }
        BlockPos probe = new BlockPos(x, 0, z);
        int height = world.getHeight();
        int done = 0;
        for (BlockPos pos = world.getPrecipitationHeight(probe);
                done < budget && pos.getY() >= 0 && pos.getY() < height; pos = pos.up()) {
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock() != Blocks.SNOW_LAYER) {
                break;
            }
            if (isFull(state)) {
                world.setBlockState(pos, Blocks.SNOW.getDefaultState(), 3);
                done++;
            }
        }
        return done;
    }
}
