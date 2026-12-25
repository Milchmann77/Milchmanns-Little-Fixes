package net.milchmann77.milifi;

import net.milchmann77.milifi.proxy.CommonProxy;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item.ToolMaterial;
import net.minecraft.item.ItemArmor.ArmorMaterial;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import static net.milchmann77.milifi.Milchmann77Constants.*;

// after:* - milifi laedt nach allen anderen Mods. So haben die ihre Elemente
// schon ins OreDict eingetragen, wenn milifi nachsieht, welche fehlen (ElementSetup).
// guiFactory - das eigene Einstellungsmenue mit Kategorien und Suche (client/config).
@Mod(modid = MODID, version = VERSION, acceptedMinecraftVersions = ACCEPTED_MINECRAFT_VERSIONS, dependencies = "after:*",
		guiFactory = "net.milchmann77.milifi.client.config.MilifiGuiFactory")
public class Milifi
{	
	// Eimer fuer Gase und Fluessigkeiten der Elemente - der Forge-Eimer muss frueh eingeschaltet sein.
	// Standardwerte der Config merken, bevor Forge die Datei in die Felder liest (Einstellungsmenue).
	static {
		net.milchmann77.milifi.config.ConfigDefaults.capture();
		FluidRegistry.enableUniversalBucket();
		erzlisteBeimErstenStart();
	}

	/** Die mitgelieferte Erzliste (element/OreBalance), so wie sie ist. */
	private static final String ERZLISTE = "/assets/milifi/defaults/" + net.milchmann77.milifi.element.OreBalance.LIST;

	/**
	 * Erster Start von milifi in dieser Instanz: Die Config-Datei fehlt noch, Forge legt
	 * sie erst nach dem Laden dieser Klasse an. Dann kopiert milifi die mitgelieferte
	 * Erzliste unveraendert nach config/milifi-erze.csv. Bei spaeteren Starts nicht mehr:
	 * Wer die Datei loescht, will keine Erzverteilung.
	 */
	private static void erzlisteBeimErstenStart() {
		org.apache.logging.log4j.Logger log = org.apache.logging.log4j.LogManager.getLogger(MODID);
		try {
			java.io.File config = net.minecraftforge.fml.common.Loader.instance().getConfigDir();
			java.io.File liste = new java.io.File(config, net.milchmann77.milifi.element.OreBalance.LIST);
			if (new java.io.File(config, "milchmannslittlefixes.cfg").exists() || liste.exists()) {
				return;
			}
			java.io.InputStream daten = Milifi.class.getResourceAsStream(ERZLISTE);
			if (daten == null) {
				log.warn("Erze: die mitgelieferte {} fehlt in milifi.", liste.getName());
				return;
			}
			try {
				java.nio.file.Files.copy(daten, liste.toPath());
			} finally {
				daten.close();
			}
			log.info("Erze: erster Start von milifi - {} mit der mitgelieferten Erzliste angelegt.", liste.getName());
		} catch (java.io.IOException | RuntimeException e) {
			log.warn("Erze: die mitgelieferte Erzliste liess sich nicht anlegen.", e);
		}
	}

	/**
	 * FarPlaneTwo sammelt seine Generatoren schon in seinem preInit, also vor dem von milifi (after:*). Darum meldet
	 * milifi sich schon hier an, beim Erzeugen der Mods: die Fernsicht auf Planet und Ringe des Endes
	 * (compat/cubic/EndFarRegistration, mit Cubic Chunks) und den Schutz davor, dass die Fernsicht Wuerfel erzeugt
	 * (compat/FarPlaneNoGeneration). Wie bei CC steht die Abfrage hier, damit die Klassen ohne die Mods gar nicht erst
	 * geladen werden.
	 */
	public Milifi() {
		if (net.minecraftforge.fml.common.Loader.isModLoaded("fp2")) {
			net.milchmann77.milifi.compat.FarPlaneNoGeneration.register();
			if (net.minecraftforge.fml.common.Loader.isModLoaded("cubicchunks")) {
				net.milchmann77.milifi.compat.cubic.EndFarRegistration.register();
			}
		}
	}

	@SidedProxy(serverSide = "net.milchmann77.milifi.proxy.CommonProxy", clientSide = "net.milchmann77.milifi.proxy.ClientProxy")
	private static CommonProxy common_proxy;
	//private static ClientProxy client_proxy;
	
	@SideOnly(Side.CLIENT)
	public static String localize(String text)
	{
		return I18n.format(text, new Object[0]);
	}
	
    /*
     * Werkstoffe der Werkzeuge und Ruestungen - bewusst fest im Code.
     *
     * Frueher standen die Zahlen in der Config, kamen dort aber nie an: diese
     * Felder werden beim Laden der Klasse gefuellt, und das geschieht, bevor
     * Forge die Config-Datei einliest.
     *
     * Werkzeug: Abbaustufe, Haltbarkeit (0 = unzerstoerbar), Effizienz, Schaden, Verzauberbarkeit
     * Ruestung: Haltbarkeitsfaktor, Schutz {Schuhe, Hose, Brust, Helm}, Verzauberbarkeit, Klang, Zaehigkeit
     */
    public static final float BEDROCK_EFFICIENCY = 6000.0F;   // auch fuer den Tooltip der Spitzhacke

    public static final ToolMaterial bedrockToolMaterial = EnumHelper.addToolMaterial("bedrock", 4, 16384, BEDROCK_EFFICIENCY, 20.0F, 3);
    public static final ToolMaterial flintToolMaterial = EnumHelper.addToolMaterial("flint", 1, 164, 5.0F, 1.25F, 6);
    public static final ToolMaterial enderToolMaterial = EnumHelper.addToolMaterial("ender", 2, 1024, 7.0F, 2.5F, 12);
    public static final ToolMaterial iridiumToolMaterial = EnumHelper.addToolMaterial("iridium", 4, 0, 10.0F, 40.0F, 1);
    public static final ToolMaterial plasticToolMaterial = EnumHelper.addToolMaterial("hdpe", 0, 400, 2.0F, 0.5F, 6);

    public static final ArmorMaterial woodArmorMaterial = EnumHelper.addArmorMaterial("wood", Milchmann77Constants.MODID + ":wood", 3, new int[]{1, 2, 3, 1}, 17, SoundEvents.BLOCK_WOOD_PLACE, 0.0F);
    public static final ArmorMaterial stoneArmorMaterial = EnumHelper.addArmorMaterial("stone", Milchmann77Constants.MODID + ":stone", 4, new int[]{1, 2, 3, 1}, 19, SoundEvents.BLOCK_STONE_PLACE, 0.0F);
    public static final ArmorMaterial bedrockArmorMaterial = EnumHelper.addArmorMaterial("bedrock", Milchmann77Constants.MODID + ":bedrock", 16384, new int[]{6, 12, 16, 6}, 5, SoundEvents.BLOCK_STONE_PLACE, 1024.0F);
	
    @EventHandler
    public void preinit(FMLPreInitializationEvent event) {
    	common_proxy.preinit(event);
    	//client_proxy.preinit(event);
    	Milchmann77Sounds.register();
    	Milchmann77TileEntities.register();
    }
    
    @EventHandler
    public void init(FMLInitializationEvent event) {
      common_proxy.init(event);
      //client_proxy.init(event);
      Milchmann77ClientEventHandler handler = new Milchmann77ClientEventHandler();
      MinecraftForge.EVENT_BUS.register(handler);
      FMLCommonHandler.instance().bus().register(handler);

      // ComputerCraft ist optional. Die Abfrage steht hier und nicht in
      // CCIntegration, damit jene Klasse mit ihren CC-Importen gar nicht
      // erst geladen wird, wenn die Mod fehlt.
      if (net.minecraftforge.fml.common.Loader.isModLoaded("computercraft")
              || net.minecraftforge.fml.common.Loader.isModLoaded("cctweaked")) {
          net.milchmann77.milifi.compat.cc.CCIntegration.register();
      }

      // Immersive Railroading und BetterPortals: Zuege fahren in einem Stueck durch Portale
      // (compat/ir, core/ImmersiveRailroadingTransformer). Wie bei CC steht die Abfrage hier,
      // damit die IR-Klassen ohne die beiden Mods gar nicht erst geladen werden.
      if (net.minecraftforge.fml.common.Loader.isModLoaded("immersiverailroading")
              && net.minecraftforge.fml.common.Loader.isModLoaded("betterportals")) {
          net.milchmann77.milifi.compat.ir.PortalTrains.register();
      }

      // BetterPortals: Spielerwechsel beim Verarbeiten von Paketen loesen kein EntityJoinWorldEvent
      // mehr aus (compat/BetterPortalsSwap, core/BetterPortalsTransactionTransformer).
      if (net.minecraftforge.fml.common.Loader.isModLoaded("betterportals")) {
          MinecraftForge.EVENT_BUS.register(net.milchmann77.milifi.compat.BetterPortalsSwap.class);
      }

      Blocks.COMMAND_BLOCK.setHardness(Milchmann77ConfigHandler.hardnessCommandBlocks).setCreativeTab(CreativeTabs.REDSTONE);
      Blocks.REPEATING_COMMAND_BLOCK.setHardness(Milchmann77ConfigHandler.hardnessCommandBlocks).setCreativeTab(CreativeTabs.REDSTONE);
      Blocks.CHAIN_COMMAND_BLOCK.setHardness(Milchmann77ConfigHandler.hardnessCommandBlocks).setCreativeTab(CreativeTabs.REDSTONE);
    }
    
    @EventHandler
    public void postinit(FMLPostInitializationEvent event) {
    	common_proxy.postinit(event);
    	//client_proxy.postinit(event);
    }

    // Alle Items haben ihre Nummern: pruefen, ob Items ueber 32767 wirklich heil
    // uebers Netz gehen (util/ItemIdCheck, Zeile "Item-IDs: Selbsttest" im Log).
    // Dazu die Erzuebernahme fuer CoFH World (element/OreTakeover).
    @EventHandler
    public void loadComplete(net.minecraftforge.fml.common.event.FMLLoadCompleteEvent event) {
    	net.milchmann77.milifi.util.ItemIdCheck.loadComplete();
    	// nach CoFH World (milifi laedt als Letztes): fremde Erzeintraege aus den Dimensionen der Erzuebernahme nehmen
    	net.milchmann77.milifi.element.OreTakeover.loadComplete();
    }

    // Ladebalken beim Erzeugen und Laden einer Welt (client/WorldLoadBar): milifi kommt als letzte Mod an die Reihe,
    // danach laedt Minecraft die Welten.
    @EventHandler
    public void serverAboutToStart(net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent event) {
    	net.milchmann77.milifi.util.WorldLoadProgress.begin(event.getServer());
    }

    // Erst beim Serverstart, weil ToughAsNails seine drink_stats.json vorher
    // noch gar nicht geschrieben haben muss.
    @EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
    	net.milchmann77.milifi.needs.DrinkRegistry.reload();
    	net.milchmann77.milifi.needs.FoodRegistry.reload();
    	net.milchmann77.milifi.needs.ToiletRegistry.reload();
    	net.milchmann77.milifi.needs.WipeRegistry.reload();
    	event.registerServerCommand(new net.milchmann77.milifi.needs.CommandHarndrang());
    }

    // V10verlap: Grenzen aus den Hoehen von Cubic Chunks, Void-Schaden darunter (compat/V10verlapSync).
    // Erst jetzt, weil V10verlap seine Config beim Serverstart laedt und die Welten dann ihre Hoehe kennen.
    @EventHandler
    public void serverStarted(net.minecraftforge.fml.common.event.FMLServerStartedEvent event) {
    	net.milchmann77.milifi.compat.V10verlapSync.started();
    	net.milchmann77.milifi.util.WorldLoadProgress.end();
    }
}