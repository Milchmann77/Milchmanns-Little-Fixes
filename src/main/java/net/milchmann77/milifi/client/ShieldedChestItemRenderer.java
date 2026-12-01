package net.milchmann77.milifi.client;

import net.milchmann77.milifi.chest.BlockShieldedChest;
import net.milchmann77.milifi.chest.ChestType;
import net.milchmann77.milifi.chest.TileEntityShieldedChest;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Truhe als Gegenstand - in der Hand und im Inventar gezeichnet wie der
 * Block (RenderShieldedChest), wie bei Minecrafts Truhe. Das Item-Modell erbt
 * dafuer von minecraft:item/chest (builtin/entity).
 */
@SideOnly(Side.CLIENT)
public class ShieldedChestItemRenderer extends TileEntityItemStackRenderer {

    private final TileEntityShieldedChest[] shown = new TileEntityShieldedChest[ChestType.values().length];

    public ShieldedChestItemRenderer() {
        for (ChestType type : ChestType.values()) {
            shown[type.ordinal()] = TileEntityShieldedChest.create(type);
        }
    }

    @Override
    public void renderByItem(ItemStack stack, float partialTicks) {
        Block block = Block.getBlockFromItem(stack.getItem());
        if (block instanceof BlockShieldedChest) {
            TileEntityRendererDispatcher.instance.render(shown[((BlockShieldedChest) block).type.ordinal()],
                    0.0D, 0.0D, 0.0D, 0.0F, partialTicks);
            return;
        }
        super.renderByItem(stack, partialTicks);
    }
}
