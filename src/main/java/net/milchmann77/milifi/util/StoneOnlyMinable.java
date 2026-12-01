package net.milchmann77.milifi.util;

import java.util.Random;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.BlockStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenMinable;

/**
 * Die Erzadern von IC2 (Kupfer, Zinn, Blei, Uran) - nur in Stein.
 *
 * IC2 nimmt Minecrafts WorldGenMinable, das eigentlich nur Stein ersetzt. Es
 * fragt dafuer aber jeden Block (isReplaceableOreGen), und die Planeten von
 * Galacticraft und seinen Erweiterungen sagen fuer ihr Gestein immer ja - so
 * landen Kupfer und Uran im Mars- und Venusgestein. core/Ic2Transformer setzt in
 * IC2 statt WorldGenMinable diese Klasse ein: dieselbe Ader, Zufall fuer Zufall
 * gleich, aber ersetzt wird nur minecraft:stone in seinen natuerlichen Sorten
 * (Stein, Granit, Diorit, Andesit) - wie in der Oberwelt bisher auch.
 *
 * Mit "IC2 ores only in stone?" = false in der Config wieder wie bei IC2.
 */
public class StoneOnlyMinable extends WorldGenMinable {

    private final IBlockState ore;
    private final int count;

    public StoneOnlyMinable(IBlockState ore, int count) {
        super(ore, count);
        this.ore = ore;
        this.count = count;
    }

    /** Natuerlicher Stein: minecraft:stone ohne die polierten Sorten. */
    public static boolean isStone(IBlockState state) {
        if (state == null || state.getBlock() != Blocks.STONE) {
            return false;
        }
        try {
            return state.getValue(BlockStone.VARIANT).isNatural();
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    /** Wie WorldGenMinable.generate - nur dass allein isStone zaehlt. */
    @Override
    public boolean generate(World world, Random rand, BlockPos position) {
        if (!Milchmann77ConfigHandler.ic2OresOnlyInStone) {
            return super.generate(world, rand, position);
        }
        float angle = rand.nextFloat() * (float) Math.PI;
        double x0 = (double) ((float) (position.getX() + 8) + MathHelper.sin(angle) * (float) count / 8.0F);
        double x1 = (double) ((float) (position.getX() + 8) - MathHelper.sin(angle) * (float) count / 8.0F);
        double z0 = (double) ((float) (position.getZ() + 8) + MathHelper.cos(angle) * (float) count / 8.0F);
        double z1 = (double) ((float) (position.getZ() + 8) - MathHelper.cos(angle) * (float) count / 8.0F);
        double y0 = (double) (position.getY() + rand.nextInt(3) - 2);
        double y1 = (double) (position.getY() + rand.nextInt(3) - 2);

        for (int i = 0; i < count; ++i) {
            float f = (float) i / (float) count;
            double cx = x0 + (x1 - x0) * (double) f;
            double cy = y0 + (y1 - y0) * (double) f;
            double cz = z0 + (z1 - z0) * (double) f;
            double spread = rand.nextDouble() * (double) count / 16.0D;
            double width = (double) (MathHelper.sin((float) Math.PI * f) + 1.0F) * spread + 1.0D;
            double height = (double) (MathHelper.sin((float) Math.PI * f) + 1.0F) * spread + 1.0D;
            int minX = MathHelper.floor(cx - width / 2.0D);
            int minY = MathHelper.floor(cy - height / 2.0D);
            int minZ = MathHelper.floor(cz - width / 2.0D);
            int maxX = MathHelper.floor(cx + width / 2.0D);
            int maxY = MathHelper.floor(cy + height / 2.0D);
            int maxZ = MathHelper.floor(cz + width / 2.0D);

            for (int x = minX; x <= maxX; ++x) {
                double dx = ((double) x + 0.5D - cx) / (width / 2.0D);
                if (dx * dx >= 1.0D) {
                    continue;
                }
                for (int y = minY; y <= maxY; ++y) {
                    double dy = ((double) y + 0.5D - cy) / (height / 2.0D);
                    if (dx * dx + dy * dy >= 1.0D) {
                        continue;
                    }
                    for (int z = minZ; z <= maxZ; ++z) {
                        double dz = ((double) z + 0.5D - cz) / (width / 2.0D);
                        if (dx * dx + dy * dy + dz * dz < 1.0D) {
                            BlockPos pos = new BlockPos(x, y, z);
                            if (isStone(world.getBlockState(pos))) {
                                world.setBlockState(pos, ore, 2);
                            }
                        }
                    }
                }
            }
        }
        return true;
    }
}
