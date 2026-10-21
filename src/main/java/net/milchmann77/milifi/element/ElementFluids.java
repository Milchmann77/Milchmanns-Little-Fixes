package net.milchmann77.milifi.element;

import java.util.EnumMap;
import java.util.Map;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * Gase und Fluessigkeiten - Neon, Fluor, Brom, Radon ... - gibt es nur als
 * Fluessigkeit in Tanks und Eimern, nie als Block in der Welt und nie als Erz.
 * Angelegt nur, wenn das Element fehlt.
 */
public final class ElementFluids {

    public static final ResourceLocation GAS_STILL = new ResourceLocation(Milchmann77Constants.MODID, "blocks/element_gas_still");
    public static final ResourceLocation GAS_FLOW = new ResourceLocation(Milchmann77Constants.MODID, "blocks/element_gas_flow");
    public static final ResourceLocation LIQUID_STILL = new ResourceLocation(Milchmann77Constants.MODID, "blocks/element_liquid_still");
    public static final ResourceLocation LIQUID_FLOW = new ResourceLocation(Milchmann77Constants.MODID, "blocks/element_liquid_flow");

    /** Dichte in kg/m3 bei Normalbedingungen, Brom und Quecksilber als Fluessigkeit. */
    private static final Map<Element, Integer> DENSITY = new EnumMap<Element, Integer>(Element.class);

    private static final Map<Element, Fluid> FLUIDS = new EnumMap<Element, Fluid>(Element.class);

    static {
        density(Element.HYDROGEN, 0.09);
        density(Element.HELIUM, 0.18);
        density(Element.NITROGEN, 1.25);
        density(Element.OXYGEN, 1.43);
        density(Element.FLUORINE, 1.7);
        density(Element.NEON, 0.9);
        density(Element.CHLORINE, 3.2);
        density(Element.ARGON, 1.78);
        density(Element.KRYPTON, 3.75);
        density(Element.XENON, 5.9);
        density(Element.RADON, 9.73);
        density(Element.OGANESSON, 13.6);
        density(Element.BROMINE, 3103);
        density(Element.MERCURY, 13534);
        density(Element.COPERNICIUM, 14000);
    }

    private ElementFluids() {
    }

    /**
     * Forge rechnet in ganzen kg/m3, Wasser 1000. Gase leichter als Luft (1,2)
     * bekommen eine negative Dichte - so steigen sie, wo eine Mod damit rechnet.
     */
    private static void density(Element e, double kgPerCubicMetre) {
        int value;
        if (e.phase == Element.Phase.GAS) {
            value = kgPerCubicMetre < 1.2 ? -1 : (int) Math.max(1, Math.round(kgPerCubicMetre));
        } else {
            value = (int) Math.round(kgPerCubicMetre);
        }
        DENSITY.put(e, value);
    }

    /** Die Fluessigkeit des Elements, wenn milifi sie angelegt hat. */
    public static Fluid fluid(Element e) {
        return FLUIDS.get(e);
    }

    /** Die Fluessigkeit, wie milifi sie anlegt - noch nicht angemeldet. */
    public static Fluid create(Element e) {
        boolean gas = e.phase == Element.Phase.GAS;
        int alpha = gas ? 0x99 : 0xFF;
        Fluid fluid = new Fluid(e.key(), gas ? GAS_STILL : LIQUID_STILL, gas ? GAS_FLOW : LIQUID_FLOW,
                (alpha << 24) | (e.color & 0xFFFFFF));
        fluid.setUnlocalizedName(Milchmann77Constants.MODID + "." + e.key());
        fluid.setGaseous(gas);
        Integer density = DENSITY.get(e);
        fluid.setDensity(density != null ? density : gas ? 1 : 3000);
        fluid.setViscosity(gas ? 100 : 1500);
        fluid.setTemperature(293);
        return fluid;
    }

    /** Legt die Fluessigkeit an und gibt ihr einen Eimer. */
    static Fluid register(Element e) {
        Fluid fluid = create(e);
        if (!FluidRegistry.registerFluid(fluid)) {
            // Gibt es schon unter dem Namen - dann gilt die vorhandene.
            fluid = FluidRegistry.getFluid(e.key());
        }
        FluidRegistry.addBucketForFluid(fluid);
        FLUIDS.put(e, fluid);
        return fluid;
    }
}
