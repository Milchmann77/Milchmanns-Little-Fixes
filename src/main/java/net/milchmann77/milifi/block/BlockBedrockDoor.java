package net.milchmann77.milifi.block;

import java.util.Random;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.Milifi;
import net.milchmann77.milifi.init.MilifiItems;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityNote;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class BlockBedrockDoor extends BlockDoor
{
  public BlockBedrockDoor() 
  {
    super(Material.IRON);
    
    setHardness(Milchmann77ConfigHandler.hardnessBedrockDoor);
    setResistance(6000000.0F);
    setSoundType(SoundType.STONE);
    disableStats();
    setUnlocalizedName("block_bedrock_door");
  }

  
  @SideOnly(Side.CLIENT)
  public void registerModels(BlockBedrockDoor name)
  {
    StateMap stateMap = (new StateMap.Builder()).ignore(new IProperty[]{POWERED}).build();
    ModelLoader.setCustomStateMapper(this, stateMap);
  }

  /**
   * Called when the block is right clicked by a player.
   */
  public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ)
  {
      if (worldIn.isRemote)
      {
    	  playerIn.playSound(Milchmann77Sounds.KNOCKING, 1.0F, (this.RANDOM.nextFloat() - this.RANDOM.nextFloat()) * 0.1F + 1.0F);
          return true;
      }
      else
      {
    	  // Nur den Schluessel schicken - uebersetzt wird beim Empfaenger. Milifi.localize
    	  // gibt es nur auf dem Client; auf einem Dedicated Server ist die Methode
    	  // entfernt, der Aufruf warf dort einen Fehler und die Nachricht kam nie an.
    	  playerIn.sendMessage(new TextComponentTranslation(getUnlocalizedName() + ".chat"));
    	  playerIn.playSound(Milchmann77Sounds.KNOCKING, 1.0F, 1.0F);
          return true;
      }
  }
  
  public String getUnlocalizedName()
  {
	  return "block_bedrock_door";
  }


  
  public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side)
  {
    if (side != EnumFacing.UP) return false;
    
    return super.canPlaceBlockOnSide(world, pos, side);
  }


  
  public Item getItemDropped(IBlockState state, Random rand, int fortune)
  {
    if (state.getValue(HALF) == BlockDoor.EnumDoorHalf.UPPER)
    {
      return null;
    }
    return MilifiItems.itemBedrockDoor;
  }

  public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state)
  {
      return new ItemStack(MilifiItems.itemBedrockDoor);
  }

  private Item getItem()
  {
      return MilifiItems.itemBedrockDoor;
  }
}
