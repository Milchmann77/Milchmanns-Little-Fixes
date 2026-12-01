package net.milchmann77.milifi.compat.eio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.enderio.core.common.util.NNList;

import crazypants.enderio.base.machine.baselegacy.AbstractPoweredTaskEntity;
import crazypants.enderio.base.recipe.IMachineRecipe;
import crazypants.enderio.base.recipe.IRecipe;
import crazypants.enderio.base.recipe.IRecipeInput;
import crazypants.enderio.base.recipe.MachineRecipeInput;
import crazypants.enderio.base.recipe.RecipeLevel;
import crazypants.enderio.base.recipe.alloysmelter.AlloyRecipeManager;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementOreDict;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Rohes Desh (Galacticraft) im Alloy Smelter von EnderIO:
 *
 *     Dilithium (gemDilithium) + Einsteinium (Barren oder Staub)
 *         + 1000 mB Wasserstoff  ->  1 rohes Desh ("DEsH", element/ElementCompound)
 *
 * Der Wasserstoff kommt in einem Behaelter - Zelle, Eimer, Tank, mit Mekanism
 * auch ein Gastank (DeshGas) -, egal welcher Wasserstoff (hydrogen,
 * liquidhydrogen, ic2hydrogen). Heraus kommen genau 1000 mB, der Behaelter
 * bleibt, wie beim Kernbrennstoff aus Radon (compat/ic2/NuclearRecipes):
 *
 *   - Er bleibt in seinem Platz, mit dem Rest darin - ein Tank mit 5000 mB
 *     reicht fuer fuenf Durchgaenge, eine leere Zelle liegt danach dort.
 *   - Liegen mehrere volle Zellen als Stapel im Platz, passt die leere nicht
 *     dazu: Dann wirft der Alloy Smelter sie aus, so wie EnderIO alles
 *     auswirft, was nicht in die Ausgabe passt.
 *
 * Dafuer geht beim Start eines Durchgangs, was verbraucht wird, durch consume()
 * (core/EnderIOAlloyTransformer). JEI zeigt das Rezept beim Alloy Smelter.
 */
public final class DeshAlloy {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So viel Wasserstoff je rohes Desh. */
    public static final int HYDROGEN_MB = 1000;

    /** Energie je Durchgang (RF) und Erfahrung je rohes Desh. */
    static final int ENERGY = 10000;
    static final float XP = 0.5F;

    /** Die Zutat Wasserstoff, sobald das Rezept steht - daran erkennt consume() es. */
    @Nullable
    private static volatile Input hydrogen;

    private DeshAlloy() {
    }

    /** In postInit, nach ElementSetup (Einsteinium steht dann im OreDict). */
    public static void register() {
        if (!Milchmann77ConfigHandler.deshAlloyRecipe) {
            return;
        }
        Item basic = ForgeRegistries.ITEMS.getValue(new ResourceLocation("galacticraftplanets", "item_basic_mars"));
        if (basic == null || basic == Items.AIR) {
            LOG.warn("Desh: Galacticrafts rohes Desh nicht gefunden - kein Rezept im Alloy Smelter.");
            return;
        }
        Input dilithium = Input.ore("gemDilithium");
        Input einsteinium = Input.ore("ingotEinsteinium", "dustEinsteinium");
        Input gas = Input.hydrogen(containers());
        if (!dilithium.isValid() || !einsteinium.isValid() || !gas.isValid()) {
            LOG.warn("Desh: Es fehlt {} - kein Rezept im Alloy Smelter.", !dilithium.isValid() ? "gemDilithium"
                    : !einsteinium.isValid() ? "Einsteinium (Barren oder Staub)" : "ein Behaelter fuer Wasserstoff");
            return;
        }
        NNList<IRecipeInput> inputs = new NNList<IRecipeInput>();
        inputs.add(dilithium);
        inputs.add(einsteinium);
        inputs.add(gas);
        AlloyRecipeManager.getInstance().addRecipe(false, inputs, new ItemStack(basic, 1, 0), ENERGY, XP,
                RecipeLevel.SIMPLE);
        hydrogen = gas;
        LOG.info("Desh: Alloy Smelter macht rohes Desh aus Dilithium, Einsteinium und 1000 mB Wasserstoff "
                + "({} Sorten Behaelter).", gas.equivalents.length);
    }

    // ------------------------------------------------------------------
    // Der Start eines Durchgangs (core/EnderIOAlloyTransformer)
    // ------------------------------------------------------------------

    /**
     * Statt recipe.getQuantitiesConsumed(inputs) in AbstractPoweredTaskEntity.startNextTask:
     * Bei diesem Rezept nimmt sie den Behaelter selbst heraus und legt ihn
     * mit dem Rest zurueck - EnderIO verbraucht nur Dilithium und Einsteinium.
     */
    public static List<MachineRecipeInput> consume(IMachineRecipe recipe, NNList<MachineRecipeInput> inputs,
                                                   AbstractPoweredTaskEntity machine) {
        List<MachineRecipeInput> consumed = recipe.getQuantitiesConsumed(inputs);
        Input gas = hydrogen;
        if (gas == null || recipe != AlloyRecipeManager.getInstance() || consumed == null) {
            return consumed;
        }
        try {
            IRecipe matched = AlloyRecipeManager.getInstance().getRecipeForInputs(RecipeLevel.IGNORE, inputs);
            if (matched == null || !uses(matched, gas)) {
                return consumed;
            }
            List<MachineRecipeInput> rest = new ArrayList<MachineRecipeInput>(consumed.size());
            boolean done = false;
            for (MachineRecipeInput m : consumed) {
                ItemStack back = done || m == null || m.item == null || m.item.isEmpty() ? null : drained(m.item);
                if (back == null) {
                    rest.add(m);
                    continue;
                }
                ItemStack inSlot = machine.getStackInSlot(m.slotNumber);
                if (inSlot.isEmpty() || !gas.isInput(inSlot)) {
                    rest.add(m);   // sieht anders aus als erwartet - dann wie EnderIO
                    continue;
                }
                inSlot.shrink(1);
                giveBack(machine, m.slotNumber, back);
                done = true;
            }
            return rest;
        } catch (RuntimeException e) {
            LOG.error("Desh: Behaelter liess sich nicht zurueckgeben - EnderIO verbraucht ihn.", e);
            return consumed;
        }
    }

    private static boolean uses(IRecipe recipe, Input gas) {
        IRecipeInput[] inputs = recipe.getInputs();
        if (inputs == null) {
            return false;
        }
        for (IRecipeInput in : inputs) {
            if (in instanceof Input && ((Input) in).ores == null) {
                return true;
            }
        }
        return false;
    }

    /** Zurueck in den Platz - leer oder passend -, sonst wirft der Alloy Smelter ihn aus. */
    static void giveBack(AbstractPoweredTaskEntity machine, int slot, ItemStack back) {
        if (back.isEmpty()) {
            return;
        }
        ItemStack now = machine.getStackInSlot(slot);
        if (now.isEmpty()) {
            machine.setInventorySlotContents(slot, back);
            return;
        }
        if (ItemHandlerHelper.canItemStacksStack(now, back) && now.getCount() + back.getCount() <= now.getMaxStackSize()) {
            now.grow(back.getCount());
            return;
        }
        TileEntity tile = machine;   // Minecrafts Methoden ueber TileEntity - so findet sie auch reobf
        if (tile.getWorld() != null) {
            Block.spawnAsEntity(tile.getWorld(), tile.getPos(), back);
        }
    }

    // ------------------------------------------------------------------
    // Wasserstoff
    // ------------------------------------------------------------------

    /**
     * Was von einem Behaelter bleibt, wenn 1000 mB Wasserstoff herauskommen -
     * null, wenn er die nicht hergibt. Aus einer Kopie mit einem Stueck: Der
     * Stapel selbst bleibt, wie er ist.
     */
    @Nullable
    public static ItemStack drained(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            ItemStack one = stack.copy();
            one.setCount(1);
            IFluidHandlerItem handler = FluidUtil.getFluidHandler(one);
            if (handler != null) {
                FluidStack test = handler.drain(HYDROGEN_MB, false);
                if (test != null && test.amount >= HYDROGEN_MB && isHydrogen(test.getFluid())) {
                    FluidStack done = handler.drain(HYDROGEN_MB, true);
                    if (done != null && done.amount >= HYDROGEN_MB) {
                        return handler.getContainer();
                    }
                }
            }
        }
        if (mekanism()) {
            try {
                return DeshGas.drained(stack);
            } catch (LinkageError e) {
                return null;
            }
        }
        return null;
    }

    /** hydrogen, liquidhydrogen, ic2hydrogen ... - Wasserstoff, aber kein Deuterium oder Tritium. */
    public static boolean isHydrogen(@Nullable Fluid fluid) {
        return fluid != null && isHydrogen(fluid.getName());
    }

    public static boolean isHydrogen(@Nullable String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("deuterium") || n.contains("tritium")) {
            return false;
        }
        if (ElementOreDict.fluid(n) == Element.HYDROGEN) {
            return true;
        }
        int colon = n.indexOf(':');
        String plain = colon >= 0 ? n.substring(colon + 1) : n;
        return plain.startsWith("ic2") && ElementOreDict.fluid(plain.substring(3)) == Element.HYDROGEN;
    }

    /**
     * Je Sorte Behaelter einer mit 1000 mB Wasserstoff - fuer EnderIO (es sucht
     * Rezepte am Gegenstand) und JEI. Auf dem Client auch die Unterarten eines
     * Gegenstands (Tanks von Mekanism ...), auf einem Server nur die Grundform:
     * Manche Mods vertragen getSubItems dort nicht.
     */
    static List<ItemStack> containers() {
        List<Fluid> fluids = new ArrayList<Fluid>();
        for (Fluid fluid : FluidRegistry.getRegisteredFluids().values()) {
            if (isHydrogen(fluid)) {
                fluids.add(fluid);
            }
        }
        List<ItemStack> found = new ArrayList<ItemStack>();
        Set<Item> seen = new HashSet<Item>();
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        for (Item item : ForgeRegistries.ITEMS) {
            try {
                for (ItemStack stack : candidates(item, client)) {
                    ItemStack full = fill(stack, fluids);
                    if (full != null && seen.add(full.getItem())) {
                        found.add(full);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                // ein Gegenstand, der sich nicht fragen laesst - dann eben nicht
            }
        }
        if (mekanism()) {
            try {
                for (ItemStack tank : DeshGas.containers()) {
                    if (seen.add(tank.getItem())) {
                        found.add(tank);
                    }
                }
            } catch (LinkageError e) {
                // ein Mekanism ohne diese Klassen
            }
        }
        return found;
    }

    private static List<ItemStack> candidates(Item item, boolean client) {
        if (item == null || item == Items.AIR) {
            return Collections.emptyList();
        }
        List<ItemStack> list = new ArrayList<ItemStack>();
        list.add(new ItemStack(item));
        if (client && item.getHasSubtypes()) {
            NonNullList<ItemStack> subs = NonNullList.create();
            item.getSubItems(CreativeTabs.SEARCH, subs);
            list.addAll(subs);
        }
        return list;
    }

    /** Der Behaelter mit 1000 mB Wasserstoff - null, wenn er keinen fasst. */
    @Nullable
    private static ItemStack fill(ItemStack stack, List<Fluid> fluids) {
        if (stack.isEmpty() || !stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return null;
        }
        for (Fluid fluid : fluids) {
            ItemStack one = stack.copy();
            one.setCount(1);
            IFluidHandlerItem handler = FluidUtil.getFluidHandler(one);
            if (handler == null) {
                return null;
            }
            if (handler.fill(new FluidStack(fluid, HYDROGEN_MB), true) == HYDROGEN_MB) {
                ItemStack full = handler.getContainer();
                if (drained(full) != null) {
                    return full;
                }
            }
        }
        return null;
    }

    private static volatile Boolean mekanism;

    private static boolean mekanism() {
        Boolean known = mekanism;
        if (known == null) {
            known = Loader.isModLoaded("mekanism");
            mekanism = known;
        }
        return known;
    }

    // ------------------------------------------------------------------
    // Die Zutaten
    // ------------------------------------------------------------------

    /** Eine Zutat fuer EnderIO: Namen im OreDict - oder, ohne Namen, ein Behaelter mit Wasserstoff. */
    static final class Input implements IRecipeInput {
        @Nullable
        final String[] ores;
        final ItemStack[] equivalents;
        private int stackSize;

        private Input(@Nullable String[] ores, ItemStack[] equivalents, int stackSize) {
            this.ores = ores;
            this.equivalents = equivalents;
            this.stackSize = stackSize;
        }

        static Input ore(String... names) {
            List<ItemStack> list = new ArrayList<ItemStack>();
            for (String name : names) {
                for (ItemStack stack : OreDictionary.getOres(name, false)) {
                    if (!stack.isEmpty()) {
                        ItemStack one = stack.copy();
                        one.setCount(1);
                        list.add(one);
                    }
                }
            }
            return new Input(names, list.toArray(new ItemStack[0]), 1);
        }

        static Input hydrogen(List<ItemStack> containers) {
            return new Input(null, containers.toArray(new ItemStack[0]), 1);
        }

        @Override
        public Input copy() {
            return new Input(ores, equivalents, stackSize);
        }

        @Override
        public boolean isFluid() {
            return false;
        }

        @Override
        public ItemStack getInput() {
            if (equivalents.length == 0) {
                return ItemStack.EMPTY;
            }
            ItemStack shown = equivalents[0].copy();
            shown.setCount(Math.max(1, stackSize));
            return shown;
        }

        @Override
        public FluidStack getFluidInput() {
            return null;
        }

        @Override
        public float getMulitplier() {
            return 1.0F;
        }

        @Override
        public int getSlotNumber() {
            return -1;
        }

        @Override
        public boolean isInput(ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            if (ores == null) {
                return drained(stack) != null;
            }
            for (int id : OreDictionary.getOreIDs(stack)) {
                String name = OreDictionary.getOreName(id);
                for (String ore : ores) {
                    if (ore.equals(name)) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public boolean isInput(FluidStack fluid) {
            return false;
        }

        @Override
        public ItemStack[] getEquivelentInputs() {
            ItemStack[] copy = new ItemStack[equivalents.length];
            for (int i = 0; i < copy.length; i++) {
                copy[i] = equivalents[i].copy();
            }
            return copy;
        }

        @Override
        public boolean isValid() {
            return equivalents.length > 0;
        }

        @Override
        public void shrinkStack(int count) {
            stackSize -= count;
        }

        @Override
        public int getStackSize() {
            return stackSize;
        }
    }
}
