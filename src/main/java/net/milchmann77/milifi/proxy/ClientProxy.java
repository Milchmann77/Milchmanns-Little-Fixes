package net.milchmann77.milifi.proxy;

import net.milchmann77.milifi.Milchmann77ClientEventHandler;
import net.milchmann77.milifi.client.BiomeMusic;
import net.milchmann77.milifi.client.ClockOverlay;
import net.milchmann77.milifi.client.ElementClient;
import net.milchmann77.milifi.client.ElementTooltips;
import net.milchmann77.milifi.client.MatterToolColors;
import net.milchmann77.milifi.client.NeedsOverlay;
import net.milchmann77.milifi.client.NeedsSounds;
import net.milchmann77.milifi.client.RenderPoop;
import net.milchmann77.milifi.client.RenderSeat;
import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.entity.EntitySeat;
import net.milchmann77.milifi.init.MilifiMatterTools;
import net.milchmann77.milifi.init.MilifiModels;
import net.milchmann77.milifi.needs.ClientNeeds;
import net.milchmann77.milifi.util.CryptoPriceService;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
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

		// Die chemischen Elemente in ihrer Farbe, ihr Symbol im Tooltip.
		ElementClient.registerColors();
		MinecraftForge.EVENT_BUS.register(new ElementTooltips());

		// Materie-Werkzeuge und -Ruestungen in den Farben ihrer Stufe.
		Minecraft.getMinecraft().getItemColors().registerItemColorHandler(
				new MatterToolColors(), MilifiMatterTools.array());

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
