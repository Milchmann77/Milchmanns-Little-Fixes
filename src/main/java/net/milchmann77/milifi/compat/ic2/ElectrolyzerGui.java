package net.milchmann77.milifi.compat.ic2;

import java.util.List;

import ic2.core.ContainerBase;
import ic2.core.block.machine.gui.GuiElectrolyzer;
import ic2.core.block.machine.tileentity.TileEntityElectrolyzer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidTank;

/**
 * Fenster des IC2-Elektrolyseurs, nur auf dem Client: Der Tooltip einer Ausgabe
 * (GuiElectrolyzer$1.getToolTip, umgeschrieben von core/ElectrolyzerTransformer)
 * zeigt unter IC2s "Output Tank: Down" noch, wie voll milifis Puffer dieser
 * Richtung ist - rot, wenn er voll ist und der Elektrolyseur deshalb wartet.
 * Den Stand schickt IC2, solange das Fenster offen ist (ElectrolyzerBuffers).
 */
public final class ElectrolyzerGui {

    private ElectrolyzerGui() {
    }

    public static void tooltip(List<String> lines, GuiElectrolyzer.ElectrolyzerFluidTank output) {
        if (lines == null || output == null) {
            return;
        }
        try {
            EnumFacing side = output.getSide();
            Minecraft mc = Minecraft.getMinecraft();
            Container open = mc.player == null ? null : mc.player.openContainer;
            if (side == null || !(open instanceof ContainerBase)) {
                return;
            }
            Object base = ((ContainerBase<?>) open).base;
            if (!(base instanceof TileEntityElectrolyzer)) {
                return;
            }
            FluidTank buffer = ElectrolyzerBuffers.buffer((TileEntityElectrolyzer) base, side);
            if (buffer == null) {
                return;
            }
            int amount = buffer.getFluidAmount();
            int capacity = buffer.getCapacity();
            lines.add((amount >= capacity ? TextFormatting.RED : TextFormatting.GRAY)
                    + I18n.format("milifi.electrolyzer.buffer", amount, capacity));
        } catch (RuntimeException e) {
            // ein Tooltip darf das Fenster nie umwerfen
        }
    }
}
