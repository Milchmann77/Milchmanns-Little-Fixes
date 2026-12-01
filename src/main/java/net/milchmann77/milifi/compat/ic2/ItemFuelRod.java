package net.milchmann77.milifi.compat.ic2;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import ic2.api.reactor.IReactor;
import ic2.api.reactor.IReactorComponent;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.ElementTab;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Brennstab fuer den Reaktor von IC2 - einer fuer jedes radioaktive Element
 * ausser Uran (das hat IC2 selbst). Ein Item fuer alle, die Metadaten sind die
 * Ordnungszahl; die Werte stehen in FuelRods.
 *
 * Im Reaktor genau wie die Uranstaebe von IC2 (ItemReactorUranium), einfach,
 * doppelt oder vierfach (cells: 1, 2, 4), nur mit den Werten des Elements:
 *
 * - Jeder Takt laeuft fuer jede Zelle einmal durch: Der Stab pulst sich selbst
 *   1 + Zellen / 2 Mal (einfach 1, doppelt 2, vierfach 3) und jeden Nachbarn,
 *   der Pulse annimmt (andere Brennstaebe, Reflektoren), einmal. Jeder
 *   angenommene Puls bringt die Leistung des Stabs, der ihn annimmt - beim
 *   Uranstab 1, hier output. Allein macht ein Doppelstab so 4 Pulse, ein
 *   Vierfachstab 12 - wie bei IC2.
 * - Hitze wie beim Uranstab, je Zelle dreieckig nach der Zahl der Pulse
 *   (1, 3, 6, 10, 15 ...) mal 4 - und mal output: Hitze waechst mit der
 *   Energie. Erst bekommen sie die Nachbarn, die Hitze aufnehmen, der Rest geht
 *   in den Reaktor. Bruchteile (Thorium macht 1,25 je Takt) hebt der Stab fuer
 *   die naechsten Takte auf.
 * - Nach durability Takten liegt an seiner Stelle der aufgebrauchte Stab -
 *   gleich lang fuer einfach, doppelt und vierfach, wie bei IC2.
 *
 * Wie die Staebe von IC2 bis 64 stapelbar, solange unbenutzt. Strahlt wie sein
 * Element (IElementItem, siehe ElementRadiation).
 *
 * Nur laden, wenn IC2 da ist - die Klasse braucht dessen Schnittstellen.
 */
@SuppressWarnings("deprecation")
public class ItemFuelRod extends Item implements IReactorComponent, IElementItem {

    /** Verbrauchte Takte. */
    static final String USED = "milifiUsed";

    /** Aufgehobener Bruchteil der Hitze. */
    static final String HEAT_REST = "milifiHeatRest";

    private final Item depleted;

    /** Zellen: 1 einfach, 2 doppelt, 4 vierfach. */
    private final int cells;

    /** Registry-Name, Sprachschluessel, Teil der Bildnamen: fuel_rod, dual_fuel_rod, quad_fuel_rod. */
    private final String id;

    public ItemFuelRod(Item depleted, int cells) {
        this.depleted = depleted;
        this.cells = cells;
        this.id = id(cells);
        setHasSubtypes(true);
        setMaxDamage(0);
        setMaxStackSize(64);
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, this.id));
        setUnlocalizedName(Milchmann77Constants.MODID + "." + this.id);
        setCreativeTab(ElementTab.TAB);
    }

    /** fuel_rod, dual_fuel_rod, quad_fuel_rod. */
    public static String id(int cells) {
        return cells == 4 ? "quad_fuel_rod" : cells == 2 ? "dual_fuel_rod" : "fuel_rod";
    }

    public int cells() {
        return cells;
    }

    public String id() {
        return id;
    }

    /** Pulse, die der Stab sich je Zelle selbst gibt: 1 + Zellen / 2. */
    public static int selfPulses(int cells) {
        return 1 + cells / 2;
    }

    public static FuelRods.Rod rod(ItemStack stack) {
        return FuelRods.byMeta(stack.getMetadata());
    }

    /** Der aufgebrauchte Stab desselben Elements. */
    public ItemStack depleted(FuelRods.Rod rod) {
        return new ItemStack(this.depleted, 1, rod.element.z);
    }

    public static int used(ItemStack stack) {
        NBTTagCompound nbt = stack.getTagCompound();
        return nbt == null ? 0 : Math.max(0, nbt.getInteger(USED));
    }

    static void setUsed(ItemStack stack, int used) {
        tag(stack).setInteger(USED, used);
    }

    private static NBTTagCompound tag(ItemStack stack) {
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    // ------------------------------------------------------------------
    // Reaktor
    // ------------------------------------------------------------------

    @Override
    public void processChamber(ItemStack stack, IReactor reactor, int x, int y, boolean heatRun) {
        FuelRods.Rod rod = rod(stack);
        if (rod == null || !reactor.produceEnergy()) {
            return;
        }
        int self = selfPulses(cells);
        if (!heatRun) {
            for (int cell = 0; cell < cells; cell++) {
                for (int i = 0; i < self; i++) {
                    acceptUraniumPulse(stack, reactor, stack, x, y, x, y, false);
                }
                pulse(reactor, x - 1, y, stack, x, y, false);
                pulse(reactor, x + 1, y, stack, x, y, false);
                pulse(reactor, x, y - 1, stack, x, y, false);
                pulse(reactor, x, y + 1, stack, x, y, false);
            }
            int used = used(stack);
            if (used >= rod.durability - 1) {
                reactor.setItemAt(x, y, depleted(rod));
            } else {
                setUsed(stack, used + 1);
            }
            return;
        }
        for (int cell = 0; cell < cells; cell++) {
            int pulses = self + pulse(reactor, x - 1, y, stack, x, y, true)
                    + pulse(reactor, x + 1, y, stack, x, y, true) + pulse(reactor, x, y - 1, stack, x, y, true)
                    + pulse(reactor, x, y + 1, stack, x, y, true);
            int heat = heat(stack, rod, (pulses * pulses + pulses) / 2 * 4);
            Queue<Neighbour> acceptors = new ArrayDeque<Neighbour>();
            acceptor(reactor, x - 1, y, acceptors);
            acceptor(reactor, x + 1, y, acceptors);
            acceptor(reactor, x, y - 1, acceptors);
            acceptor(reactor, x, y + 1, acceptors);
            while (!acceptors.isEmpty() && heat > 0) {
                int share = heat / acceptors.size();
                heat -= share;
                Neighbour n = acceptors.remove();
                heat += ((IReactorComponent) n.stack.getItem()).alterHeat(n.stack, reactor, n.x, n.y, share);
            }
            if (heat > 0) {
                reactor.addHeat(heat);
            }
        }
    }

    /**
     * Die Hitze dieses Takts: die des Uranstabs mal output. Was hinter dem
     * Komma bleibt, kommt zum naechsten Takt dazu - so macht Thorium im Mittel
     * genau 1,25 je Takt und nicht 1.
     */
    static int heat(ItemStack stack, FuelRods.Rod rod, int uraniumHeat) {
        NBTTagCompound nbt = stack.getTagCompound();
        double exact = (double) uraniumHeat * rod.output + (nbt == null ? 0.0 : nbt.getDouble(HEAT_REST));
        double whole = Math.floor(exact);
        double rest = exact - whole;
        if (rest > 0.0 || nbt != null && nbt.hasKey(HEAT_REST)) {
            tag(stack).setDouble(HEAT_REST, rest);
        }
        return whole >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) whole;
    }

    /** Wie checkPulseable bei IC2: 1, wenn der Nachbar den Puls annimmt. */
    private static int pulse(IReactor reactor, int x, int y, ItemStack source, int sourceX, int sourceY,
                             boolean heatRun) {
        ItemStack other = reactor.getItemAt(x, y);
        if (other != null && other.getItem() instanceof IReactorComponent && ((IReactorComponent) other.getItem())
                .acceptUraniumPulse(other, reactor, source, x, y, sourceX, sourceY, heatRun)) {
            return 1;
        }
        return 0;
    }

    private static void acceptor(IReactor reactor, int x, int y, Queue<Neighbour> into) {
        ItemStack other = reactor.getItemAt(x, y);
        if (other != null && other.getItem() instanceof IReactorComponent
                && ((IReactorComponent) other.getItem()).canStoreHeat(other, reactor, x, y)) {
            into.add(new Neighbour(other, x, y));
        }
    }

    private static final class Neighbour {
        final ItemStack stack;
        final int x;
        final int y;

        Neighbour(ItemStack stack, int x, int y) {
            this.stack = stack;
            this.x = x;
            this.y = y;
        }
    }

    @Override
    public boolean acceptUraniumPulse(ItemStack stack, IReactor reactor, ItemStack pulsingStack, int youX, int youY,
                                      int pulseX, int pulseY, boolean heatrun) {
        FuelRods.Rod rod = rod(stack);
        if (rod == null) {
            return false;
        }
        if (!heatrun) {
            reactor.addOutput(rod.output);
        }
        return true;
    }

    @Override
    public boolean canStoreHeat(ItemStack stack, IReactor reactor, int x, int y) {
        return false;
    }

    @Override
    public int getMaxHeat(ItemStack stack, IReactor reactor, int x, int y) {
        return 0;
    }

    @Override
    public int getCurrentHeat(ItemStack stack, IReactor reactor, int x, int y) {
        return 0;
    }

    @Override
    public int alterHeat(ItemStack stack, IReactor reactor, int x, int y, int heat) {
        return heat;
    }

    /** Wie die Uranstaebe von IC2: 2 je Zelle. */
    @Override
    public float influenceExplosion(ItemStack stack, IReactor reactor) {
        return 2.0F * cells;
    }

    @Override
    public boolean canBePlacedIn(ItemStack stack, IReactor reactor) {
        return true;
    }

    // ------------------------------------------------------------------
    // Gegenstand
    // ------------------------------------------------------------------

    @Override
    public Element element(ItemStack stack) {
        FuelRods.Rod rod = rod(stack);
        return rod == null ? null : rod.element;
    }

    @Override
    public ElementForm form(ItemStack stack) {
        return ElementForm.INGOT;
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab)) {
            return;
        }
        for (FuelRods.Rod rod : FuelRods.all()) {
            items.add(new ItemStack(this, 1, rod.element.z));
        }
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getUnlocalizedName(stack) : getUnlocalizedName() + "." + e.key();
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        Element e = element(stack);
        return e == null ? super.getItemStackDisplayName(stack) : ItemNuclearPart.display(id, e);
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return used(stack) > 0;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        FuelRods.Rod rod = rod(stack);
        return rod == null ? 0.0 : Math.min(1.0, (double) used(stack) / rod.durability);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World world, List<String> tooltip, ITooltipFlag flag) {
        FuelRods.Rod rod = rod(stack);
        if (rod != null) {
            tooltip.addAll(FuelRodText.lines(rod, cells, used(stack), NuclearConfig.nuclear()));
        }
    }
}
