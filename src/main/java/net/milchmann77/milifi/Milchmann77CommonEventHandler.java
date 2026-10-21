package net.milchmann77.milifi;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;


@Mod.EventBusSubscriber
public class Milchmann77CommonEventHandler {
	
	  @SubscribeEvent
	  public void playerInteract(PlayerInteractEvent event) {
	    if (!event.getEntityPlayer().isCreative()) {
	      boolean setCreative = false;
	      String block = event.getWorld().getBlockState(event.getPos()).getBlock().getUnlocalizedName();
	      if (!block.contains("ommand") && !block.contains("structureBlock") && event.getItemStack() != null)
	      {
	        block = event.getItemStack().getUnlocalizedName();
	      }
	      if (block.contains("ommand") || block.contains("structureBlock"))
	        setCreative = true; 
	      (event.getEntityPlayer()).capabilities.isCreativeMode = setCreative;
	    } 
	  }
	  
	  @SubscribeEvent
	  public void breakCommandBlock(BlockEvent.BreakEvent event) {
	    Block block = event.getState().getBlock();
	    if (!event.getPlayer().isCreative() && (
	      block == Blocks.COMMAND_BLOCK || block == Blocks.CHAIN_COMMAND_BLOCK || block == Blocks.REPEATING_COMMAND_BLOCK || block == Blocks.STRUCTURE_BLOCK)) {
	      
	      block.removedByPlayer(block.getDefaultState(), event.getWorld(), event.getPos(), event.getPlayer(), false);
	      Block.spawnAsEntity(event.getWorld(), event.getPos(), new ItemStack(block));
	      (event.getPlayer()).capabilities.isCreativeMode = false;
	      if (event.getPlayer().getHeldItemMainhand() != null) {
	        ItemStack item = event.getPlayer().getHeldItemMainhand();
	        item.damageItem(1, event.getPlayer());
	      } 
	    } 
	  }

	  // Der Hunde-Kot in festen Abstaenden ist entfallen. Hunde bekommen in
	  // Schritt 2 dasselbe Darm-Konto wie Spieler.
}