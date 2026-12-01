package net.milchmann77.milifi.block;

import net.milchmann77.milifi.tileentity.TileEntityLightningRod;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockLightningRod extends Block implements ITileEntityProvider {

    public BlockLightningRod() {
        super(Material.IRON);
        setHardness(3.0F);
        setResistance(10.0F);
        setUnlocalizedName("lightning_rod");
    }

    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityLightningRod();
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    /**
     * Rechtsklick zeigt im Chat, wann es zuletzt eingeschlagen hat und mit wie
     * viel Energie - Datum und Uhrzeit im Milifi-Format. Fehlt ihm etwas
     * (fester Unterbau, Erdung), steht das dahinter. Wer schleicht, baut nur
     * etwas daran an.
     */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (player.isSneaking() || hand != EnumHand.MAIN_HAND) {
            return false;
        }
        if (!world.isRemote) {
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntityLightningRod) {
                TileEntityLightningRod rod = (TileEntityLightningRod) tile;
                rod.forgetGrounding();
                player.sendMessage(rod.describeLastStrike());
                ITextComponent problem = rod.describeProblem();
                if (problem != null) {
                    player.sendMessage(problem);
                }
            }
        }
        return true;
    }
    
    // sagt Minecraft, dass der Block Redstone-Signal liefern kann
    @Override
    public boolean canProvidePower(IBlockState state) {
        return true;
    }

    // gibt die Signalstärke aus (0 = aus, 15 = max)
    @Override
    public int getWeakPower(IBlockState blockState, IBlockAccess world, BlockPos pos, EnumFacing side) {
        if (world instanceof World) {
            World realWorld = (World) world;
            if (realWorld.isThundering()) {
                return 15; // volles Signal, wenn Gewitter
            }
        }
        return 0;
    }

    @Override
    public int getStrongPower(IBlockState blockState, IBlockAccess world, BlockPos pos, EnumFacing side) {
        // für direkten Signaloutput an Nachbarn (z. B. Repeater)
        return getWeakPower(blockState, world, pos, side);
    }

    // optional: Redstone aktualisieren, wenn der Block platziert wird
    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        super.onBlockAdded(world, pos, state);
        world.notifyNeighborsOfStateChange(pos, this, false);
    }

    // optional: Redstone aktualisieren, wenn der Block zerstört wird
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        world.notifyNeighborsOfStateChange(pos, this, false);
    }
}