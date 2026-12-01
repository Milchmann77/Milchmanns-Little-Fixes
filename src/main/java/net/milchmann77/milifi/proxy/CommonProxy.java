package net.milchmann77.milifi.proxy;

import net.milchmann77.milifi.Milchmann77CommonEventHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.compat.AetherSkyroot;
import net.milchmann77.milifi.compat.AxesAndShears;
import net.milchmann77.milifi.compat.MatterBoomerangs;
import net.milchmann77.milifi.compat.ThermalSoakedPaper;
import net.milchmann77.milifi.compat.WalletEmc;
import net.milchmann77.milifi.compat.WaterSkinCompat;
import net.milchmann77.milifi.element.ElementRadiation;
import net.milchmann77.milifi.element.ElementSetup;
import net.milchmann77.milifi.element.RadiationNearby;
import net.milchmann77.milifi.init.MilifiAdvancements;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.milchmann77.milifi.init.MilifiEntities;
import net.milchmann77.milifi.init.MilifiGuis;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.init.MilifiMatterBlocks;
import net.milchmann77.milifi.init.MilifiMatterTools;
import net.milchmann77.milifi.item.MilifiRepair;
import net.milchmann77.milifi.item.matter.MatterEmc;
import net.milchmann77.milifi.needs.NeedsCapability;
import net.milchmann77.milifi.needs.NeedsHandler;
import net.milchmann77.milifi.needs.NeedsSync;
import net.milchmann77.milifi.needs.PuddleGravity;
import net.milchmann77.milifi.tileentity.TileEntitySnowMelter;
import net.milchmann77.milifi.util.CommandBlockGuard;
import net.milchmann77.milifi.util.FoodCanning;
import net.milchmann77.milifi.util.GeigerNetwork;
import net.milchmann77.milifi.util.GeigerTracker;
import net.milchmann77.milifi.util.GrassAfterRain;
import net.milchmann77.milifi.util.PotionStackHandler;
import net.milchmann77.milifi.util.SanityCourseHandler;
import net.milchmann77.milifi.util.SnowCompactor;
import net.milchmann77.milifi.wallet.WalletEvents;
import net.milchmann77.milifi.wallet.WalletNetwork;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;

public class CommonProxy {

	public void preinit(FMLPreInitializationEvent event) {
		NeedsCapability.register();
		NeedsSync.register();
		WalletNetwork.register();
		// Der Geldautomat: Konten, Kontoauszug, Meldungen - siehe atm/AtmNetwork.
		net.milchmann77.milifi.atm.AtmNetwork.register();
		// Wo der Geigerzaehler in Bloecken Strahlendes findet - der Server sagt es dem Spieler.
		GeigerNetwork.register();
		// Beim Beitritt: kann die Gegenseite Items ueber 32767 senden und lesen?
		net.milchmann77.milifi.util.ItemIdCheck.register();
		MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.util.ItemIdCheck.class);
		// Die Fenster von Schwerionenbeschleuniger und Gasverfluessiger - siehe machine/MachineNetwork.
		net.milchmann77.milifi.machine.MachineNetwork.register();
		// Rezeptwahl: der Knopf unter dem Ergebnisfeld schaltet auf dem Server weiter (crafting/RecipeChoice).
		net.milchmann77.milifi.crafting.RecipeChoiceNetwork.register();
		if (Loader.isModLoaded("galacticraftplanets")) {
			net.milchmann77.milifi.machine.MachineNetwork.setActionRouter(
					net.milchmann77.milifi.compat.gc.GasLiquefierHooks::action);
		}
		MinecraftForge.EVENT_BUS.register(MilifiEntities.class);
		MilifiItems.init();
		MilifiBlocks.init();
		MinecraftForge.EVENT_BUS.register(MilifiItems.class);
		MinecraftForge.EVENT_BUS.register(MilifiBlocks.class);
		// Bloecke aus den Materien von ProjectEX - die Liste ist ohne ProjectEX leer.
		MinecraftForge.EVENT_BUS.register(MilifiMatterBlocks.class);
		// Forge Energy am Reaktor von IC2 und seinen Kammern - fuer Mekanism-Kabel und Co.
		// (compat/ic2/ReactorEnergy). Vor dem ersten Laden einer Welt.
		if (Loader.isModLoaded("ic2")) {
			MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.compat.ic2.ReactorEnergy.class);
		}
		// Karten als Bauble tragen (map/WornMapBauble) - die Capability muss haengen, bevor
		// die ersten Kartenstapel entstehen. Nur mit Baubles: sonst fehlen dessen Klassen.
		if (Loader.isModLoaded("baubles")) {
			MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.map.WornMapBauble.class);
		}
	}
	
	public void init(FMLInitializationEvent event) {
		MinecraftForge.EVENT_BUS.register(new Milchmann77CommonEventHandler());
		// Befehlsbloecke und Befehlscomputer: nur Operatoren mit dem Rollgabelschluessel.
		MinecraftForge.EVENT_BUS.register(new CommandBlockGuard());
		MinecraftForge.EVENT_BUS.register(new SanityCourseHandler());
		MinecraftForge.EVENT_BUS.register(new PotionStackHandler());
		MinecraftForge.EVENT_BUS.register(new NeedsHandler());
		// Die Pfuetze faellt wie Sand, und auf sie kommt nichts drauf.
		MinecraftForge.EVENT_BUS.register(PuddleGravity.class);
		MinecraftForge.EVENT_BUS.register(new MilifiAdvancements());
		MinecraftForge.EVENT_BUS.register(new SnowCompactor());
		// Nach dem Regen waechst Gras auf freien Grasbloecken.
		MinecraftForge.EVENT_BUS.register(new GrassAfterRain());
		// Brenndauer im Ofen: Grashalme 0,125 Items, halbhohes Gras 0,25 Items (util/FurnaceFuels).
		MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.util.FurnaceFuels.class);
		MinecraftForge.EVENT_BUS.register(TileEntitySnowMelter.class);
		// Radioaktive Elemente im Inventar - nach dem Prinzip von IC2.
		MinecraftForge.EVENT_BUS.register(ElementRadiation.class);
		// Strahlung in der Naehe: Uebelkeit und Strahlenkrankheit, die mit jeder Sekunde laenger wird.
		MinecraftForge.EVENT_BUS.register(RadiationNearby.class);
		// Strahlung auch fuer Mobs, kein Mob immun - siehe element/RadiationMobs.
		MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.element.RadiationMobs.class);
		// Giftige Elemente im Inventar vergiften - siehe element/ElementToxicity.
		MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.element.ElementToxicity.class);
		// Rezeptwahl: wem welches Craftingfeld gehoert und seine gemerkte Wahl (crafting/RecipeChoice).
		MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.crafting.RecipeChoice.Events());
		// Die Fenster von milifi (bisher die Geldboerse) und wer eine fremde Geldboerse aufhebt.
		NetworkRegistry.INSTANCE.registerGuiHandler(Milchmann77Constants.MODID, new MilifiGuis());
		if (MilifiItems.hasWallet()) {
			MinecraftForge.EVENT_BUS.register(new WalletEvents());
		}
		// Geldautomat: beim Einloggen eingegangene Ueberweisungen melden und einbuchen.
		MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.atm.AtmEvents.class);
		// Karten im Rahmen aktualisieren sich selbst, wenn sich in ihrem Gebiet etwas aendert (map/FramedMaps).
		MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.map.FramedMaps());
		// Geigerzaehler: strahlende Gegenstaende in Kisten, Maschinen und Reaktoren - siehe GeigerTracker.
		if (MilifiItems.hasGeigerCounter()) {
			MinecraftForge.EVENT_BUS.register(new GeigerTracker());
		}

		// EMC fuer die Materie-Werkzeuge und -Ruestungen, siehe MatterEmc. Die
		// Teile gibt es nur mit ProjectE - und nur dann darf MatterEmc geladen
		// werden, sonst fehlen ihm die Klassen von ProjectE.
		if (!MilifiMatterTools.all().isEmpty()) {
			MatterEmc.register();
		}
		// Ebenso fuer die Materie-Bumerangs (gibt es nur mit Reforged), siehe compat/BoomerangEmc.
		MatterBoomerangs.registerEmc();

		// Werkzeuge und Ruestungen am Amboss mit ihrem Werkstoff reparieren - siehe MilifiRepair.
		MilifiRepair.init();

		// Der Duenger von Industrial Foregoing zaehlt wie der Kothaufen als itemScrap.
		MilifiItems.registerForeignScrap();

		// Die Geldboerse bekommt nie einen EMC-Wert - sonst landet sie im naechsten Relais.
		// Nur mit ProjectE: sonst fehlen WalletEmc dessen Klassen.
		if (MilifiItems.hasWallet() && Loader.isModLoaded("projecte")) {
			WalletEmc.register();
		}
		// Kernbrennstoff aus Gasen und Fluessigkeiten ohne den EMC seines Behaelters (compat/ic2/NuclearEmc).
		if (Loader.isModLoaded("projecte") && Loader.isModLoaded("ic2")) {
			net.milchmann77.milifi.compat.ic2.NuclearEmc.register();
		}

		// Aether II: Skyroot-Werkzeuge und -Schwert wie gewoehnliches Holz - ohne
		// Mehrfach-Drops und ohne den Tooltip dazu, siehe AetherSkyroot.
		if (Loader.isModLoaded("aether")) {
			AetherSkyroot.apply();
		}
	}

	public void postinit(FMLPostInitializationEvent event) {
		// Jedes Lebensmittel in IC2-Konservendosen - erst jetzt, wenn alle Mods
		// ihre Items angelegt haben.
		FoodCanning.register();

		// Alle Aexte und Scheren ins OreDict (toolAxe, toolShears) und zu
		// TreeCapitator - aus demselben Grund erst jetzt.
		AxesAndShears.register();

		// Zwei gleiche verzauberte Buecher im Arcane Ensorcellator: feste Rezepte je
		// Verzauberung und Stufe, damit JEI sie zeigt - JEI liest Thermals Liste erst danach.
		if (Loader.isModLoaded("thermalexpansion")) {
			net.milchmann77.milifi.compat.te.EnchanterBooks.addBookRecipes();
		}

		// Die Reichweite-Verzauberung von Cyclic je Stufe, fuer Bloecke und Wesen -
		// Cyclic meldet seinen Handler in init an, ersetzt wird er jetzt.
		net.milchmann77.milifi.compat.CyclicReach.init();

		// Water Skin zaehlt jedes Getraenk ein zweites Mal - siehe WaterSkinCompat.
		// Erst jetzt, denn Water Skin meldet seinen Handler in init an.
		WaterSkinCompat.disableDrinkHandler();

		// Die chemischen Elemente, die das Modpack nicht hat. Erst jetzt: milifi
		// laedt nach allen anderen Mods, die ihre Elemente damit schon eingetragen haben.
		ElementSetup.postInit(Loader.instance().getConfigDir());

		// Pissegetraenktes Papier in der Zentrifuge: Papier und Abwasser. Erst jetzt, wenn
		// alle Fluessigkeiten registriert sind - und nur mit Thermal Expansion.
		if (Loader.isModLoaded("thermalexpansion")) {
			ThermalSoakedPaper.register();
		}

		// Brennstaebe: Kernbrennstoff in der Werkbank, Canning Machine, Thermal Centrifuge -
		// erst nach ElementSetup, wenn die Elemente im OreDict stehen. Nur mit IC2.
		if (Loader.isModLoaded("ic2")) {
			net.milchmann77.milifi.compat.ic2.NuclearRecipes.register(org.apache.logging.log4j.LogManager.getLogger("milifi"));
		}

		// Rohes Desh im Alloy Smelter von EnderIO: Dilithium, Einsteinium und 1000 mB
		// Wasserstoff, der Behaelter bleibt - erst nach ElementSetup (Einsteinium im OreDict).
		if (Loader.isModLoaded("enderio") && Loader.isModLoaded("galacticraftplanets")) {
			net.milchmann77.milifi.compat.eio.DeshAlloy.register();
		}
	}
}