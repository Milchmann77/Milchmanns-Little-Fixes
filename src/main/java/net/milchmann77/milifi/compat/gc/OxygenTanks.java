package net.milchmann77.milifi.compat.gc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.accelerator.ElementUnits;
import net.milchmann77.milifi.element.Element;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Sauerstofftanks als Forge-Fluessigkeitsbehaelter mit Sauerstoff: alle Items mit "oxygen_tank" im Registry-Namen, die
 * einen Schaden haben - im Pack die von Galacticraft, ExtraPlanets und GalaxySpace (alle von Galacticrafts
 * ItemOxygenTank abgeleitet). Rohre, Tanks und Maschinen anderer Mods (Fluid Transposer, Kompressor-Rezepte,
 * Schwerionenbeschleuniger ...) koennen sie so fuellen und leeren.
 * <p>
 * Die Menge steht im Schaden: Fassung = maxDamage, Inhalt = maxDamage - Schaden (so zeigt Galacticraft "Sauerstoff
 * uebrig"), voll ist Schaden 0. Eine Einheit ist 1 mB von Galacticrafts Fluessigkeit "oxygen": Der Sauerstoff-Kompressor
 * nimmt je 2 Einheiten Schaden weg und zieht dafuer 2 mB aus seinem Tank (FluidTankGC mit "oxygen").
 * <p>
 * Fuellen nimmt Sauerstoff an - auch, was milifi sonst als Sauerstoff kennt (ic2oxygen, liquidoxygen ...), wie der
 * Schwerionenbeschleuniger. Heraus kommt immer Galacticraft-Sauerstoff. Nur Tanks allein im Stapel (Forge-Regel).
 * Die Faehigkeit haengt an jedem Tank; ob sie gilt, fragt sie bei jedem Zugriff die Config (oxygenTankContainers).
 */
public final class OxygenTanks {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Daran erkennt man die Tanks (Alessandros Regel). */
    static final String NAME_PART = "oxygen_tank";
    static final ResourceLocation KEY = new ResourceLocation(Milchmann77Constants.MODID, "oxygen_tank_fluid");

    private static final Set<Item> TANKS = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
    @Nullable
    private static Fluid oxygen;

    /** postInit: Tanks und Sauerstoff suchen (alle Items sind dann angemeldet). */
    public static void init(Iterable<Item> items) {
        TANKS.clear();
        oxygen = ElementUnits.fluidOf(Element.OXYGEN);
        if (oxygen == null) {
            LOG.info("Sauerstofftanks: keine Fluessigkeit fuer Sauerstoff im Modpack - die Tanks bleiben, wie sie sind.");
            return;
        }
        List<String> found = new ArrayList<String>();
        for (Item item : items) {
            if (isTankItem(item)) {
                TANKS.add(item);
                found.add(item.getRegistryName() + " (" + item.getMaxDamage() + " mB)");
            }
        }
        if (!found.isEmpty()) {
            LOG.info("Sauerstofftanks: {} als Behaelter mit {}: {}", found.size(), oxygen.getName(),
                    String.join(", ", found));
        }
    }

    /** Alessandros Regel: "oxygen_tank" im Registry-Namen - und ein Schaden, in dem die Menge stehen kann. */
    static boolean isTankItem(@Nullable Item item) {
        ResourceLocation id = item == null ? null : item.getRegistryName();
        return id != null && id.getResourcePath().contains(NAME_PART) && item.getMaxDamage() > 0;
    }

    /** Ist das ein Sauerstofftank (nach init)? */
    public static boolean isTank(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && TANKS.contains(stack.getItem());
    }

    @SubscribeEvent
    public void onAttach(AttachCapabilitiesEvent<ItemStack> event) {
        if (TANKS.isEmpty()) {
            return;
        }
        ItemStack stack = event.getObject();
        if (stack != null && TANKS.contains(stack.getItem())) {
            event.addCapability(KEY, new Handler(stack));
        }
    }

    /** Fuer Tests: Tanks und Sauerstoff von Hand setzen. */
    static void set(Fluid fluid, Item... tanks) {
        TANKS.clear();
        Collections.addAll(TANKS, tanks);
        oxygen = fluid;
    }

    /** Sauerstoff oder etwas, das milifi als Sauerstoff kennt? */
    static boolean isOxygen(@Nullable FluidStack fluid) {
        return fluid != null && fluid.getFluid() != null
                && (fluid.getFluid() == oxygen || ElementUnits.of(fluid) == Element.OXYGEN);
    }

    /** Ein Tank als Behaelter: Inhalt im Schaden. */
    static final class Handler implements IFluidHandlerItem, ICapabilityProvider {

        private final ItemStack stack;

        Handler(ItemStack stack) {
            this.stack = stack;
        }

        int capacity() {
            return Math.max(0, stack.getMaxDamage());
        }

        /** maxDamage - Schaden, nie unter 0 oder ueber die Fassung. */
        int amount() {
            int capacity = capacity();
            return Math.max(0, Math.min(capacity, capacity - stack.getItemDamage()));
        }

        boolean usable() {
            return Milchmann77ConfigHandler.oxygenTankContainers && oxygen != null && stack.getCount() == 1;
        }

        @Override
        public ItemStack getContainer() {
            return stack;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            int amount = amount();
            return new IFluidTankProperties[] {
                new FluidTankProperties(amount > 0 && oxygen != null ? new FluidStack(oxygen, amount) : null,
                        capacity())};
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            if (!usable() || resource == null || resource.amount <= 0 || !isOxygen(resource)) {
                return 0;
            }
            int put = Math.min(capacity() - amount(), resource.amount);
            if (put <= 0) {
                return 0;
            }
            if (doFill) {
                stack.setItemDamage(capacity() - amount() - put);
            }
            return put;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            if (resource == null || oxygen == null || resource.getFluid() != oxygen) {
                return null;
            }
            return drain(resource.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            if (!usable() || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, amount());
            if (take <= 0) {
                return null;
            }
            if (doDrain) {
                stack.setItemDamage(capacity() - amount() + take);
            }
            return new FluidStack(oxygen, take);
        }

        @Override
        public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY
                    && Milchmann77ConfigHandler.oxygenTankContainers && oxygen != null;
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
            return hasCapability(capability, facing)
                    ? CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY.cast(this) : null;
        }
    }
}
