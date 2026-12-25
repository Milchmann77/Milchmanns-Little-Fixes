package net.milchmann77.milifi.core;

import java.util.Map;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

/**
 * Der Teil von Milifi, der schon vor Minecraft geladen wird. Er meldet nur die
 * Transformer an - die eigentliche Mod findet Forge wie gehabt in derselben
 * Jar (FMLCorePluginContainsFMLMod im Manifest):
 *
 *   ItemIdTransformer      Items mit Nummern ueber 32767 im LAN (PacketBuffer, NettyPacketEncoder)
 *   CofhItemIdTransformer  dasselbe in den Paketen von CoFH Core (Thermal-Leitungen)
 *   ForeignItemIdTransformer  ... und bei CodeChickenLib, Galacticraft, Extra Utilities 2, bdlib
 *   EnergyUnitTransformer  1 EU = 1 MJ = 1 RF auch in Mods, die das fest anders rechnen
 *   Ic2Transformer         IC2-Erze nur in Stein, Reaktor-Energie zwischen EU und FE geteilt,
 *                          Kabel ohne Verluste
 *   GalacticraftTransformer  Gasverfluessiger: Gase der Atmosphaere waehlen, Energie ohne Grenze
 *   ThirstQuencherTransformer  Durstloescher von Tough Expansion: kein Verdoppeln, nur gereinigtes Wasser
 *   AnvilXpTransformer     Amboss kostet Erfahrungspunkte statt Level
 *   EnchanterTransformer   Arcane Ensorcellator: zwei Buecher -> naechste Stufe, Erfahrung waehrend der Arbeit
 *   SplashTransformer      Ladezeit-Balken im Ladebildschirm von Forge (client/SplashLoadTime)
 *   FallDamageTransformer  Faelle auf Leitern und im Wasser je Bewegung zuruecksetzen (util/FallReset)
 *   OreGuardTransformer    Erze nur aus milifis Erzliste: Haken in World.setBlockState,
 *                          GameRegistry.generateWorld und Chunk.populate (util/OreGuard),
 *                          Bauwerke (MapGenStructure.generateStructure) duerfen Erze setzen
 *   QuarryPlusTransformer  Chunk Destroyer von QuarryPlus baut auch Stein, Erde ... ab (compat/QuarryPlusDig)
 *   ElectrolyzerTransformer  IC2-Elektrolyseur ohne Tanks: Puffer, Ein- und Ausgabe an allen Seiten
 *                          (compat/ic2/ElectrolyzerBuffers, Tooltip compat/ic2/ElectrolyzerGui)
 *   EnderIOAlloyTransformer  Alloy Smelter von EnderIO: beim Desh bleibt der Behaelter des
 *                          Wasserstoffs, nur 1000 mB gehen heraus (compat/eio/DeshAlloy)
 *   CraftingManagerTransformer  Rezeptwahl: passen mehrere Rezepte, gilt das, das der Spieler
 *                          gewaehlt hat (crafting/RecipeChoice)
 *   EndTransformer         Ende mit den Ringen von 1.14 bis 26.2 (util/EndRings), mit Cubic Chunks
 *                          als Planet mit Ringen (compat/cubic/EndPlanetGenerator), der Drachenkampf
 *                          oben auf dem Planeten (util/EndShift)
 *   DankNullTransformer    /dank/null: veraltete Pakete fuer Plaetze im Fenster (PacketUpdateSlot)
 *                          lassen den Client nicht mehr abstuerzen (compat/DankNullSlots)
 *   FarPlaneTransformer    FarPlane 2: eigene RenderGlobals anderer Mods (Portale von iChunUtil)
 *                          bleiben ohne FP2 - kein Absturz beim Schliessen der Welt
 *   IngredientTransformer  Rezepte: Zutaten bauen ihre Liste fuer das Rezeptbuch nur in einem
 *                          Thread zugleich - kein ArrayIndexOutOfBoundsException beim Craften
 *   SpawnQueueTransformer  Client: wartende Entities kommen alle an die Reihe, eine, die nie
 *                          spawnen kann, macht keine Mobs mehr unsichtbar (client/SpawnQueue)
 *   SparkDependencyTransformer  LoliASM verlangt spark genau in Version 1.5.2 - sind seine
 *                          eigenen spark-Messungen aus, gilt jede Version (core/SparkDependency)
 *   GulliverTransformer    Gulliver Reborn: Suche nach Zerquetschten nur beim Server, wenn etwas
 *                          passieren kann, und alle paar Ticks (compat/GulliverCrush)
 *   FarPlaneCloseTransformer  FarPlane 2: kein Absturz mehr beim Abmelden, das Herunterfahren bricht
 *                          nicht mehr ab - Welten gespeichert, Datenbanken zu, Welt loeschbar
 *                          (compat/FarPlaneClose)
 *   TanDrinkTransformer    Tough As Nails: Getraenke aus drink_stats.json zaehlen auch mit vollem
 *                          Durstbalken - in die Hydration (compat/TanDrinks)
 *   BetterPortalsTransformer  BetterPortals unter Mixin 0.8: @At("NEW") ohne Ziel bekommt sein Ziel,
 *                          setNeedSort() von Cubic Chunks faellt weg - kein Absturz beim Start;
 *                          eine Ansicht ohne Kamera nimmt ihren Spieler (compat/BetterPortalsCamera)
 *   TektopiaLicenseTransformer  TekTopia sucht seine Lizenzdatei nur einmal je Welt - keine Flut von
 *                          "Missing or invalid TekTopia licence file" mit BetterPortals (compat/TektopiaLicense)
 *   ImmersiveRailroadingTransformer  Zuege von Immersive Railroading fahren in einem Stueck durch
 *                          BetterPortals-Portale: Gleissuche durchs Portal, eine Welt rechnet den ganzen
 *                          Zug (compat/ir/PortalTrains)
 *   InspirationsTransformer  Inspirations haengt seinen Portalfarben-Lauscher nur noch an Client-
 *                          Welten - kein Serverabsturz mit BetterPortals (compat/InspirationsPortalColor)
 *   BetterPortalsTransactionTransformer  Eine Portal-Transaktion von BetterPortals ohne Ende haelt
 *                          das Spiel nicht mehr fuer immer an: Abbruch nach 5 s, Keep-Alives gehen
 *                          durch (compat/BetterPortalsTransaction)
 *   UmcWorldTransformer    Universal Mod Core: ein Spieler, der in der Entity-Liste einer Welt fehlt,
 *                          wird nachgetragen - kein Absturz in MinecraftClient.getPlayer, wenn
 *                          BetterPortals den Spieler zwischen den Welten tauscht (compat/UmcEntities)
 *   IrElectricTransformer  Immersive Railroading: Loks mit Stromabnehmer fahren elektrisch statt mit
 *                          Diesel - Fahrdraht mit Unterwerk oder Akku (compat/ir/ElectricTrains)
 *   IrDerailTransformer    Immersive Railroading: Entgleisungen - zu schnell im Bogen wird der Wagen
 *                          zum Wrack neben dem Gleis (compat/ir/DerailTrains)
 *   WaystoneXpTransformer  Waystones: Teleportieren kostet Erfahrungspunkte statt Level, wie der
 *                          Amboss (compat/waystones/WaystoneXp)
 *   JourneyMapDistanceTransformer  JourneyMap: weite Entfernungen der Wegpunkte in Kilometern
 *                          (client/JourneyMapDistance)
 *   FluidloggedTransformer  Fluidlogged API: Fluessigkeitsbloecke geben beim Leeren eine Kopie ihres
 *                          Inhalts heraus statt ihres eigenen FluidStacks - sonst loeschte die Pumpe
 *                          von QuarryPlus z. B. Oel (compat/FluidloggedDrain)
 *   QuarryPlusPumpTransformer  Pumpe von QuarryPlus: leere Eintraege (0 mB) fallen beim Laden aus
 *                          dem Speicher und halten nichts mehr auf, Abgepumptes als eigene Kopie
 *                          (compat/QuarryPlusPump)
 *   CubeBillingTransformer  Eigene Dimensionen kosten: Cubic Chunks bekommt in Dimensionen aus
 *                          Mystcraft und RFTools Dimensions einen Generator, der jeden neuen Wuerfel
 *                          erst abrechnet (compat/cubic/BilledCubeGenerator); Mystcraft merkt sich, wer
 *                          ein Zeitalter anlegt (compat/cubic/DimensionOwners); Mystcraft-Links, neue
 *                          Descriptive Books und RFTools-Teleporter pruefen vorher, ob die Ankunft
 *                          bezahlt werden kann (compat/cubic/DimensionEntry)
 *   RftoolsPowerTransformer  RFTools Dimensions im RF-Betrieb eigener Dimensionen: kein Unterhalt,
 *                          keine Folgen wenig Energie, Speicher ohne Obergrenze, Spawn-Plattform
 *                          kostenlos (compat/cubic/RftoolsEnergy)
 *   AnvilBooksTransformer  Amboss (Minecraft und Anvil Patch): verzauberte Buecher gehen auf jedes
 *                          Item, das sich nicht stapelt - nur die Art des Items zaehlt nicht mehr
 *                          (util/AnvilBooks)
 *   ProjectEOreIdsTransformer  ProjectE fragt das OreDict nicht mehr nach leeren Stapeln - kein
 *                          Absturz beim Rechtsklick mit einer Materie-Axt (compat/ProjectEOreIds)
 *   BetterPortalsTilesTransformer  BetterPortals sucht Portal-TileEntities (Mekanism-Teleporter) nur
 *                          noch neu, wenn sich die geladenen TileEntities aendern oder ein Tick
 *                          beginnt - nicht bei jeder Kollisionspruefung (compat/BetterPortalsTiles)
 *   FluidloggedCacheTransformer  Fluidlogged API: Fluessigkeiten an Wesen ohne einen neuen
 *                          ChunkCache je Wesen und Tick - eine billige Ansicht der Welt
 *                          (compat/FluidloggedView)
 *   MystcraftCubicTransformer  Mystcraft in Cubic-Chunks-Welten: das Blocklicht der frischen
 *                          Spalte wird dort nicht mehr gesetzt - sonst erzeugte jeder Aufruf die
 *                          Spalte neu, bis zum StackOverflowError; keine Vermessung von 400 Chunks
 *                          fuer die Instabilitaet (endete dort nie, das Spiel fror ein)
 *                          (compat/MystcraftCubic)
 *   DifficultyGuardTransformer  Einzelspieler: der eingebaute Server uebernimmt keinen fehlenden
 *                          Schwierigkeitsgrad von der Welt des Clients mehr (sonst null fuer alle
 *                          Welten, Mo'Creatures stuerzte ab) (compat/DifficultyGuard)
 *   CentrifugeTransformer  Zentrifugalseparator von Thermal Expansion: zwei Ausgaben und ein Tank mehr,
 *                          beide Tanks 32.000 mB - fuer Mineralien, die in ihre Elemente zerfallen
 *                          (compat/te/CentrifugeExtras, compat/te/CentrifugeMinerals)
 *   CompressorMineralsTransformer  Kompressoren von Galacticraft (Kompressor, Elektrischer und
 *                          Fortgeschrittener): Mineralien aus ihren Elementen - Gase aus jedem Behaelter,
 *                          der Behaelter bleibt, eine Vorlage im Raster waehlt die Form
 *                          (compat/gc/MineralCompression)
 *   PassiveLossTransformer  Kein passiver Energieverlust: Galacticrafts Maschinen ziehen im Leerlauf nichts
 *                          (compat/gc/GcStandby), Railcrafts Ladungsnetze und EnderIOs einfache Maschinen
 *                          verlieren nichts (energy/PassiveLoss)
 *   IrCabTransformer       Immersive Railroading: Fuehrerstand der Elektroloks statt Dieseltank, echter
 *                          Kilometerstand fuer alle Fahrzeuge, auch im Item (compat/ir/TrainCab,
 *                          compat/ir/Odometer)
 *   IrGovernorTransformer  Immersive Railroading: Zuege fahren nie schneller als ihre langsamste Lok, sie
 *                          bremsen selbst (compat/ir/SpeedGovernor)
 *   TopVehicleTransformer  TheOneProbe zeigt nicht das Fahrzeug, in dem man sitzt (client/TopVehicles)
 *   VillageWaystoneTransformer  Jedes neue Dorf bekommt seinen Wegstein von Waystones - Waystones wuerfelt ihn
 *                          sonst nur als eines von vielen Bauteilen aus (compat/waystones/VillageWaystones)
 *   TipsLayoutTransformer  Tips: der Tipp auf den Ladebildschirmen steht unten buendig, lange wachsen nach oben
 *                          statt unten aus dem Bild zu laufen (client/TipsLayout)
 *   IvRecipesTransformer   Immersive Vehicles: an den Werkbaenken gelten milifis Rezepte - viele verschiedene Teile
 *                          aus vielen Mods; was noch keins hat, ist dort gesperrt (compat/iv/IvRecipes)
 *   TradeOMatTransformer   IC2s Tausch-O-Mat: nie mehr unendliches Lager; Handel mit Geld statt Ware gegen
 *                          Ware, mit Kasse (compat/ic2/TradeOMat); ein Besitzer ohne UUID am fremden Safe
 *                          stuerzt nicht mehr ab (compat/ic2/PersonalAccess)
 *   FarPlaneTrackingTransformer  FarPlane 2: der Tracker meldet neue Kacheln unter seiner Sperre an - kein
 *                          Serverabsturz "non-existent tracking entry", wenn man schnell fliegt
 *                          (compat/FarPlaneTracking)
 *   TeleportMoveTransformer  Teleport im pausierten Einzelspieler (Wegstein-Menue): das Ziel gilt sofort als letzte
 *                          gute Position; Schritte ueber 64 Bloecke ohne Kollisionspruefung auf dem ganzen Weg -
 *                          sonst stand der Server nach weiten Spruengen still, TPS 0 (util/TeleportMoveGuard)
 *   GoldToolsTransformer   Gold zwischen Eisen und Diamant: Schaden, Angriffstempo und Ruestung von Gold-Items
 *                          kommen gemittelt aus ihren Eisen- und Diamant-Gegenstuecken heraus (util/GoldTools)
 *   SvgTextureTransformer  Texturen als SVG: liegt neben einer angefragten .png eine .svg im selben oder einem
 *                          hoeheren Ressourcenpaket, zeichnet milifi die SVG (client/SvgTextures)
 *   MekanismVoiceTransformer  Mekanisms Walkie-Talkie: Sprechtaste gilt, solange sie gedrueckt ist, Ton in 20-ms-
 *                          Stuecken, Wiedergabe nur ganzer Abtastwerte, LAN-Gaeste folgen dem Server
 *                          (compat/MekanismVoice)
 *   WorldLoadTransformer   Ladebalken auf dem Erd-Bildschirm, waehrend eine Welt erzeugt oder geladen wird
 *                          (client/WorldLoadBar); Cubic Chunks meldet dafuer jeden Wuerfel des Startgebiets
 *   SvgVectorTransformer   Texturen, die als SVG vorliegen, zeichnet die Grafikkarte auf Bloecken und Items aus ihren
 *                          Formen statt aus Pixeln (client/SvgVectors)
 *   PlaceNameTransformer   OpenStreetCraft: Ortsnamen ohne Fragezeichen, dafuer aus einer anderen Sprache
 *   LittleFramesTransformer  Bilderrahmen von LittleFrames zeigen auch SVG-Dateien und Bilder, die als Base64 oder
 *                          Text in der Adresse stecken (client/FramePictures, util/FrameAddress)
 *   PlotSizeTransformer    ForgeEssentials: Grundstuecke ab 2,1 km3 kosten ihren richtigen Preis - FE rechnet die
 *                          Groesse mit int, sie lief ueber, und riesige Grundstuecke waren umsonst (compat/PlotSize)
 *
 * SortingIndex ueber 1000: Erst danach tragen Minecrafts Methoden ihre
 * SRG-Namen (func_...), nach denen der ItemIdTransformer sucht.
 *
 * In der Entwicklungsumgebung laedt Forge das nur mit
 * -Dfml.coreMods.load=net.milchmann77.milifi.core.MilifiLoadingPlugin
 * (steht in build.gradle bei runs).
 */
@IFMLLoadingPlugin.Name("Milifi Core")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions({"net.milchmann77.milifi.core."})
public class MilifiLoadingPlugin implements IFMLLoadingPlugin {

    @Override
    public String[] getASMTransformerClass() {
        return new String[] {"net.milchmann77.milifi.core.ItemIdTransformer",
                "net.milchmann77.milifi.core.CofhItemIdTransformer",
                "net.milchmann77.milifi.core.ForeignItemIdTransformer",
				"net.milchmann77.milifi.core.BiomeCacheTransformer",
                "net.milchmann77.milifi.core.EnergyUnitTransformer",
                "net.milchmann77.milifi.core.Ic2Transformer",
                "net.milchmann77.milifi.core.GalacticraftTransformer",
				"net.milchmann77.milifi.core.TanConfigTransformer",
                "net.milchmann77.milifi.core.ThirstQuencherTransformer",
                "net.milchmann77.milifi.core.AnvilXpTransformer",
                "net.milchmann77.milifi.core.EnchanterTransformer",
                "net.milchmann77.milifi.core.ReachTransformer",
				"net.milchmann77.milifi.core.ForgeEventBusTransformer",
				"net.milchmann77.milifi.core.MatterOverdriveTransformer",
                "net.milchmann77.milifi.core.SplashTransformer",
                "net.milchmann77.milifi.core.FallDamageTransformer",
                "net.milchmann77.milifi.core.OreGuardTransformer",
                "net.milchmann77.milifi.core.QuarryPlusTransformer",
                "net.milchmann77.milifi.core.ElectrolyzerTransformer",
                "net.milchmann77.milifi.core.EnderIOAlloyTransformer",
                "net.milchmann77.milifi.core.CraftingManagerTransformer",
                "net.milchmann77.milifi.core.EndTransformer",
                "net.milchmann77.milifi.core.DankNullTransformer",
                "net.milchmann77.milifi.core.FarPlaneTransformer",
                "net.milchmann77.milifi.core.IngredientTransformer",
                "net.milchmann77.milifi.core.SpawnQueueTransformer",
                "net.milchmann77.milifi.core.SparkDependencyTransformer",
                "net.milchmann77.milifi.core.GulliverTransformer",
                "net.milchmann77.milifi.core.FarPlaneCloseTransformer",
                "net.milchmann77.milifi.core.TanDrinkTransformer",
                "net.milchmann77.milifi.core.BetterPortalsTransformer",
                "net.milchmann77.milifi.core.TektopiaLicenseTransformer",
                "net.milchmann77.milifi.core.ImmersiveRailroadingTransformer",
                "net.milchmann77.milifi.core.InspirationsTransformer",
                "net.milchmann77.milifi.core.BetterPortalsTransactionTransformer",
                "net.milchmann77.milifi.core.UmcWorldTransformer",
                "net.milchmann77.milifi.core.IrElectricTransformer",
                "net.milchmann77.milifi.core.IrDerailTransformer",
                "net.milchmann77.milifi.core.WaystoneXpTransformer",
                "net.milchmann77.milifi.core.JourneyMapDistanceTransformer",
                "net.milchmann77.milifi.core.FluidloggedTransformer",
                "net.milchmann77.milifi.core.QuarryPlusPumpTransformer",
                "net.milchmann77.milifi.core.CubeBillingTransformer",
                "net.milchmann77.milifi.core.BetterPortalsTilesTransformer",
                "net.milchmann77.milifi.core.FluidloggedCacheTransformer",
                "net.milchmann77.milifi.core.MystcraftCubicTransformer",
                "net.milchmann77.milifi.core.DifficultyGuardTransformer",
                "net.milchmann77.milifi.core.RftoolsPowerTransformer",
                "net.milchmann77.milifi.core.AnvilBooksTransformer",
                "net.milchmann77.milifi.core.ProjectEOreIdsTransformer",
                "net.milchmann77.milifi.core.CentrifugeTransformer",
                "net.milchmann77.milifi.core.CompressorMineralsTransformer",
                "net.milchmann77.milifi.core.PassiveLossTransformer",
                "net.milchmann77.milifi.core.IrCabTransformer",
                "net.milchmann77.milifi.core.IrGovernorTransformer",
                "net.milchmann77.milifi.core.TopVehicleTransformer",
                "net.milchmann77.milifi.core.VillageWaystoneTransformer",
                "net.milchmann77.milifi.core.TipsLayoutTransformer",
                "net.milchmann77.milifi.core.IvRecipesTransformer",
                "net.milchmann77.milifi.core.TradeOMatTransformer",
                "net.milchmann77.milifi.core.FarPlaneTrackingTransformer",
                "net.milchmann77.milifi.core.TeleportMoveTransformer",
                "net.milchmann77.milifi.core.GoldToolsTransformer",
                "net.milchmann77.milifi.core.SvgTextureTransformer",
                "net.milchmann77.milifi.core.MekanismVoiceTransformer",
                "net.milchmann77.milifi.core.WorldLoadTransformer",
                "net.milchmann77.milifi.core.SvgVectorTransformer",
                "net.milchmann77.milifi.core.PlaceNameTransformer",
                "net.milchmann77.milifi.core.LittleFramesTransformer",
                "net.milchmann77.milifi.core.PlotSizeTransformer"};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
