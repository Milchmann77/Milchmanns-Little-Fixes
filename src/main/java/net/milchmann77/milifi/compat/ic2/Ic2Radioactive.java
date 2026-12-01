package net.milchmann77.milifi.compat.ic2;

import java.util.Collection;

import javax.annotation.Nullable;

import ic2.core.item.ItemMulti;
import ic2.core.item.reactor.ItemReactorUranium;
import ic2.core.item.type.IRadioactiveItemType;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementRadiation;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Was bei IC2 strahlt - dieselben Dinge, die IC2 im Inventar strahlen laesst,
 * mit derselben Dosis:
 *
 * - die Kernstoffe (ic2:nuclear: Uran, Uran-235 und -238, Plutonium, MOX, die
 *   Kleinen Haeufchen, die Pellets, die aufgebrauchten Staebe): ein ItemMulti,
 *   dessen Sorte ein IRadioactiveItemType ist - Dauer in Sekunden und
 *   Verstaerker stehen dort (Uran 60 s, Plutonium 150 s, MOX 300 s ...);
 * - die Brennstaebe, auch MOX, doppelt und vierfach: ItemReactorUranium, bei
 *   IC2 immer 10 s mit Verstaerker 100.
 *
 * Welches Element darin steckt, fuer das Symbol im Geigerzaehler (elements):
 * Uran, Plutonium - auch in den RTG-Pellets -, bei MOX beides.
 *
 * IC2 hat dafuer keine Schnittstelle, darum ueber seine eigenen Klassen - nur
 * laden, wenn IC2 da ist (siehe util/RadioactiveItems).
 */
public final class Ic2Radioactive {

    /** Was ein Brennstab von IC2 im Inventar macht (ItemReactorUranium.onUpdate: 200 Ticks, 100). */
    static final int ROD_SECONDS = 10;
    static final int ROD_AMPLIFIER = 100;

    private Ic2Radioactive() {
    }

    public static boolean is(ItemStack stack) {
        return dose(stack).any();
    }

    public static ElementRadiation.Dose dose(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof ItemReactorUranium) {
            return ElementRadiation.Dose.of(ROD_SECONDS, ROD_AMPLIFIER);
        }
        if (item instanceof ItemMulti) {
            Object type = ((ItemMulti<?>) item).getType(stack);
            if (type instanceof IRadioactiveItemType) {
                IRadioactiveItemType radioactive = (IRadioactiveItemType) type;
                return ElementRadiation.Dose.of(radioactive.getRadiationDuration(), radioactive.getRadiationAmplifier());
            }
        }
        return ElementRadiation.Dose.NONE;
    }

    /** Die Elemente darin: Uran, Plutonium, bei MOX beides - nichts, wenn es nichts Strahlendes von IC2 ist. */
    public static void elements(ItemStack stack, Collection<Element> into) {
        String name = name(stack);
        if (name == null) {
            return;
        }
        if (name.contains("mox")) {
            into.add(Element.URANIUM);
            into.add(Element.PLUTONIUM);
        } else if (name.contains("plutonium") || name.startsWith("rtg")) {
            into.add(Element.PLUTONIUM);
        } else if (name.contains("uranium")) {
            into.add(Element.URANIUM);
        }
    }

    /**
     * Wie IC2 es nennt: die Sorte der Kernstoffe (uranium_235, mox_pellet ...)
     * oder der Brennstab (dual_mox_fuel_rod ...) - null, wenn es nichts ist, was
     * bei IC2 strahlt.
     */
    @Nullable
    static String name(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof ItemReactorUranium) {
            ResourceLocation id = item.getRegistryName();
            return id == null ? null : id.getResourcePath();
        }
        if (item instanceof ItemMulti) {
            Object type = ((ItemMulti<?>) item).getType(stack);
            if (type instanceof IRadioactiveItemType) {
                return type instanceof Enum ? ((Enum<?>) type).name() : String.valueOf(type);
            }
        }
        return null;
    }
}
