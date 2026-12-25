package net.milchmann77.milifi.compat.gc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import micdoodle8.mods.galacticraft.core.inventory.PersistantInventoryCrafting;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.Minerals;
import net.milchmann77.milifi.element.Minerals.Mineral;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Mineralien kuenstlich herstellen - in den Kompressoren von Galacticraft (Kompressor, Elektrischer und
 * Fortgeschrittener Kompressor). Das Gegenstueck zur Zentrifuge (compat/te/CentrifugeMinerals): Ins Raster kommen
 * die Elemente einer Formeleinheit (element/Minerals),
 * <ul>
 * <li>ein festes Element je Atom als ein Staub, Barren, Stueck oder Kristall (ElementUnits: dustAluminum,
 * ingotAluminium, itemSilicon ...),</li>
 * <li>ein Gas oder eine Fluessigkeit je Atom als 1000 mB in einem Behaelter: Eimer, Zelle, Tank jeder Mod, Gastank
 * von Mekanism. Nur der Inhalt geht weg, der Behaelter bleibt - auch ueber mehrere Behaelter hinweg; ein Tank mit
 * 32.000 mB reicht fuer viele Durchgaenge.</li>
 * </ul>
 * Wie ein Rezept ohne Form, aber Stapel zaehlen: Ein Platz darf mehr haben, der Kompressor nimmt, was ein Durchgang
 * braucht. Im Raster darf sonst nichts liegen - ausser leeren Behaeltern und einer Vorlage: einem Stueck des Minerals
 * in der gewuenschten Form (Amethyst statt Netherquarz, Aquamarin statt Smaragd ...). Die Vorlage bleibt liegen;
 * ohne Vorlage kommt die erste Form heraus. Rubin und Saphir haben dieselbe Formel - ohne Vorlage wird es Rubin.
 * <p>
 * Ein Durchgang wie bei jedem Rezept des Kompressors, gleich wie gross das Mineral ist; der Elektrische macht je
 * Durchgang zwei, wenn das Raster reicht. Rezepte von Galacticraft gehen immer vor. Geleerte Behaelter aus einem
 * Stapel (volle Zellen) kommen auf einen freien Platz im Raster, sonst vor die Maschine.
 * <p>
 * Die Haken baut core/CompressorMineralsTransformer in beide Kompressoren ein (nur dort, andere Aufrufer von
 * CompressorRecipes bekommen nie ein Mineral):
 * <pre>
 *   updateInput                    nach CompressorRecipes.findMatchingRecipe: orMineral(ergebnis, raster)
 *   smeltItem / compressIntoSlot   die Grenze der Schleife, die je Platz ein Stueck abzieht: loopSize(raster,
 *                                  this, i) - bei einem Mineral nimmt consume, was es braucht, und die Schleife
 *                                  laeuft nicht
 *   isItemCompressorInput          vor jedem ireturn: orIngredient(ergebnis, stack)
 * </pre>
 */
public final class MineralCompression {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Was findMatchingRecipe zuletzt fuer ein Raster gefunden hat - kein Eintrag: kein Mineral. */
    private static final Map<InventoryCrafting, Choice> LAST = new WeakHashMap<>();

    /** Die Formen je Mineral, beim ersten Fragen gesucht (das OreDict steht dann). */
    private static final Map<Mineral, List<ItemStack>> FORMS = new HashMap<>();

    /** Die Elemente, aus denen Mineralien bestehen. */
    private static final Set<Element> USED = new HashSet<>();

    static {
        for (Mineral mineral : Minerals.ALL) {
            USED.addAll(mineral.atoms.keySet());
        }
    }

    private static volatile Boolean mekanism;
    private static volatile boolean warned;

    private MineralCompression() {
    }

    // ------------------------------------------------------------------
    // Die Haken
    // ------------------------------------------------------------------

    /**
     * Nach CompressorRecipes.findMatchingRecipe in updateInput: Hat Galacticraft nichts, vielleicht ein Mineral.
     * Merkt sich die Entscheidung je Raster - loopSize zieht danach ab.
     */
    public static ItemStack orMineral(ItemStack found, InventoryCrafting matrix) {
        if (matrix == null) {
            return found;
        }
        Choice choice = null;
        if ((found == null || found.isEmpty()) && Milchmann77ConfigHandler.compressorMinerals) {
            try {
                choice = match(matrix);
            } catch (RuntimeException | LinkageError e) {
                warnOnce("Kompressor: Raster liess sich nicht pruefen - kein Mineral.", e);
            }
        }
        synchronized (LAST) {
            if (choice == null) {
                LAST.remove(matrix);
            } else {
                LAST.put(matrix, choice);
            }
        }
        return choice == null ? found : choice.output.copy();
    }

    /**
     * Statt matrix.getSizeInventory() in der Schleife, die nach einem Durchgang je Platz ein Stueck abzieht. Kam ein
     * Mineral heraus, nimmt consume genau, was es braucht, und die Schleife laeuft nicht (0) - sonst wie immer.
     */
    public static int loopSize(InventoryCrafting matrix, TileEntity machine, int index) {
        int size = matrix.getSizeInventory();
        if (index != 0) {
            return size;
        }
        Choice made;
        synchronized (LAST) {
            made = LAST.get(matrix);
        }
        if (made == null) {
            return size;
        }
        try {
            consume(matrix, made, machine);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Kompressor: Zutaten fuer {} liessen sich nicht abziehen.", made.mineral.name, e);
        }
        return 0;
    }

    /** Nach isItemCompressorInput: auch die Zutaten der Mineralien (Trichter, Rohre, Shift-Klick). */
    public static boolean orIngredient(boolean known, ItemStack stack) {
        if (known || !Milchmann77ConfigHandler.compressorMinerals) {
            return known;
        }
        try {
            return isIngredient(stack);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Was im Raster liegt
    // ------------------------------------------------------------------

    /** Was ein Mineral in einer Form - das kommt heraus. */
    static final class Choice {
        final Mineral mineral;
        final ItemStack output;

        Choice(Mineral mineral, ItemStack output) {
            this.mineral = mineral;
            this.output = output;
        }
    }

    enum Kind {
        /** Leerer Behaelter - zaehlt nicht. */
        NEUTRAL,
        /** Ein Stueck des Minerals: die Form, die herauskommen soll. Bleibt liegen. */
        TEMPLATE,
        /** Ein festes Element, je Stueck ein Atom. */
        SOLID,
        /** Ein Behaelter mit der Fluessigkeit eines Elements. */
        FLUID,
        /** Ein Gasbehaelter von Mekanism mit dem Gas eines Elements. */
        GAS
    }

    /** Ein belegter Platz im Raster. */
    static final class Part {
        final int slot;
        final Kind kind;
        @Nullable
        final Element element;
        @Nullable
        final Mineral template;
        /** FLUID: was in einem Behaelter ist. */
        @Nullable
        final FluidStack fluid;
        /** FLUID, GAS: mB in einem Behaelter. */
        final int perItem;
        /** Gibt jede Menge her (Tank, Gastank) - sonst nur den ganzen Inhalt (Eimer, Zelle). */
        final boolean flexible;

        Part(int slot, Kind kind, @Nullable Element element, @Nullable Mineral template, @Nullable FluidStack fluid,
                int perItem, boolean flexible) {
            this.slot = slot;
            this.kind = kind;
            this.element = element;
            this.template = template;
            this.fluid = fluid;
            this.perItem = perItem;
            this.flexible = flexible;
        }

        boolean container() {
            return this.kind == Kind.FLUID || this.kind == Kind.GAS;
        }
    }

    /** Ein Schritt eines Durchgangs: so viele Stuecke (fest) oder so viel mB aus einem Behaelter des Platzes. */
    static final class Step {
        final Part part;
        final int amount;

        Step(Part part, int amount) {
            this.part = part;
            this.amount = amount;
        }
    }

    /** Was der Platz zum Mineral beitraegt - null: etwas anderes, dann wird es kein Mineral. */
    @Nullable
    static Part classify(int slot, ItemStack stack) {
        Mineral form = Minerals.formOf(stack);
        if (form != null) {
            return new Part(slot, Kind.TEMPLATE, null, form, null, 0, false);
        }
        Element solid = ElementUnits.of(stack);
        if (solid != null) {
            return new Part(slot, Kind.SOLID, solid, null, null, 0, false);
        }
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(one(stack));
        if (handler != null) {
            FluidStack inside = handler.drain(Integer.MAX_VALUE, false);
            if (inside == null || inside.amount <= 0) {
                return new Part(slot, Kind.NEUTRAL, null, null, null, 0, false);
            }
            Element e = ElementUnits.of(inside);
            if (e == null) {
                return null;   // Wasser, Lava, Oel ...
            }
            FluidStack probe = inside.copy();
            probe.amount = 1;
            IFluidHandlerItem fresh = FluidUtil.getFluidHandler(one(stack));
            FluidStack got = fresh == null ? null : fresh.drain(probe, false);
            return new Part(slot, Kind.FLUID, e, null, inside.copy(), inside.amount, got != null && got.amount > 0);
        }
        if (mekanism() && MineralGas.isGasItem(stack)) {
            int amount = MineralGas.amount(stack);
            if (amount <= 0) {
                return new Part(slot, Kind.NEUTRAL, null, null, null, 0, false);
            }
            Element e = MineralGas.element(stack);
            return e == null ? null : new Part(slot, Kind.GAS, e, null, null, amount, true);
        }
        return null;
    }

    /** Alle belegten Plaetze - null, wenn etwas dabei ist, das zu keinem Mineral gehoert. */
    @Nullable
    static List<Part> scan(InventoryCrafting matrix) {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            ItemStack stack = matrix.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            Part part = classify(i, stack);
            if (part == null) {
                return null;
            }
            parts.add(part);
        }
        return parts;
    }

    /** Welches Mineral in welcher Form das Raster ergibt - null: keins. */
    @Nullable
    static Choice match(InventoryCrafting matrix) {
        List<Part> parts = scan(matrix);
        if (parts == null) {
            return null;
        }
        Part template = null;
        Set<Element> present = new LinkedHashSet<>();
        for (Part part : parts) {
            if (part.kind == Kind.TEMPLATE) {
                if (template != null && !sameItem(matrix.getStackInSlot(template.slot),
                        matrix.getStackInSlot(part.slot))) {
                    return null;   // zwei verschiedene Vorlagen - welche?
                }
                template = part;
            } else if (part.element != null) {
                present.add(part.element);
            }
        }
        if (present.isEmpty()) {
            return null;
        }
        for (Mineral mineral : Minerals.ALL) {
            if (template != null && mineral != template.template) {
                continue;
            }
            if (!mineral.atoms.keySet().equals(present) || plan(matrix, parts, mineral) == null) {
                continue;
            }
            ItemStack output = template != null ? plain(matrix.getStackInSlot(template.slot)) : mainForm(mineral);
            if (!output.isEmpty()) {
                return new Choice(mineral, output);
            }
        }
        return null;
    }

    /**
     * Was ein Durchgang nimmt - null, wenn das Raster nicht reicht. Je Element zuerst die festen Stuecke, dann aus
     * Behaeltern: erst die, die nur ganz hergeben (Eimer, Zellen), dann Tanks - so bleibt kein halber Eimer noetig.
     * Jeder Platz der Reihe nach, bei einem Stapel Behaelter einer nach dem anderen.
     */
    @Nullable
    static List<Step> plan(InventoryCrafting matrix, List<Part> parts, Mineral mineral) {
        List<Step> steps = new ArrayList<>();
        for (Map.Entry<Element, Integer> atom : mineral.atoms.entrySet()) {
            Element e = atom.getKey();
            int atoms = atom.getValue();
            for (Part part : parts) {
                if (atoms > 0 && part.kind == Kind.SOLID && part.element == e) {
                    int take = Math.min(atoms, matrix.getStackInSlot(part.slot).getCount());
                    steps.add(new Step(part, take));
                    atoms -= take;
                }
            }
            int mb = atoms * Minerals.GAS_UNIT;
            for (int pass = 0; pass < 2 && mb > 0; pass++) {
                for (Part part : parts) {
                    if (mb <= 0) {
                        break;
                    }
                    if (!part.container() || part.element != e || part.flexible != (pass == 1)) {
                        continue;
                    }
                    ItemStack stack = matrix.getStackInSlot(part.slot);
                    for (int k = 0; k < stack.getCount() && mb > 0; k++) {
                        int got = simulate(stack, part, Math.min(mb, part.perItem));
                        if (got <= 0) {
                            break;
                        }
                        steps.add(new Step(part, got));
                        mb -= got;
                    }
                }
            }
            if (mb > 0) {
                return null;
            }
        }
        return steps;
    }

    /** Wie viel mB ein Behaelter des Stapels hergaebe - nur gefragt, nichts geleert. */
    private static int simulate(ItemStack stack, Part part, int wanted) {
        if (wanted <= 0) {
            return 0;
        }
        if (part.kind == Kind.GAS) {
            return MineralGas.canGive(stack) ? Math.min(wanted, MineralGas.amount(stack)) : 0;
        }
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(one(stack));
        if (handler == null || part.fluid == null) {
            return 0;
        }
        FluidStack want = part.fluid.copy();
        want.amount = wanted;
        FluidStack got = handler.drain(want, false);
        return got == null || !got.isFluidEqual(part.fluid) ? 0 : Math.min(wanted, got.amount);
    }

    // ------------------------------------------------------------------
    // Ein Durchgang
    // ------------------------------------------------------------------

    /**
     * Zieht ab, was ein Durchgang fuer das Mineral braucht: feste Stuecke weg, aus Behaeltern nur den Inhalt. Passt
     * das Raster nicht mehr zur Entscheidung (sollte nie sein), nimmt es nichts - nie die Behaelter selbst.
     */
    static void consume(InventoryCrafting matrix, Choice made, @Nullable TileEntity machine) {
        List<Part> parts = scan(matrix);
        List<Step> steps = parts == null ? null : plan(matrix, parts, made.mineral);
        if (steps == null) {
            warnOnce("Kompressor: Das Raster passt nicht mehr zu " + made.mineral.name + " - nichts abgezogen.", null);
            return;
        }
        List<ItemStack> emptied = new ArrayList<>();
        for (Step step : steps) {
            int slot = step.part.slot;
            ItemStack live = matrix.getStackInSlot(slot);
            if (live.isEmpty()) {
                continue;
            }
            if (step.part.kind == Kind.SOLID) {
                live.shrink(step.amount);
                if (live.isEmpty()) {
                    set(matrix, slot, ItemStack.EMPTY);
                }
                continue;
            }
            boolean last = live.getCount() <= 1;
            ItemStack one = last ? live : live.splitStack(1);
            ItemStack rest = drain(one, step.part, step.amount);
            if (last) {
                set(matrix, slot, rest);
            } else {
                emptied.add(rest);
            }
        }
        for (ItemStack rest : emptied) {
            stash(matrix, rest, machine);
        }
    }

    /** Leert so viel aus dem einen Behaelter - und gibt ihn zurueck, wie er danach ist (Eimer: der leere Eimer). */
    private static ItemStack drain(ItemStack one, Part part, int amount) {
        if (part.kind == Kind.GAS) {
            MineralGas.drain(one, amount);
            return one;
        }
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(one);
        if (handler == null || part.fluid == null) {
            return one;
        }
        FluidStack want = part.fluid.copy();
        want.amount = amount;
        handler.drain(want, true);
        return handler.getContainer();
    }

    /** Ein geleerter Behaelter aus einem Stapel: zu gleichen ins Raster, auf einen freien Platz, sonst davor. */
    private static void stash(InventoryCrafting matrix, ItemStack rest, @Nullable TileEntity machine) {
        if (rest.isEmpty()) {
            return;
        }
        int limit = matrix.getInventoryStackLimit();
        for (int i = 0; i < matrix.getSizeInventory() && !rest.isEmpty(); i++) {
            ItemStack there = matrix.getStackInSlot(i);
            if (!there.isEmpty() && ItemHandlerHelper.canItemStacksStack(there, rest)) {
                int move = Math.min(rest.getCount(), Math.min(there.getMaxStackSize(), limit) - there.getCount());
                if (move > 0) {
                    there.grow(move);
                    rest.shrink(move);
                }
            }
        }
        for (int i = 0; i < matrix.getSizeInventory() && !rest.isEmpty(); i++) {
            if (matrix.getStackInSlot(i).isEmpty()) {
                set(matrix, i, rest);
                return;
            }
        }
        if (rest.isEmpty() || machine == null) {
            return;
        }
        World world = machine.getWorld();
        if (world != null && !world.isRemote) {
            InventoryHelper.spawnItemStack(world, machine.getPos().getX() + 0.5D, machine.getPos().getY() + 1.0D,
                    machine.getPos().getZ() + 0.5D, rest);
        }
    }

    /** In den Platz legen, ohne dass Galacticraft gleich neu rechnet - das macht es nach dem Durchgang selbst. */
    private static void set(InventoryCrafting matrix, int slot, ItemStack stack) {
        if (matrix instanceof PersistantInventoryCrafting) {
            ((PersistantInventoryCrafting) matrix).setInventorySlotContentsNoUpdate(slot, stack);
        } else {
            matrix.setInventorySlotContents(slot, stack);
        }
    }

    // ------------------------------------------------------------------
    // Formen und Zutaten
    // ------------------------------------------------------------------

    /** Die Formen eines Minerals im Modpack, die erste ist die Hauptform - leer, wenn es keins gibt. */
    public static List<ItemStack> forms(Mineral mineral) {
        synchronized (FORMS) {
            List<ItemStack> forms = FORMS.get(mineral);
            if (forms == null) {
                forms = Minerals.forms(mineral);
                FORMS.put(mineral, forms);
            }
            return forms;
        }
    }

    private static ItemStack mainForm(Mineral mineral) {
        List<ItemStack> forms = forms(mineral);
        return forms.isEmpty() ? ItemStack.EMPTY : plain(forms.get(0));
    }

    /** Ein Stueck, ohne NBT - so kommt eine umbenannte Vorlage nicht mit Namen heraus. */
    private static ItemStack plain(ItemStack stack) {
        return new ItemStack(stack.getItem(), 1, stack.getMetadata());
    }

    private static ItemStack one(ItemStack stack) {
        return ItemHandlerHelper.copyStackWithSize(stack, 1);
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getMetadata() == b.getMetadata();
    }

    /** Gehoert das in einen Kompressor? Eine Form eines Minerals oder ein Element davon - fest, fluessig, als Gas. */
    static boolean isIngredient(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (Minerals.formOf(stack) != null) {
            return true;
        }
        Element solid = ElementUnits.of(stack);
        if (solid != null) {
            return USED.contains(solid);
        }
        FluidStack inside = FluidUtil.getFluidContained(stack);
        if (inside != null && inside.amount > 0) {
            Element e = ElementUnits.of(inside);
            return e != null && USED.contains(e);
        }
        if (mekanism() && MineralGas.isGasItem(stack)) {
            Element e = MineralGas.element(stack);
            return e != null && USED.contains(e);
        }
        return false;
    }

    private static boolean mekanism() {
        Boolean known = mekanism;
        if (known == null) {
            known = Loader.isModLoaded("mekanism");
            mekanism = known;
        }
        return known;
    }

    private static void warnOnce(String message, @Nullable Throwable e) {
        if (warned) {
            return;
        }
        warned = true;
        if (e == null) {
            LOG.warn(message);
        } else {
            LOG.warn(message, e);
        }
    }
}
