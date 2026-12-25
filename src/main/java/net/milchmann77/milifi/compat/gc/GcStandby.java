package net.milchmann77.milifi.compat.gc;

import micdoodle8.mods.galacticraft.api.tile.IFuelDock;
import micdoodle8.mods.galacticraft.core.energy.tile.TileBaseElectricBlock;
import micdoodle8.mods.galacticraft.core.tile.TileEntityCargoLoader;
import micdoodle8.mods.galacticraft.core.tile.TileEntityCargoUnloader;
import micdoodle8.mods.galacticraft.planets.asteroids.tile.TileEntityShortRangeTelepad;
import micdoodle8.mods.galacticraft.planets.mars.tile.TileEntityLaunchController;
import micdoodle8.mods.galacticraft.planets.mars.tile.TileEntityTerraformer;
import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Kein passiver Energieverlust bei Galacticraft (energy/PassiveLoss fuer Railcraft und EnderIO). Jede elektrische
 * Maschine zieht in TileBaseElectricBlock.update je Tick ihre volle Leistung, solange shouldUseEnergy() sagt, dass sie
 * arbeitet - sonst ruft sie slowDischarge() (in Galacticraft 4.0.6 0 gJ, bei Addons auch leer). Ein paar Maschinen
 * sagen das aber, sobald sie eingeschaltet sind, auch wenn sie nichts zu tun haben, und leeren so ihren Speicher im
 * Leerlauf:
 * <pre>
 *   Frachtlader           nur, wenn eine Rakete da ist und er etwas hineinladen kann
 *   Frachtentlader        nur, wenn eine Rakete da ist und sie etwas geladen hat
 *   Kurzstrecken-Telepad  nur, waehrend es teleportiert (das Teleportieren selbst kostet weiter seine 2500 gJ)
 *   Startkontrolle        nur, wenn auf ihrem Landefeld eine Rakete steht
 *   Terraformer           nur, waehrend seine Blase waechst oder es etwas zu begruenen oder zu bepflanzen gibt
 *   Warp-Pad (More Planets)  nie - der Sprung selbst kostet weiter seine Energie
 * </pre>
 * Alles, was wirklich laeuft, verbraucht wie bisher - auch Maschinen, deren Arbeit dauernd ist (Sauerstoff-
 * Versiegler und -Verteiler, Schildgeneratoren, Strahlenschutz von GalaxySpace).
 * <p>
 * Die Haken (core/PassiveLossTransformer) in TileBaseElectricBlock.update: nach shouldUseEnergy() useEnergy(ergebnis,
 * this), statt slowDischarge() slowDischarge(this). Gilt sofort, ohne Neustart.
 */
public final class GcStandby {

    /** Das Warp-Pad von More Planets - nach dem Namen, More Planets ist nicht immer da. */
    static final String WARP_PAD = "com.stevekung.moreplanets.tileentity.TileEntitySpaceWarpPadFull";

    private GcStandby() {
    }

    /** Nach shouldUseEnergy(): im Leerlauf nichts ziehen. */
    public static boolean useEnergy(boolean wants, TileBaseElectricBlock machine) {
        if (!wants || !Milchmann77ConfigHandler.noPassiveEnergyLoss) {
            return wants;
        }
        try {
            return working(machine);
        } catch (RuntimeException | LinkageError e) {
            return wants;
        }
    }

    /** Statt slowDischarge(): nichts mehr entladen, wenn die Maschine nicht arbeitet. */
    public static void slowDischarge(TileBaseElectricBlock machine) {
        if (!Milchmann77ConfigHandler.noPassiveEnergyLoss) {
            machine.slowDischarge();
        }
    }

    /** Hat die Maschine wirklich etwas zu tun? Alle, die hier nicht stehen: ja - wie Galacticraft sagt. */
    static boolean working(TileBaseElectricBlock machine) {
        if (machine instanceof TileEntityCargoLoader) {
            TileEntityCargoLoader loader = (TileEntityCargoLoader) machine;
            return loader.attachedFuelable != null && !loader.noTarget && !loader.outOfItems && !loader.targetFull
                    && !loader.targetNoInventory;
        }
        if (machine instanceof TileEntityCargoUnloader) {
            TileEntityCargoUnloader unloader = (TileEntityCargoUnloader) machine;
            return unloader.attachedFuelable != null && !unloader.noTarget && !unloader.targetEmpty
                    && !unloader.targetNoInventory;
        }
        if (machine instanceof TileEntityShortRangeTelepad) {
            return ((TileEntityShortRangeTelepad) machine).teleporting;
        }
        if (machine instanceof TileEntityLaunchController) {
            Object dock = ((TileEntityLaunchController) machine).attachedDock;
            return dock instanceof IFuelDock && ((IFuelDock) dock).getDockedEntity() != null;
        }
        if (machine instanceof TileEntityTerraformer) {
            TileEntityTerraformer terraformer = (TileEntityTerraformer) machine;
            if (terraformer.bubbleSize < terraformer.MAX_SIZE) {
                return true;   // die Blase waechst
            }
            return terraformer.active && (terraformer.terraformableBlocksListSize > 0
                    || !terraformer.treesDisabled && terraformer.grassBlocksListSize > 0);
        }
        return !WARP_PAD.equals(machine.getClass().getName());
    }
}
