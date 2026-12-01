package net.milchmann77.milifi.proxy;

import net.milchmann77.milifi.Milchmann77ClientEventHandler;
import net.milchmann77.milifi.client.BiomeMusic;
import net.milchmann77.milifi.client.ClockOverlay;
import net.milchmann77.milifi.client.ElementClient;
import net.milchmann77.milifi.client.ElementTooltips;
import net.milchmann77.milifi.client.EnderCooldownHud;
import net.milchmann77.milifi.client.GeigerClient;
import net.milchmann77.milifi.client.Ic2SoundPack;
import net.milchmann77.milifi.client.MatterBlockColors;
import net.milchmann77.milifi.client.MatterToolColors;
import net.milchmann77.milifi.client.MusicPack;
import net.milchmann77.milifi.client.NeedsOverlay;
import net.milchmann77.milifi.client.NeedsSounds;
import net.milchmann77.milifi.client.RenderPoop;
import net.milchmann77.milifi.client.RenderSeat;
import net.milchmann77.milifi.client.ToughExpansionTooltips;
import net.milchmann77.milifi.client.WaterWandHud;
import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.entity.EntitySeat;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.init.MilifiMatterBlocks;
import net.milchmann77.milifi.init.MilifiMatterTools;
import net.milchmann77.milifi.init.MilifiModels;
import net.milchmann77.milifi.needs.ClientNeeds;
import net.milchmann77.milifi.util.CryptoPriceService;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

public class ClientProxy extends CommonProxy {

	public void preinit(FMLPreInitializationEvent event) {
		super.preinit(event);
		MinecraftForge.EVENT_BUS.register(MilifiModels.class);
		MinecraftForge.EVENT_BUS.register(ElementClient.class);
		RenderingRegistry.registerEntityRenderingHandler(EntityPoop.class, RenderPoop.FACTORY);
		RenderingRegistry.registerEntityRenderingHandler(EntitySeat.class, RenderSeat.FACTORY);
		// Blei- und Wolframtruhe mit Minecrafts Truhenmodell und Deckel.
		net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(
				net.milchmann77.milifi.chest.TileEntityShieldedChest.class, new net.milchmann77.milifi.client.RenderShieldedChest());
		// Die Knackser des Geigerzaehlers aus IC2 - muss vor dem ersten Laden der Ressourcen haengen.
		if (MilifiItems.hasGeigerCounter()) {
			Ic2SoundPack.install();
		}
		// Eigene Musikstuecke aus dem Netz statt aus der Jar - eingehaengt vor dem ersten
		// Laden der Ressourcen, heruntergeladen im Hintergrund (client/MusicPack).
		MusicPack.start();
		// Die WebMap von JourneyMap weiter herauszoomen - vor deren Start in postInit (client/JourneyMapWebZoom).
		if (Loader.isModLoaded("journeymap")) {
			net.milchmann77.milifi.client.JourneyMapWebZoom.prepare();
		}
	}

	public void init(FMLInitializationEvent event) {
		MinecraftForge.EVENT_BUS.register(new Milchmann77ClientEventHandler());
		MinecraftForge.EVENT_BUS.register(new ClockOverlay());
		MinecraftForge.EVENT_BUS.register(new NeedsOverlay());

		// Geraeusche beim Pinkeln und Kacken - bei einem selbst und bei allen in der Naehe.
		NeedsSounds needsSounds = new NeedsSounds();
		MinecraftForge.EVENT_BUS.register(needsSounds);
		ClientNeeds.setSoundListener(needsSounds);

		// Musik, die zum Biom passt - nur auf dem Client, jeder hoert seine eigene.
		MinecraftForge.EVENT_BUS.register(new BiomeMusic());
		// Die Stuecke duerfen auch MP3 oder WAV sein: als .ogg angemeldet, am Inhalt erkannt (client/MusicCodec).
		net.milchmann77.milifi.client.MusicCodec.install();

		// Passen mehrere Rezepte auf dieselben Zutaten: Knopf unter dem Ergebnisfeld (client/RecipeChoiceButton).
		MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.client.RecipeChoiceButton());

		// Die chemischen Elemente in ihrer Farbe, ihr Symbol im Tooltip.
		ElementClient.registerColors();
		MinecraftForge.EVENT_BUS.register(new ElementTooltips());

		// Materie-Werkzeuge und -Ruestungen in den Farben ihrer Stufe.
		Minecraft.getMinecraft().getItemColors().registerItemColorHandler(
				new MatterToolColors(), MilifiMatterTools.array());

		// Die Materiebloecke ebenso, als Block und als Gegenstand.
		if (!MilifiMatterBlocks.all().isEmpty()) {
			MatterBlockColors matterBlockColors = new MatterBlockColors();
			Minecraft.getMinecraft().getBlockColors().registerBlockColorHandler(
					matterBlockColors, MilifiMatterBlocks.array());
			Minecraft.getMinecraft().getItemColors().registerItemColorHandler(
					matterBlockColors, MilifiMatterBlocks.array());
		}

		// Restliche Abklingzeit der Ender-Werkzeuge in Sekunden - in der Hotbar und im Tooltip.
		MinecraftForge.EVENT_BUS.register(new EnderCooldownHud());

		// Wie viele Eimer der Wasserstab gespeichert hat - ueber der Hotbar.
		MinecraftForge.EVENT_BUS.register(new WaterWandHud());

		// Ausgeworfenes (rot) und aufgesammeltes Geld (gruen) ueber der XP-Leiste - client/WalletHud.
		if (MilifiItems.hasWallet()) {
			MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.client.WalletHud());
		}

		// Ladezeit bis zum Hauptmenue messen - fuer den Balken im Ladebildschirm (client/SplashLoadTime).
		MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.client.SplashLoadTime.MenuListener());

		// Eine als Bauble getragene Karte klein im Bild (client/WornMapHud).
		if (Loader.isModLoaded("baubles")) {
			MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.client.WornMapHud());
		}

		// Der Geigerzaehler: Nadel zum naechsten radioaktiven Erz, Knacken je nach Abstand.
		if (MilifiItems.hasGeigerCounter()) {
			MilifiItems.geigerCounter.addPropertyOverride(new ResourceLocation("milifi", "angle"), GeigerClient.NEEDLE);
			MinecraftForge.EVENT_BUS.register(GeigerClient.get());
		}

		// Gesamtenergie auch bei den Brennstaeben von IC2 - siehe compat/ic2/Ic2RodTooltip.
		if (Loader.isModLoaded("ic2")) {
			MinecraftForge.EVENT_BUS.register(new net.milchmann77.milifi.compat.ic2.Ic2RodTooltip());
		}

		// Tough Expansion setzt zwei Tooltip-Zeilen fest auf Englisch zusammen.
		if (Loader.isModLoaded("tanaddons")) {
			MinecraftForge.EVENT_BUS.register(new ToughExpansionTooltips());
		}

		// Kursabfrage nur clientseitig: die Preise stehen ausschliesslich im
		// Tooltip, auf einem Dedicated Server sieht sie niemand.
		CryptoPriceService.start();

		super.init(event);
	}

	public void postinit(FMLPostInitializationEvent event) {
		// TODO Auto-generated method stub
		super.postinit(event);
	}
}
