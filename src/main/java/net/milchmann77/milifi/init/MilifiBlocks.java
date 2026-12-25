package net.milchmann77.milifi.init;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.block.BlockBedrockDoor;
import net.milchmann77.milifi.block.BlockLightningRod;
import net.milchmann77.milifi.block.BlockPuddle;
import net.milchmann77.milifi.block.BlockSnowMelter;
import net.milchmann77.milifi.element.ElementContent;
import net.milchmann77.milifi.item.ItemBlockSnowMelter;
import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.registries.IForgeRegistry;

public class MilifiBlocks {

	public static final BlockBedrockDoor blockBedrockDoor = new BlockBedrockDoor();
	public static final Block blockAlphaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(45F).setResistance(90F).setUnlocalizedName("blockAlphaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockBetaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(405F).setResistance(810F).setUnlocalizedName("blockBetaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockGammaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(3645F).setResistance(7290F).setUnlocalizedName("blockGammaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockDeltaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(32805F).setResistance(65610F).setUnlocalizedName("blockDeltaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockEpsilonCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(295245F).setResistance(590490F).setUnlocalizedName("blockEpsilonCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockZetaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(2657205F).setResistance(5314410F).setUnlocalizedName("blockZetaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockEtaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(23914845F).setResistance(47829690F).setUnlocalizedName("blockEtaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockThetaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(215233605F).setResistance(430467210F).setUnlocalizedName("blockThetaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockIotaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(1937102445F).setResistance(3874204890F).setUnlocalizedName("blockIotaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockKappaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(17433922005F).setResistance(34867844010F).setUnlocalizedName("blockKappaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockLambdaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(156905298045F).setResistance(313810596090F).setUnlocalizedName("blockLambdaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockMyCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(1412147682405F).setResistance(2824295364810F).setUnlocalizedName("blockMyCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockNyCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(12709329141645F).setResistance(25418658283290F).setUnlocalizedName("blockNyCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockXiCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(114383962274805F).setResistance(228767924549610F).setUnlocalizedName("blockXiCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockOmikronCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(1029455660473245F).setResistance(2058911320946490F).setUnlocalizedName("blockOmikronCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockPiCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(9265100944259205F).setResistance(18530201888518410F).setUnlocalizedName("blockPiCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockRhoCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(83385908498332845F).setResistance(166771816996665690F).setUnlocalizedName("blockRhoCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockSigmaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(750473176484995605F).setResistance(1500946352969991210F).setUnlocalizedName("blockSigmaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockTauCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(6754258588364960445F).setResistance(13508517176729920890F).setUnlocalizedName("blockTauCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockYpsilonCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(60788327295284644005F).setResistance(121576654590569288010F).setUnlocalizedName("blockYpsilonCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockPhiCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(547094945657561796045F).setResistance(1094189891315123592090F).setUnlocalizedName("blockPhiCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockChiCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(4923854510918056164405F).setResistance(9847709021836112328810F).setUnlocalizedName("blockChiCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockPsiCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(44314690598262505479645F).setResistance(88629381196525010959290F).setUnlocalizedName("blockPsiCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block blockOmegaCoal = new Block(Material.ROCK, MapColor.BLACK).setHardness(398832215384362549316805F).setResistance(797664430768725098633610F).setUnlocalizedName("blockOmegaCoal").setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
	public static final Block lightningRod = new BlockLightningRod().setCreativeTab(CreativeTabs.REDSTONE);
	public static final Block snowMelter = new BlockSnowMelter().setCreativeTab(CreativeTabs.REDSTONE);
	/** Verschmilzt zwei Elemente zu einem neuen - siehe accelerator/IonFusion. */
	public static final Block ionAccelerator = new net.milchmann77.milifi.accelerator.BlockIonAccelerator()
			.setRegistryName(new net.minecraft.util.ResourceLocation("milifi", "ion_accelerator"));
	public static final Block puddle = new BlockPuddle();
	/** Truhen mit Strahlenschutz - siehe chest/ChestType. */
	public static final Block leadChest = new net.milchmann77.milifi.chest.BlockShieldedChest(net.milchmann77.milifi.chest.ChestType.LEAD);
	public static final Block tungstenChest = new net.milchmann77.milifi.chest.BlockShieldedChest(net.milchmann77.milifi.chest.ChestType.TUNGSTEN);
	/** Der Geldautomat - Konten fuer EMC, ForgeEssentials und Kryptowaehrungen, siehe atm/AtmBank. */
	public static final Block atm = new net.milchmann77.milifi.atm.BlockAtm();
	/** Das Unterwerk speist den Fahrdraht fuer elektrische Loks von Immersive Railroading (compat/ir/ElectricTrains). */
	public static final Block substation = new net.milchmann77.milifi.block.BlockSubstation();

	public static void init()
	{
		setName(blockBedrockDoor, "blockBedrockDoor");
		setName(blockAlphaCoal, "blockAlphaCoal");
		setName(blockBetaCoal, "blockBetaCoal");
		setName(blockGammaCoal, "blockGammaCoal");
		setName(blockDeltaCoal, "blockDeltaCoal");
		setName(blockEpsilonCoal, "blockEpsilonCoal");
		setName(blockZetaCoal, "blockZetaCoal");
		setName(blockEtaCoal, "blockEtaCoal");
		setName(blockThetaCoal, "blockThetaCoal");
		setName(blockIotaCoal, "blockIotaCoal");
		setName(blockKappaCoal, "blockKappaCoal");
		setName(blockLambdaCoal, "blockLambdaCoal");
		setName(blockMyCoal, "blockMyCoal");
		setName(blockNyCoal, "blockNyCoal");
		setName(blockXiCoal, "blockXiCoal");
		setName(blockOmikronCoal, "blockOmikronCoal");
		setName(blockPiCoal, "blockPiCoal");
		setName(blockRhoCoal, "blockRhoCoal");
		setName(blockSigmaCoal, "blockSigmaCoal");
		setName(blockTauCoal, "blockTauCoal");
		setName(blockYpsilonCoal, "blockYpsilonCoal");
		setName(blockPhiCoal, "blockPhiCoal");
		setName(blockChiCoal, "blockChiCoal");
		setName(blockPsiCoal, "blockPsiCoal");
		setName(blockOmegaCoal, "blockOmegaCoal");
		setName(lightningRod, "lightningRod");
		setName(snowMelter, "snowMelter");
		setName(puddle, "puddle");
	}
	
	@SubscribeEvent
	public static void register(RegistryEvent.Register<Block> event)
	{
		IForgeRegistry<Block> registry = event.getRegistry();
		registry.register(blockBedrockDoor);
		registry.register(blockAlphaCoal);
		registry.register(blockBetaCoal);
		registry.register(blockGammaCoal);
		registry.register(blockDeltaCoal);
		registry.register(blockEpsilonCoal);
		registry.register(blockZetaCoal);
		registry.register(blockEtaCoal);
		registry.register(blockThetaCoal);
		registry.register(blockIotaCoal);
		registry.register(blockKappaCoal);
		registry.register(blockLambdaCoal);
		registry.register(blockMyCoal);
		registry.register(blockNyCoal);
		registry.register(blockXiCoal);
		registry.register(blockOmikronCoal);
		registry.register(blockPiCoal);
		registry.register(blockRhoCoal);
		registry.register(blockSigmaCoal);
		registry.register(blockTauCoal);
		registry.register(blockYpsilonCoal);
		registry.register(blockPhiCoal);
		registry.register(blockChiCoal);
		registry.register(blockPsiCoal);
		registry.register(blockOmegaCoal);
		registry.register(lightningRod);
		registry.register(snowMelter);
		registry.register(ionAccelerator);
		registry.register(leadChest);
		registry.register(tungstenChest);
		registry.register(atm);
		if (hasSubstation()) {
			registry.register(substation);
		}
		// Die Pfuetze bekommt bewusst KEINEN ItemBlock - sonst koennte man
		// sie im Kreativmodus setzen.
		registry.register(puddle);
		// Die chemischen Elemente - angelegt immer alle, aktiv nur die fehlenden (element/Elements).
		ElementContent.registerBlocks(registry);
	}
	
	@SubscribeEvent
	public static void registerItem(RegistryEvent.Register<Item> event)
	{
		IForgeRegistry<Item> registry = event.getRegistry();
		registry.register(new ItemBlock(blockBedrockDoor).setRegistryName(blockBedrockDoor.getRegistryName()));
		registry.register(new ItemBlock(blockAlphaCoal).setRegistryName(blockAlphaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockBetaCoal).setRegistryName(blockBetaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockGammaCoal).setRegistryName(blockGammaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockDeltaCoal).setRegistryName(blockDeltaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockEpsilonCoal).setRegistryName(blockEpsilonCoal.getRegistryName()));
		registry.register(new ItemBlock(blockZetaCoal).setRegistryName(blockZetaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockEtaCoal).setRegistryName(blockEtaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockThetaCoal).setRegistryName(blockThetaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockIotaCoal).setRegistryName(blockIotaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockKappaCoal).setRegistryName(blockKappaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockLambdaCoal).setRegistryName(blockLambdaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockMyCoal).setRegistryName(blockMyCoal.getRegistryName()));
		registry.register(new ItemBlock(blockNyCoal).setRegistryName(blockNyCoal.getRegistryName()));
		registry.register(new ItemBlock(blockXiCoal).setRegistryName(blockXiCoal.getRegistryName()));
		registry.register(new ItemBlock(blockOmikronCoal).setRegistryName(blockOmikronCoal.getRegistryName()));
		registry.register(new ItemBlock(blockPiCoal).setRegistryName(blockPiCoal.getRegistryName()));
		registry.register(new ItemBlock(blockRhoCoal).setRegistryName(blockRhoCoal.getRegistryName()));
		registry.register(new ItemBlock(blockSigmaCoal).setRegistryName(blockSigmaCoal.getRegistryName()));
		registry.register(new ItemBlock(blockTauCoal).setRegistryName(blockTauCoal.getRegistryName()));
		registry.register(new ItemBlock(blockYpsilonCoal).setRegistryName(blockYpsilonCoal.getRegistryName()));
		registry.register(new ItemBlock(blockPhiCoal).setRegistryName(blockPhiCoal.getRegistryName()));
		registry.register(new ItemBlock(blockChiCoal).setRegistryName(blockChiCoal.getRegistryName()));
		registry.register(new ItemBlock(blockPsiCoal).setRegistryName(blockPsiCoal.getRegistryName()));
		registry.register(new ItemBlock(blockOmegaCoal).setRegistryName(blockOmegaCoal.getRegistryName()));
		registry.register(new ItemBlock(lightningRod).setRegistryName(lightningRod.getRegistryName()));
		registry.register(new ItemBlockSnowMelter(snowMelter).setRegistryName(snowMelter.getRegistryName()));
		registry.register(new ItemBlock(ionAccelerator).setRegistryName(ionAccelerator.getRegistryName()));
		registry.register(new ItemBlock(leadChest).setRegistryName(leadChest.getRegistryName()));
		registry.register(new ItemBlock(tungstenChest).setRegistryName(tungstenChest.getRegistryName()));
		registry.register(new ItemBlock(atm).setRegistryName(atm.getRegistryName()));
		if (hasSubstation()) {
			registry.register(new ItemBlock(substation).setRegistryName(substation.getRegistryName()));
		}
		ElementContent.registerItems(registry);
	}
	
	/** Das Unterwerk gibt es nur mit Immersive Railroading. */
	public static boolean hasSubstation() {
		return net.minecraftforge.fml.common.Loader.isModLoaded("immersiverailroading");
	}
	
	public static void setName(Block block, String name)
	{
		block.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, name));
		block.setUnlocalizedName(name);
	}
}