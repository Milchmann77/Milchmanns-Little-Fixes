package net.milchmann77.milifi.init;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.client.ElementClient;
import net.milchmann77.milifi.compat.MatterBoomerangs;
import net.milchmann77.milifi.item.ItemCrypto;
import net.milchmann77.milifi.item.matter.IMatterItem;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class MilifiModels {
	
	@SubscribeEvent
	public static void register(ModelRegistryEvent event) {
    	register(MilifiItems.bedrockSpade);
    	register(MilifiItems.bedrockPickaxe);
    	register(MilifiItems.bedrockAxe);
    	register(MilifiItems.bedrockSword);
    	register(MilifiItems.bedrockHoe);
    	register(MilifiItems.flintSpade);
    	register(MilifiItems.flintPickaxe);
    	register(MilifiItems.flintAxe);
    	register(MilifiItems.flintSword);
    	register(MilifiItems.flintHoe);
    	register(MilifiItems.enderSpade);
    	register(MilifiItems.enderPickaxe);
    	register(MilifiItems.enderAxe);
    	register(MilifiItems.enderSword);
    	register(MilifiItems.enderHoe);
    	register(MilifiItems.iridiumSpade);
    	register(MilifiItems.iridiumPickaxe);
    	register(MilifiItems.iridiumAxe);
    	register(MilifiItems.iridiumSword);
    	register(MilifiItems.iridiumHoe);
    	register(MilifiItems.plasticSpade);
    	register(MilifiItems.plasticPickaxe);
    	register(MilifiItems.plasticAxe);
    	register(MilifiItems.plasticSword);
    	register(MilifiItems.plasticHoe);
    	register(MilifiItems.woodHelmet);
    	register(MilifiItems.woodChestplate);
    	register(MilifiItems.woodLeggings);
    	register(MilifiItems.woodBoots);
    	register(MilifiItems.stoneHelmet);
    	register(MilifiItems.stoneChestplate);
    	register(MilifiItems.stoneLeggings);
    	register(MilifiItems.stoneBoots);
    	register(MilifiItems.bedrockHelmet);
    	register(MilifiItems.bedrockChestplate);
    	register(MilifiItems.bedrockLeggings);
    	register(MilifiItems.bedrockBoots);
    	register(MilifiItems.poop);
    	register(MilifiItems.soakedPaper);
    	register(MilifiItems.dogWhistle);
    	register(MilifiItems.clarityCapsule);
    	register(MilifiItems.omelet);
    	register(MilifiItems.snowShovel);
    	register(MilifiItems.itemBedrockDoor);
    	register(MilifiItems.sugarCharcoal);
    	register(MilifiItems.sugarCoke);
    	register(MilifiItems.cactusCharcoal);
    	register(MilifiItems.cactusCoke);
    	if (MilifiItems.hasOreFilter()) {
    		register(MilifiItems.oreFilter);
    		register(MilifiItems.mekanismOreFilter);
    	}
    	if (MilifiItems.hasWallet()) {
    		register(MilifiItems.wallet);
    	}
    	if (MilifiItems.hasWaterWand()) {
    		register(MilifiItems.waterWand);
    	}
    	if (MilifiItems.hasGeigerCounter()) {
    		register(MilifiItems.geigerCounter);
    	}
    	if (MilifiItems.hasTrackGauge()) {
    		register(MilifiItems.trackGauge);
    	}
    	if (MilifiItems.hasWaystoneCompass()) {
    		register(MilifiItems.waystoneCompass);
    	}
    	
    	for (ItemCrypto coin : MilifiCoins.all()) {
    		register(coin);
    	}
    	
    	// Ein gemeinsames Modell je Werkzeugtyp und Ruestungsteil (milifi:matter_pickaxe,
    	// milifi:matter_helmet usw.), die Farbe der Stufe kommt erst beim Zeichnen dazu.
    	for (Item item : MilifiMatterTools.all()) {
    		String model = ((IMatterItem) item).getModelName();
    		ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(
    				Milchmann77Constants.MODID + ":" + model, "inventory"));
    	}
    	
    	// Die Materie-Bumerangs: je Stufe ein eigenes Modell (<stufe>_boomerang.json).
    	for (Item boomerang : MatterBoomerangs.all()) {
    		register(boomerang);
    	}
    	
    	// Die chemischen Elemente: graue Vorlagen, zur Laufzeit eingefaerbt (client/ElementClient).
    	ElementClient.registerModels();

    	// Die Brennstaebe fuer IC2 - je Element ein eigenes Bild (client/NuclearClient).
    	if (net.minecraftforge.fml.common.Loader.isModLoaded("ic2")) {
    		net.milchmann77.milifi.client.NuclearClient.registerModels();
    	}
    	
    	register(Item.getItemFromBlock(MilifiBlocks.blockBedrockDoor));
    	register(Item.getItemFromBlock(MilifiBlocks.blockAlphaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockBetaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockGammaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockDeltaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockEpsilonCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockZetaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockEtaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockThetaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockIotaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockKappaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockLambdaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockMyCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockNyCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockXiCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockOmikronCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockPiCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockRhoCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockSigmaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockTauCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockYpsilonCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockPhiCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockChiCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockPsiCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.blockOmegaCoal));
    	register(Item.getItemFromBlock(MilifiBlocks.lightningRod));   
    	register(Item.getItemFromBlock(MilifiBlocks.snowMelter)); 
    	register(Item.getItemFromBlock(MilifiBlocks.ionAccelerator));
    	register(Item.getItemFromBlock(MilifiBlocks.atm));
    	if (MilifiBlocks.hasSubstation()) {
    		register(Item.getItemFromBlock(MilifiBlocks.substation));
    	}

    	// Blei- und Wolframtruhe: als Gegenstand gezeichnet wie der Block (Item-Modell erbt von item/chest).
    	net.milchmann77.milifi.client.ShieldedChestItemRenderer chests = new net.milchmann77.milifi.client.ShieldedChestItemRenderer();
    	for (Block chest : new Block[] {MilifiBlocks.leadChest, MilifiBlocks.tungstenChest}) {
    		Item item = Item.getItemFromBlock(chest);
    		register(item);
    		item.setTileEntityItemStackRenderer(chests);
    	}
    	
    	// Die Materiebloecke: alle mit demselben grauen Modell, eingefaerbt in MatterBlockColors.
    	for (Block block : MilifiMatterBlocks.all()) {
    		register(Item.getItemFromBlock(block));
    	}
    }
	
	private static void register(Item item) {
    	ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
    }
}