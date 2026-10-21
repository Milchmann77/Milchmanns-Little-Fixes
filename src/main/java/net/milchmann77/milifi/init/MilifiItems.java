package net.milchmann77.milifi.init;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.Milifi;
import net.milchmann77.milifi.compat.MatterBoomerangs;
import net.milchmann77.milifi.item.ItemBedrockArmor;
import net.milchmann77.milifi.item.ItemBedrockAxe;
import net.milchmann77.milifi.item.ItemBedrockHoe;
import net.milchmann77.milifi.item.ItemBedrockPickaxe;
import net.milchmann77.milifi.item.ItemBedrockSpade;
import net.milchmann77.milifi.item.ItemBedrockSword;
import net.milchmann77.milifi.item.ItemCrypto;
import net.milchmann77.milifi.item.ItemClarityCapsule;
import net.milchmann77.milifi.item.ItemPoop;
import net.milchmann77.milifi.item.ItemDogWhistle;
import net.milchmann77.milifi.item.ItemEnderAxe;
import net.milchmann77.milifi.item.ItemEnderHoe;
import net.milchmann77.milifi.item.ItemEnderPickaxe;
import net.milchmann77.milifi.item.ItemEnderSpade;
import net.milchmann77.milifi.item.ItemEnderSword;
import net.milchmann77.milifi.item.ItemFlintAxe;
import net.milchmann77.milifi.item.ItemFlintHoe;
import net.milchmann77.milifi.item.ItemFlintPickaxe;
import net.milchmann77.milifi.item.ItemFlintSpade;
import net.milchmann77.milifi.item.ItemFlintSword;
import net.milchmann77.milifi.item.ItemIridiumAxe;
import net.milchmann77.milifi.item.ItemIridiumHoe;
import net.milchmann77.milifi.item.ItemIridiumPickaxe;
import net.milchmann77.milifi.item.ItemIridiumSpade;
import net.milchmann77.milifi.item.ItemIridiumSword;
import net.milchmann77.milifi.item.ItemOrganicCharcoal;
import net.milchmann77.milifi.item.ItemOrganicCoke;
import net.milchmann77.milifi.item.ItemPlasticAxe;
import net.milchmann77.milifi.item.ItemPlasticHoe;
import net.milchmann77.milifi.item.ItemPlasticPickaxe;
import net.milchmann77.milifi.item.ItemPlasticSpade;
import net.milchmann77.milifi.item.ItemPlasticSword;
import net.milchmann77.milifi.item.ItemSnowShovel;
import net.milchmann77.milifi.item.ItemStoneArmor;
import net.milchmann77.milifi.item.ItemWoodArmor;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemFood;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.registries.IForgeRegistry;

public class MilifiItems {

	public static final ItemBedrockSpade bedrockSpade = new ItemBedrockSpade(Milifi.bedrockToolMaterial);
    public static final ItemBedrockPickaxe bedrockPickaxe = new ItemBedrockPickaxe(Milifi.bedrockToolMaterial);
    public static final ItemBedrockAxe bedrockAxe = new ItemBedrockAxe(Milifi.bedrockToolMaterial);
    public static final ItemBedrockSword bedrockSword = new ItemBedrockSword(Milifi.bedrockToolMaterial);
    public static final ItemBedrockHoe bedrockHoe = new ItemBedrockHoe(Milifi.bedrockToolMaterial);
    public static final ItemFlintSpade flintSpade = new ItemFlintSpade(Milifi.flintToolMaterial);
    public static final ItemFlintPickaxe flintPickaxe = new ItemFlintPickaxe(Milifi.flintToolMaterial);
    public static final ItemFlintAxe flintAxe = new ItemFlintAxe(Milifi.flintToolMaterial);
    public static final ItemFlintSword flintSword = new ItemFlintSword(Milifi.flintToolMaterial);
    public static final ItemFlintHoe flintHoe = new ItemFlintHoe(Milifi.flintToolMaterial);
    public static final ItemEnderSpade enderSpade = new ItemEnderSpade(Milifi.enderToolMaterial);
    public static final ItemEnderPickaxe enderPickaxe = new ItemEnderPickaxe(Milifi.enderToolMaterial);
    public static final ItemEnderAxe enderAxe = new ItemEnderAxe(Milifi.enderToolMaterial);
    public static final ItemEnderSword enderSword = new ItemEnderSword(Milifi.enderToolMaterial);
    public static final ItemEnderHoe enderHoe = new ItemEnderHoe(Milifi.enderToolMaterial);
    public static final ItemIridiumSpade iridiumSpade = new ItemIridiumSpade(Milifi.iridiumToolMaterial);
    public static final ItemIridiumPickaxe iridiumPickaxe = new ItemIridiumPickaxe(Milifi.iridiumToolMaterial);
    public static final ItemIridiumAxe iridiumAxe = new ItemIridiumAxe(Milifi.iridiumToolMaterial);
    public static final ItemIridiumSword iridiumSword = new ItemIridiumSword(Milifi.iridiumToolMaterial);
    public static final ItemIridiumHoe iridiumHoe = new ItemIridiumHoe(Milifi.iridiumToolMaterial);
    public static final ItemPlasticSpade plasticSpade = new ItemPlasticSpade(Milifi.plasticToolMaterial);
    public static final ItemPlasticPickaxe plasticPickaxe = new ItemPlasticPickaxe(Milifi.plasticToolMaterial);
    public static final ItemPlasticAxe plasticAxe = new ItemPlasticAxe(Milifi.plasticToolMaterial);
    public static final ItemPlasticSword plasticSword = new ItemPlasticSword(Milifi.plasticToolMaterial);
    public static final ItemPlasticHoe plasticHoe = new ItemPlasticHoe(Milifi.plasticToolMaterial);
        
    public static final ItemWoodArmor woodHelmet = new ItemWoodArmor(Milifi.woodArmorMaterial, 0, EntityEquipmentSlot.HEAD);
    public static final ItemWoodArmor woodChestplate = new ItemWoodArmor(Milifi.woodArmorMaterial, 1, EntityEquipmentSlot.CHEST);
    public static final ItemWoodArmor woodLeggings = new ItemWoodArmor(Milifi.woodArmorMaterial, 2, EntityEquipmentSlot.LEGS);
    public static final ItemWoodArmor woodBoots = new ItemWoodArmor(Milifi.woodArmorMaterial, 3, EntityEquipmentSlot.FEET);
    public static final ItemStoneArmor stoneHelmet = new ItemStoneArmor(Milifi.stoneArmorMaterial, 0, EntityEquipmentSlot.HEAD);
    public static final ItemStoneArmor stoneChestplate = new ItemStoneArmor(Milifi.stoneArmorMaterial, 1, EntityEquipmentSlot.CHEST);
    public static final ItemStoneArmor stoneLeggings = new ItemStoneArmor(Milifi.stoneArmorMaterial, 2, EntityEquipmentSlot.LEGS);
    public static final ItemStoneArmor stoneBoots = new ItemStoneArmor(Milifi.stoneArmorMaterial, 3, EntityEquipmentSlot.FEET);
    public static final ItemBedrockArmor bedrockHelmet = new ItemBedrockArmor(Milifi.bedrockArmorMaterial, 0, EntityEquipmentSlot.HEAD);
    public static final ItemBedrockArmor bedrockChestplate = new ItemBedrockArmor(Milifi.bedrockArmorMaterial, 1, EntityEquipmentSlot.CHEST);
    public static final ItemBedrockArmor bedrockLeggings = new ItemBedrockArmor(Milifi.bedrockArmorMaterial, 2, EntityEquipmentSlot.LEGS);
    public static final ItemBedrockArmor bedrockBoots = new ItemBedrockArmor(Milifi.bedrockArmorMaterial, 3, EntityEquipmentSlot.FEET);
	public static final Item poop = new ItemPoop(1, 0.0F, false).setAlwaysEdible();
	public static final Item soakedPaper = new Item().setCreativeTab(net.minecraft.creativetab.CreativeTabs.MATERIALS);
	public static final Item dogWhistle = new ItemDogWhistle();
	public static final Item clarityCapsule = new ItemClarityCapsule();
	public static final ItemFood omelet = new ItemFood(4, false);
	public static final ItemDoor itemBedrockDoor = new ItemDoor(MilifiBlocks.blockBedrockDoor);
	public static final Item sugarCharcoal = new ItemOrganicCharcoal();
	public static final Item sugarCoke = new ItemOrganicCoke();
	public static final Item cactusCharcoal = new ItemOrganicCharcoal();
	public static final Item cactusCoke = new ItemOrganicCoke();
	public static final Item snowShovel = new ItemSnowShovel(Item.ToolMaterial.IRON);

    public static void setName(Item item, String name) {
    	item.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, name));
    	item.setUnlocalizedName(name);
    }
    
    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> event) {
    	IForgeRegistry<Item> registry = event.getRegistry();
    	registry.registerAll(bedrockSpade, bedrockPickaxe, bedrockAxe, bedrockSword, bedrockHoe);
    	registry.registerAll(flintSpade, flintPickaxe, flintAxe, flintSword, flintHoe);
    	registry.registerAll(woodHelmet, woodChestplate, woodLeggings, woodBoots);
    	registry.registerAll(stoneHelmet, stoneChestplate, stoneLeggings, stoneBoots);
    	registry.registerAll(bedrockHelmet, bedrockChestplate, bedrockLeggings, bedrockBoots);
    	registry.registerAll(enderSpade, enderPickaxe, enderAxe, enderSword, enderHoe);
    	registry.registerAll(iridiumSpade, iridiumPickaxe, iridiumAxe, iridiumSword, iridiumHoe);
    	registry.registerAll(plasticSpade, plasticPickaxe, plasticAxe, plasticSword, plasticHoe);
    	registry.register(poop);
    	registry.register(soakedPaper);
    	registry.register(dogWhistle);
    	registry.register(clarityCapsule);
    	registry.register(omelet);
    	registry.register(snowShovel);
    	registry.register(itemBedrockDoor);
    	registry.registerAll(sugarCharcoal, sugarCoke, cactusCharcoal, cactusCoke);
    	// Alle Kryptowaehrungen aus assets/milifi/coins.txt, siehe MilifiCoins.
    	for (ItemCrypto coin : MilifiCoins.all()) {
    		registry.register(coin);
    	}
    	// Werkzeuge und Ruestungen aus den Materien von ProjectEX, siehe MilifiMatterTools.
    	for (Item tool : MilifiMatterTools.all()) {
    		registry.register(tool);
    	}
    	// Bumerangs aus Materie - nur mit Reforged und ProjectE, siehe compat/MatterBoomerangs.
    	for (Item boomerang : MatterBoomerangs.all()) {
    		registry.register(boomerang);
    	}
    	OreDictionary.registerOre("itemScrap", poop);
    }
    
    public static void init() {
    	setName(bedrockSpade, "bedrock_spade");
    	setName(bedrockPickaxe, "bedrock_pickaxe");
    	setName(bedrockAxe, "bedrock_axe");
    	setName(bedrockSword, "bedrock_sword");
    	setName(bedrockHoe, "bedrock_hoe");
    	setName(flintSpade, "flint_spade");
    	setName(flintPickaxe, "flint_pickaxe");
    	setName(flintAxe, "flint_axe");
    	setName(flintSword, "flint_sword");
    	setName(flintHoe, "flint_hoe");
    	setName(enderSpade, "ender_spade");
    	setName(enderPickaxe, "ender_pickaxe");
    	setName(enderAxe, "ender_axe");
    	setName(enderSword, "ender_sword");
    	setName(enderHoe, "ender_hoe");
    	setName(iridiumSpade, "iridium_spade");
    	setName(iridiumPickaxe, "iridium_pickaxe");
    	setName(iridiumAxe, "iridium_axe");
    	setName(iridiumSword, "iridium_sword");
    	setName(iridiumHoe, "iridium_hoe");
    	setName(plasticSpade, "plastic_spade");
    	setName(plasticPickaxe, "plastic_pickaxe");
    	setName(plasticAxe, "plastic_axe");
    	setName(plasticSword, "plastic_sword");
    	setName(plasticHoe, "plastic_hoe");
    	setName(woodHelmet, "wood_helmet");
    	setName(woodChestplate, "wood_chestplate");
    	setName(woodLeggings, "wood_leggings");
    	setName(woodBoots, "wood_boots");
    	setName(stoneHelmet, "stone_helmet");
    	setName(stoneChestplate, "stone_chestplate");
    	setName(stoneLeggings, "stone_leggings");
    	setName(stoneBoots, "stone_boots");
    	setName(bedrockHelmet, "bedrock_helmet");
    	setName(bedrockChestplate, "bedrock_chestplate");
    	setName(bedrockLeggings, "bedrock_leggings");
    	setName(bedrockBoots, "bedrock_boots");
    	setName(poop, "poop");
    	setName(soakedPaper, "soaked_paper");
    	setName(dogWhistle, "dog_whistle");
    	setName(clarityCapsule, "clarity_capsule");
    	setName(omelet, "omelet");   
    	setName(snowShovel, "snow_shovel");  
    	setName(itemBedrockDoor, "item_bedrock_door");
    	setName(sugarCharcoal, "sugar_charcoal");
    	setName(sugarCoke, "sugar_coke");
    	setName(cactusCharcoal, "cactus_charcoal");
    	setName(cactusCoke, "cactus_coke");
    }
    
}