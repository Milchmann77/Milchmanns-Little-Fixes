package net.milchmann77.milifi.compat.cc;

import dan200.computercraft.shared.computer.blocks.TileComputerBase;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.items.ComputerItemFactory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Ein Befehlscomputer als Gegenstand - mit nichts als seiner Computer-ID.
 *
 * Mehr braucht es nicht: Programme und Dateien liegen unter dieser ID im
 * Weltordner (computer/<id>), und ein mit ihr aufgestellter Computer findet sie
 * wieder. Fuer den Rollgabelschluessel, siehe util/CommandBlockGuard.
 *
 * Nur anfassen, wenn ComputerCraft geladen ist.
 */
public final class CommandComputerDrops {

    private CommandComputerDrops() {
    }

    public static ItemStack stackFor(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileComputerBase)) {
            return ItemStack.EMPTY;
        }
        return ComputerItemFactory.create(((TileComputerBase) te).getComputerID(), null, ComputerFamily.Command);
    }
}
