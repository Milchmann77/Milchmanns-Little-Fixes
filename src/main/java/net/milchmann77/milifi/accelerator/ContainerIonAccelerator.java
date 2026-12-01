package net.milchmann77.milifi.accelerator;

import net.milchmann77.milifi.machine.MachineNetwork;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Das Fenster des Schwerionenbeschleunigers auf beiden Seiten: vier Plaetze
 * (Eingang A und B, Ausgabe, Fuellplatz) und das Inventar. Tanks, Energie und
 * Fortschritt schickt der Server alle paar Ticks selbst (MachineNetwork.State).
 */
public class ContainerIonAccelerator extends Container {

    /** Wo die Plaetze im Fenster liegen - dieselben Zahlen zeichnet GuiIonAccelerator. */
    public static final int[][] SLOTS = {{13, 19}, {49, 19}, {113, 19}, {137, 51}};
    public static final int INV_X = 8;
    public static final int INV_Y = 104;

    final TileEntityIonAccelerator te;
    private int ticks;

    public ContainerIonAccelerator(InventoryPlayer inventory, TileEntityIonAccelerator te) {
        this.te = te;
        for (int i = 0; i < SLOTS.length; i++) {
            final int index = i;
            addSlotToContainer(new SlotItemHandler(te.items(), i, SLOTS[i][0], SLOTS[i][1]) {
                @Override
                public boolean isItemValid(ItemStack stack) {
                    return index != TileEntityIonAccelerator.SLOT_OUT && super.isItemValid(stack);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inventory, 9 + row * 9 + col, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    public TileEntityIonAccelerator tile() {
        return te;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !te.isInvalid() && te.getWorld().getTileEntity(te.getPos()) == te
                && player.getDistanceSqToCenter(te.getPos()) <= 64.0D;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (ticks++ % TileEntityIonAccelerator.SYNC_TICKS != 0) {
            return;
        }
        for (IContainerListener listener : listeners) {
            if (listener instanceof EntityPlayerMP) {
                MachineNetwork.sendState((EntityPlayerMP) listener, te.getPos(), te.guiState());
            }
        }
    }

    /** Umschalt-Klick: aus der Maschine ins Inventar, aus dem Inventar in Eingang A, B oder den Fuellplatz. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        int machine = SLOTS.length;
        if (index < machine) {
            if (!mergeItemStack(stack, machine, inventorySlots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            for (int i = 0; i < machine && !moved; i++) {
                if (i != TileEntityIonAccelerator.SLOT_OUT && inventorySlots.get(i).isItemValid(stack)) {
                    moved = mergeItemStack(stack, i, i + 1, false);
                }
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }
}
