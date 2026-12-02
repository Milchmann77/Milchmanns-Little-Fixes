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
                "net.milchmann77.milifi.core.EndTransformer"};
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
