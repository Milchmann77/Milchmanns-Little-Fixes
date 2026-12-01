package net.milchmann77.milifi.compat.ic2;

import ic2.api.reactor.IBaseReactorComponent;
import ic2.api.reactor.IReactor;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementForm;
import net.milchmann77.milifi.element.ElementNames;
import net.milchmann77.milifi.element.ElementTab;
import net.milchmann77.milifi.element.IElementItem;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;

/**
 * Was zu den Brennstaeben gehoert, ein Item je Art, die Metadaten sind die
 * Ordnungszahl wie bei milifi:element_ingot:
 *
 *   depleted_fuel_rod  Brennstab (Erschoepftes Thorium) - kommt aus dem Reaktor,
 *                      geht in die Thermal Centrifuge; dazu doppelt und
 *                      vierfach (depleted_dual_fuel_rod, depleted_quad_fuel_rod)
 *   nuclear_fuel       Thorium-Kernbrennstoff - wie der MOX-Kernbrennstoff von
 *                      IC2, kommt mit dem leeren Brennstab in die Canning Machine
 *   small_pile         Kleines Haeufchen Technetium - was die Wiederaufbereitung
 *                      neu hervorbringt, neun ergeben einen Staub
 *
 * Alle strahlen wie ihr Element (IElementItem, siehe ElementRadiation) und
 * tragen dessen Symbol im Tooltip.
 *
 * Fuer den Reaktor wie die Kernstoffe von IC2 (ItemNuclearResource): ein
 * IBaseReactorComponent, das man nicht hineinlegen kann - aber was schon drin
 * ist, bleibt drin. Sonst wirft der Reaktor jeden Takt alles hinaus, was keine
 * Reaktor-Komponente ist, also auch den aufgebrauchten Stab, der gerade an der
 * Stelle des Brennstabs gelandet ist.
 */
@SuppressWarnings("deprecation")
public class ItemNuclearPart extends Item implements IElementItem, IBaseReactorComponent {

    public enum Kind {
        DEPLETED("depleted_fuel_rod", ElementForm.INGOT),
        DEPLETED_DUAL("depleted_dual_fuel_rod", ElementForm.INGOT),
        DEPLETED_QUAD("depleted_quad_fuel_rod", ElementForm.INGOT),
        FUEL("nuclear_fuel", ElementForm.INGOT),
        SMALL_PILE("small_pile", ElementForm.DUST);

        /** Registry-Name, Sprachschluessel, Teil der Bildnamen. */
        public final String id;

        /** Wie stark es strahlt: wie ein Barren oder wie ein Staub. */
        final ElementForm form;

        Kind(String id, ElementForm form) {
            this.id = id;
            this.form = form;
        }
    }

    private final Kind kind;

    public ItemNuclearPart(Kind kind) {
        this.kind = kind;
        setHasSubtypes(true);
        setMaxDamage(0);
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, kind.id));
        setUnlocalizedName(Milchmann77Constants.MODID + "." + kind.id);
        setCreativeTab(ElementTab.TAB);
    }

    public Kind kind() {
        return this.kind;
    }

    /** Gibt es das Element in dieser Art? */
    public boolean has(Element e) {
        if (e == null) {
            return false;
        }
        return this.kind == Kind.SMALL_PILE ? FuelRods.smallPiles().contains(e) : FuelRods.of(e) != null;
    }

    @Override
    public Element element(ItemStack stack) {
        Element e = Element.byZ(stack.getMetadata());
        return has(e) ? e : null;
    }

    @Override
    public ElementForm form(ItemStack stack) {
        return this.kind.form;
    }

    /** Wie bei IC2: nicht von Hand in den Reaktor, aber drin bleiben darf es. */
    @Override
    public boolean canBePlacedIn(ItemStack stack, IReactor reactor) {
        return false;
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab)) {
            return;
        }
        for (Element e : Element.values()) {
            if (has(e)) {
                items.add(new ItemStack(this, 1, e.z));
            }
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
        return e == null ? super.getItemStackDisplayName(stack) : display(this.kind.id, e);
    }

    /** "Brennstab (Erschoepftes Thorium)": Muster milifi.nuclear.<art> mit dem Namen des Elements. */
    static String display(String kind, Element e) {
        String name = net.minecraft.util.text.translation.I18n.translateToLocal(ElementNames.nameKey(e));
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(
                Milchmann77Constants.MODID + ".nuclear." + kind, name).trim();
    }
}
