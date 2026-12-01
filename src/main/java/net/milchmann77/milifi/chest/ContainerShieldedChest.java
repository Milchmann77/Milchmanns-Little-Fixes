package net.milchmann77.milifi.chest;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Das Fenster der Blei- und Wolframtruhe: oben die Truhe (Spalten und Reihen
 * nach ChestType), darunter das Inventar. Shift-Klick schiebt zwischen beiden
 * hin und her wie bei Minecrafts Truhe.
 */
public class ContainerShieldedChest extends Container {

    private final TileEntityShieldedChest chest;
    private final int chestSlots;

    public ContainerShieldedChest(InventoryPlayer playerInventory, TileEntityShieldedChest chest) {
        this.chest = chest;
        ChestType type = chest.type();
        this.chestSlots = type.size();
        chest.open(playerInventory.player);

        for (int row = 0; row < type.rows; row++) {
            for (int col = 0; col < type.columns; col++) {
                addSlotToContainer(new SlotItemHandler(chest.items(), col + row * type.columns,
                        type.chestLeft() + col * 18, type.chestTop() + row * 18));
            }
        }
        int left = type.inventoryLeft();
        int top = type.inventoryTop();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, left + col * 18, top + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, left + col * 18, top + 58));
        }
    }

    public TileEntityShieldedChest chest() {
        return chest;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !chest.isInvalid() && chest.isUsableByPlayer(player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack moved = ItemStack.EMPTY;
        Slot slot = inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            moved = stack.copy();
            if (index < chestSlots) {
                if (!mergeItemStack(stack, chestSlots, inventorySlots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!mergeItemStack(stack, 0, chestSlots, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.putStack(ItemStack.EMPTY);
            } else {
                slot.onSlotChanged();
            }
        }
        return moved;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        chest.close(player);
    }
}
