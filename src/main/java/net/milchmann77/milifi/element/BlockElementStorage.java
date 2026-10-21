package net.milchmann77.milifi.element;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/** Speicherblock aus neun Barren - bei Nichtmetallen (Phosphor, Iod ...) aus neun Staub. */
public class BlockElementStorage extends BlockElement {

    public BlockElementStorage(int group) {
        super(Material.IRON, ElementForm.BLOCK, group);
        setHardness(5.0F);
        setResistance(10.0F);
        setSoundType(SoundType.METAL);
        for (int meta = 0; meta < 16; meta++) {
            setHarvestLevel("pickaxe", 1, getStateFromMeta(meta));
        }
    }

    private boolean metal(IBlockState state) {
        Element e = element(state);
        return e == null || e.kind == Element.Kind.METAL;
    }

    @Override
    public Material getMaterial(IBlockState state) {
        return metal(state) ? Material.IRON : Material.ROCK;
    }

    @Override
    public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
        return metal(state) ? MapColor.IRON : MapColor.STONE;
    }

    @Override
    public SoundType getSoundType(IBlockState state, net.minecraft.world.World world, BlockPos pos, Entity entity) {
        return metal(state) ? SoundType.METAL : SoundType.SAND;
    }

    /** Metallbloecke tragen ein Leuchtfeuer wie Eisen- und Goldbloecke. */
    @Override
    public boolean isBeaconBase(IBlockAccess world, BlockPos pos, BlockPos beacon) {
        IBlockState state = world.getBlockState(pos);
        return state.getBlock() == this && element(state) != null && metal(state);
    }
}
