package net.milchmann77.milifi.compat.ic2;

import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ic2.api.recipe.IElectrolyzerRecipeManager;
import ic2.api.recipe.Recipes;
import ic2.api.upgrade.UpgradableProperty;
import ic2.core.ContainerBase;
import ic2.core.block.comp.Fluids;
import ic2.core.block.machine.tileentity.TileEntityElectrolyzer;
import ic2.core.block.machine.tileentity.TileEntityTank;
import ic2.core.util.LiquidUtil;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

/**
 * Der Elektrolyseur von IndustrialCraft 2 ohne Tanks darueber und darunter -
 * aufgerufen aus dessen Klassen, die core/ElectrolyzerTransformer umschreibt.
 *
 * IC2 laesst ihn nur arbeiten, wenn fuer jedes Gas des Rezepts in der Richtung,
 * die das Rezept nennt (Wasser: Wasserstoff nach unten, Sauerstoff nach oben),
 * sein Block "Tank" steht (ic2.core.block.machine.tileentity.TileEntityTank) -
 * den es nicht craften laesst; die Bronze-, Eisen-, Stahl- und Iridiumtanks
 * nimmt er nicht. Mit "IC2 electrolyzer: works without tanks?":
 *
 *   - Er bekommt je Richtung einen eigenen Puffer (CAPACITY mB) - Ausgabetanks
 *     seiner Fluids-Komponente, also an jeder Seite fuer Rohre zu leeren und mit
 *     dem Block gespeichert. Wasser nimmt er wie bei IC2 an jeder Seite an.
 *   - Ein Tank von IC2 in der Richtung (beide Sorten) bekommt das Gas zuerst,
 *     wenn er alles nimmt; sonst geht es in den Puffer. Ist der voll, wartet er.
 *   - Er nimmt das Fluid-Ejector-Upgrade (FluidProducing), das die Gase selbst
 *     hinausdrueckt - in alle Richtungen oder in die am Upgrade gewaehlte.
 *   - Die Puffer stehen in sechs Feldern (milifiBufferDown ... East), damit IC2
 *     sie bei offenem Fenster an den Client schickt; der Tooltip der Ausgaben
 *     zeigt den Fuellstand (ElectrolyzerGui).
 *
 * Puffer bekommen nur Elektrolyseure, die mit der Einstellung "an" geladen oder
 * gebaut werden. Ist sie aus, gilt wieder IC2s Weg (nur der Block "Tank").
 */
public final class ElectrolyzerBuffers {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Fassungsvermoegen eines Puffers in mB. */
    public static final int CAPACITY = 8000;

    /** Die Felder aus core/ElectrolyzerTransformer - Reihenfolge wie EnumFacing.getIndex(). */
    static final String[] FIELDS = {"milifiBufferDown", "milifiBufferUp", "milifiBufferNorth",
            "milifiBufferSouth", "milifiBufferWest", "milifiBufferEast"};

    /** Name eines Puffers in der Fluids-Komponente (und im NBT des Blocks): milifi_down ... */
    private static final String TANK_PREFIX = "milifi_";

    private static volatile Field[] fields;
    private static volatile boolean missing;

    private ElectrolyzerBuffers() {
    }

    /** Ende des Konstruktors: Puffer fuer unten, oben und jede Richtung, die ein Rezept nennt. */
    public static void init(TileEntityElectrolyzer te) {
        if (!Milchmann77ConfigHandler.ic2ElectrolyzerBuffers) {
            return;
        }
        Field[] f = fields();
        Fluids fluids = te.getComponent(Fluids.class);
        if (f == null || fluids == null) {
            return;
        }
        try {
            for (EnumFacing side : directions()) {
                f[side.getIndex()].set(te, fluids.addTankExtract(TANK_PREFIX + side.getName(), CAPACITY));
            }
        } catch (IllegalAccessException e) {
            LOG.error("IC2: Puffer des Elektrolyseurs liessen sich nicht anlegen.", e);
        }
    }

    /** canFillTank: passt das ganze Gas in einen Tank von IC2 in dieser Richtung oder in den Puffer? */
    public static boolean canFill(TileEntityElectrolyzer te, EnumFacing side, FluidStack gas) {
        if (side == null || gas == null) {
            return false;
        }
        FluidTank buffer = activeBuffer(te, side);
        TileEntity tank = ic2Tank(te, side, buffer != null);
        if (tank != null && LiquidUtil.fillTile(tank, side, gas, true) == gas.amount) {
            return true;
        }
        return buffer != null && buffer.fillInternal(gas, false) == gas.amount;
    }

    /** fillTank: der Tank von IC2, wenn er alles nimmt (ohne Puffer wie bei IC2 auch einen Teil), sonst der Puffer. */
    public static void fill(TileEntityElectrolyzer te, EnumFacing side, FluidStack gas) {
        if (side == null || gas == null) {
            return;
        }
        FluidTank buffer = activeBuffer(te, side);
        TileEntity tank = ic2Tank(te, side, buffer != null);
        if (tank != null && (buffer == null || LiquidUtil.fillTile(tank, side, gas, true) == gas.amount)) {
            LiquidUtil.fillTile(tank, side, gas, false);
        } else if (buffer != null) {
            buffer.fillInternal(gas, true);
        }
    }

    /** getUpgradableProperties: mit Puffern auch FluidProducing - dann passt das Fluid-Ejector-Upgrade. */
    public static Set<UpgradableProperty> upgrades(Set<UpgradableProperty> properties, TileEntityElectrolyzer te) {
        if (properties == null || properties.contains(UpgradableProperty.FluidProducing) || !hasBuffers(te)) {
            return properties;
        }
        Set<UpgradableProperty> more = EnumSet.noneOf(UpgradableProperty.class);
        more.addAll(properties);
        more.add(UpgradableProperty.FluidProducing);
        return more;
    }

    /** ContainerElectrolyzer.getNetworkedFields: dazu die Felder der Puffer, solange das Fenster offen ist. */
    public static void networkedFields(List<String> names, ContainerBase<?> container) {
        if (names == null || container == null || !(container.base instanceof TileEntityElectrolyzer)) {
            return;
        }
        TileEntityElectrolyzer te = (TileEntityElectrolyzer) container.base;
        for (EnumFacing side : EnumFacing.VALUES) {
            if (buffer(te, side) != null) {
                names.add(FIELDS[side.getIndex()]);
            }
        }
    }

    /** Der Puffer dieser Richtung oder null - auf dem Client so, wie IC2 ihn zuletzt geschickt hat. */
    public static FluidTank buffer(TileEntityElectrolyzer te, EnumFacing side) {
        Field[] f = fields();
        if (f == null || te == null || side == null) {
            return null;
        }
        try {
            Object tank = f[side.getIndex()].get(te);
            return tank instanceof FluidTank ? (FluidTank) tank : null;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    static boolean hasBuffers(TileEntityElectrolyzer te) {
        for (EnumFacing side : EnumFacing.VALUES) {
            if (buffer(te, side) != null) {
                return true;
            }
        }
        return false;
    }

    private static FluidTank activeBuffer(TileEntityElectrolyzer te, EnumFacing side) {
        return Milchmann77ConfigHandler.ic2ElectrolyzerBuffers ? buffer(te, side) : null;
    }

    /**
     * Ein Tank von IC2 in dieser Richtung: wie bei IC2 der Block "Tank", mit Puffern
     * auch die Bronze-, Eisen-, Stahl- und Iridiumtanks.
     */
    private static TileEntity ic2Tank(TileEntityElectrolyzer te, EnumFacing side, boolean storageTanks) {
        World world = te.getWorld();
        if (world == null) {
            return null;
        }
        TileEntity neighbour = world.getTileEntity(te.getPos().offset(side));
        if (neighbour instanceof TileEntityTank
                || storageTanks && neighbour instanceof ic2.core.block.storage.tank.TileEntityTank) {
            return neighbour;
        }
        return null;
    }

    /** Unten und oben (Wasser) und jede Richtung, die ein anderes Rezept nennt. */
    private static Set<EnumFacing> directions() {
        Set<EnumFacing> sides = EnumSet.of(EnumFacing.DOWN, EnumFacing.UP);
        IElectrolyzerRecipeManager recipes = Recipes.electrolyzer;
        if (recipes == null) {
            return sides;
        }
        try {
            for (IElectrolyzerRecipeManager.ElectrolyzerRecipe recipe : recipes.getRecipeMap().values()) {
                if (recipe == null || recipe.outputs == null) {
                    continue;
                }
                for (IElectrolyzerRecipeManager.ElectrolyzerOutput output : recipe.outputs) {
                    if (output != null && output.tankDirection != null) {
                        sides.add(output.tankDirection);
                    }
                }
            }
        } catch (RuntimeException e) {
            // dann bleibt es bei unten und oben
        }
        return sides;
    }

    private static Field[] fields() {
        Field[] f = fields;
        if (f != null || missing) {
            return f;
        }
        try {
            f = new Field[FIELDS.length];
            for (int i = 0; i < f.length; i++) {
                f[i] = TileEntityElectrolyzer.class.getField(FIELDS[i]);
            }
            fields = f;
            return f;
        } catch (NoSuchFieldException | SecurityException e) {
            missing = true;
            LOG.warn("IC2: Dem Elektrolyseur fehlen milifis Felder - er braucht weiter IC2s Tanks.");
            return null;
        }
    }
}
