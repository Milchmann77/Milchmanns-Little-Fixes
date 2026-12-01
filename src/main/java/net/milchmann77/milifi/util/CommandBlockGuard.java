package net.milchmann77.milifi.util;

import java.util.Locale;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Befehlsbloecke, Strukturbloecke und Befehlscomputer bauen nur Operatoren ab -
 * und nur mit dem Rollgabelschluessel (Crescent Hammer) von Thermal Foundation.
 *
 * Schleichen + Rechtsklick mit dem Schluessel nimmt den Block mitsamt seinen
 * Daten mit: Befehl, Modus, Name - alles steckt im Gegenstand (BlockEntityTag)
 * und kommt beim Aufstellen wieder mit. Beim Befehlscomputer genuegt die
 * Computer-ID; unter ihr liegen seine Programme im Weltordner. Auch das
 * gewoehnliche Abbauen klappt nur als Operator mit dem Schluessel in der Hand,
 * im Kreativmodus ebenso.
 *
 * Wer kein Operator ist, kann mit dem Schluessel an diesen Bloecken nichts
 * ausrichten, auch nicht drehen.
 *
 * Dazu der alte Kniff, mit dem Operatoren Befehlsbloecke auch im
 * Ueberlebensmodus bearbeiten und mit Daten aufstellen koennen: Solange sie
 * einen Befehlsblock anfassen oder in der Hand halten, gelten sie fuer
 * Minecraft als im Kreativmodus. Frueher bekam das jeder - jetzt nur noch
 * Operatoren.
 */
public class CommandBlockGuard {

    /** Operatorstufe, die auch Minecraft fuer Befehlsbloecke verlangt. */
    static final int OP_LEVEL = 2;

    // ------------------------------------------------------------------
    // Welche Bloecke, welcher Schluessel, wer darf
    // ------------------------------------------------------------------

    /** Befehlsblock, Strukturblock oder Befehlscomputer? */
    public static boolean isProtected(Block block) {
        if (block == Blocks.COMMAND_BLOCK || block == Blocks.CHAIN_COMMAND_BLOCK
                || block == Blocks.REPEATING_COMMAND_BLOCK || block == Blocks.STRUCTURE_BLOCK) {
            return true;
        }
        return isCommandComputer(block);
    }

    static boolean isCommandComputer(Block block) {
        ResourceLocation name = block.getRegistryName();
        return name != null && "computercraft".equals(name.getResourceDomain())
                && "command_computer".equals(name.getResourcePath());
    }

    /** Ist das ein Rollgabelschluessel (laut Config)? */
    public static boolean isWrench(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return false;
        }
        String name = stack.getItem().getRegistryName().toString().toLowerCase(Locale.ROOT);
        String[] wrenches = Milchmann77ConfigHandler.commandBlockWrenches;
        if (wrenches == null) {
            return false;
        }
        for (String entry : wrenches) {
            if (entry != null && name.equals(entry.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** Operator? Auf dem Client die Stufe, die der Server ihm mitgeteilt hat. */
    public static boolean isOp(EntityPlayer player) {
        return player.canUseCommand(OP_LEVEL, "");
    }

    // ------------------------------------------------------------------
    // Schleichen + Rechtsklick mit dem Schluessel
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        World world = event.getWorld();
        BlockPos pos = event.getPos();
        IBlockState state = world.getBlockState(pos);
        if (!isProtected(state.getBlock()) || !isWrench(event.getItemStack())) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        boolean op = isOp(player);
        if (op && !player.isSneaking()) {
            return;   // Operatoren duerfen ihn mit dem Schluessel drehen wie jeden Block
        }
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
        if (world.isRemote || event.getHand() != EnumHand.MAIN_HAND) {
            return;
        }
        if (!op) {
            player.sendStatusMessage(new TextComponentTranslation("milifi.commandblock.op_only"), true);
            return;
        }
        dismantle(world, pos, state, player);
    }

    // ------------------------------------------------------------------
    // Gewoehnliches Abbauen
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onBreak(BlockEvent.BreakEvent event) {
        IBlockState state = event.getState();
        if (!isProtected(state.getBlock())) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        event.setCanceled(true);
        if (player == null) {
            return;
        }
        if (!isOp(player)) {
            player.sendStatusMessage(new TextComponentTranslation("milifi.commandblock.op_only"), true);
            return;
        }
        if (!isWrench(player.getHeldItemMainhand())) {
            player.sendStatusMessage(new TextComponentTranslation("milifi.commandblock.wrench"), true);
            return;
        }
        // Selbst abbauen statt Minecraft machen lassen - so faellt der Block
        // mit seinen Daten heraus, und nichts doppelt.
        dismantle(event.getWorld(), event.getPos(), state, player);
    }

    /** Nimmt den Block mit seinen Daten mit. Im Kreativmodus faellt nichts heraus. */
    static void dismantle(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        ItemStack drop = withData(world, pos, state);
        world.playEvent(2001, pos, Block.getStateId(state));
        world.setBlockToAir(pos);
        if (drop.isEmpty() || player.isCreative()) {
            return;
        }
        EntityItem item = new EntityItem(world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, drop);
        item.setPickupDelay(10);
        world.spawnEntity(item);
    }

    /** Der Block als Gegenstand mitsamt seinen Daten. */
    static ItemStack withData(World world, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        if (isCommandComputer(block)) {
            return net.milchmann77.milifi.compat.cc.CommandComputerDrops.stackFor(world, pos);
        }
        Item item = Item.getItemFromBlock(block);
        if (item == null || item == net.minecraft.init.Items.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item, 1, block.damageDropped(state));
        TileEntity te = world.getTileEntity(pos);
        if (te != null) {
            NBTTagCompound data = te.writeToNBT(new NBTTagCompound());
            data.removeTag("x");
            data.removeTag("y");
            data.removeTag("z");
            data.removeTag("id");
            stack.setTagInfo("BlockEntityTag", data);
        }
        return stack;
    }

    // ------------------------------------------------------------------
    // Der alte Kniff fuer den Ueberlebensmodus - jetzt nur fuer Operatoren
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void playerInteract(PlayerInteractEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        boolean commandBlock = isProtected(event.getWorld().getBlockState(event.getPos()).getBlock());
        if (!commandBlock) {
            ItemStack held = event.getItemStack();
            commandBlock = !held.isEmpty() && held.getItem() != null
                    && isProtected(Block.getBlockFromItem(held.getItem()));
        }
        player.capabilities.isCreativeMode = commandBlock && isOp(player);
    }
}
