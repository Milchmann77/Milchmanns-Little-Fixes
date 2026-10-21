package net.milchmann77.milifi.core;

import java.util.Map;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

/**
 * Der Teil von Milifi, der schon vor Minecraft geladen wird. Er meldet nur die
 * Transformer an - die eigentliche Mod findet Forge wie gehabt in derselben
 * Jar (FMLCorePluginContainsFMLMod im Manifest):
 *
 *   ItemIdTransformer      Items mit Nummern ueber 32767 im LAN
 *   EnergyUnitTransformer  1 EU = 1 MJ = 1 RF auch in Mods, die das fest anders rechnen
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
                "net.milchmann77.milifi.core.EnergyUnitTransformer"};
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
