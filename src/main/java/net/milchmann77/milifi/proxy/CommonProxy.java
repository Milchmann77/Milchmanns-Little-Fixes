package net.milchmann77.milifi.proxy;

import net.milchmann77.milifi.Milchmann77CommonEventHandler;
import net.milchmann77.milifi.compat.MatterBoomerangs;
import net.milchmann77.milifi.compat.WaterSkinCompat;
import net.milchmann77.milifi.element.ElementRadiation;
import net.milchmann77.milifi.element.ElementSetup;
import net.milchmann77.milifi.init.MilifiAdvancements;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.milchmann77.milifi.init.MilifiEntities;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.init.MilifiMatterTools;
import net.milchmann77.milifi.item.matter.MatterEmc;
import net.milchmann77.milifi.needs.NeedsCapability;
import net.milchmann77.milifi.needs.NeedsHandler;
import net.milchmann77.milifi.needs.NeedsSync;
import net.milchmann77.milifi.tileentity.TileEntitySnowMelter;
import net.milchmann77.milifi.util.FoodCanning;
import net.milchmann77.milifi.util.PotionStackHandler;
import net.milchmann77.milifi.util.SanityCourseHandler;
import net.milchmann77.milifi.util.SnowCompactor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

public class CommonProxy {

	public void preinit(FMLPreInitializationEvent event) {
		NeedsCapability.register();
		NeedsSync.register();
		MinecraftForge.EVENT_BUS.register(MilifiEntities.class);
		MilifiItems.init();
		MilifiBlocks.init();
		MinecraftForge.EVENT_BUS.register(MilifiItems.class);
		MinecraftForge.EVENT_BUS.register(MilifiBlocks.class);
	}
	
	public void init(FMLInitializationEvent event) {
		MinecraftForge.EVENT_BUS.register(new Milchmann77CommonEventHandler());
		MinecraftForge.EVENT_BUS.register(new SanityCourseHandler());
		MinecraftForge.EVENT_BUS.register(new PotionStackHandler());
		MinecraftForge.EVENT_BUS.register(new NeedsHandler());
		MinecraftForge.EVENT_BUS.register(new MilifiAdvancements());
		MinecraftForge.EVENT_BUS.register(new SnowCompactor());
		MinecraftForge.EVENT_BUS.register(TileEntitySnowMelter.class);
		// Radioaktive Elemente im Inventar - nach dem Prinzip von IC2.
		MinecraftForge.EVENT_BUS.register(ElementRadiation.class);

		// EMC fuer die Materie-Werkzeuge und -Ruestungen, siehe MatterEmc. Die
		// Teile gibt es nur mit ProjectE - und nur dann darf MatterEmc geladen
		// werden, sonst fehlen ihm die Klassen von ProjectE.
		if (!MilifiMatterTools.all().isEmpty()) {
			MatterEmc.register();
		}
		// Ebenso fuer die Materie-Bumerangs (gibt es nur mit Reforged), siehe compat/BoomerangEmc.
		MatterBoomerangs.registerEmc();
	}

	public void postinit(FMLPostInitializationEvent event) {
		// Jedes Lebensmittel in IC2-Konservendosen - erst jetzt, wenn alle Mods
		// ihre Items angelegt haben.
		FoodCanning.register();

		// Water Skin zaehlt jedes Getraenk ein zweites Mal - siehe WaterSkinCompat.
		// Erst jetzt, denn Water Skin meldet seinen Handler in init an.
		WaterSkinCompat.disableDrinkHandler();

		// Die chemischen Elemente, die das Modpack nicht hat. Erst jetzt: milifi
		// laedt nach allen anderen Mods, die ihre Elemente damit schon eingetragen haben.
		ElementSetup.postInit(Loader.instance().getConfigDir());
	}
}