package net.milchmann77.milifi.item;

import java.util.List;

import buildcraft.api.items.IList;
import cofh.api.item.ISpecialFilterItem;
import net.milchmann77.milifi.Milifi;
import net.milchmann77.milifi.util.AllOres;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;

/**
 * Die Erzfilter fuer Thermal Dynamics: ins Filterfeld eines Servos, Filters
 * oder Retrievers gelegt, stehen sie fuer eine ganze Gruppe von Erzen - zum
 * Aussortieren fuer Mekanisms Fuenffach-Verarbeitung:
 *
 *   Typ 1 (mekanism_ore_filter)  die sieben Erze, die Mekanism fuenffach
 *                                verarbeitet: oreIron, oreGold, oreOsmium,
 *                                oreCopper, oreTin, oreSilver, oreLead
 *   Typ 2 (ore_filter)           alle anderen Erze (siehe AllOres)
 *
 * Thermal Dynamics schaut bei jedem Gegenstand im Filterfeld, ob er die
 * Schnittstelle ISpecialFilterItem von CoFH Core hat. Hat er sie, entscheidet
 * er selbst, was passt. Mit Whitelist kommen so nur diese Erze durch, mit
 * Blacklist alles andere. "Ore Dictionary" braucht es dafuer nicht; die
 * Erzfilter gehen deshalb in jedem Servo, auch im einfachsten.
 *
 * Der fruehere Erzfilter fuer alle Erze ist jetzt Typ 2 - wer ihn schon in
 * Servos liegen hat, sortiert damit kuenftig die Mekanism-Erze aus.
 *
 * Sie selbst haben keinen OreDict-Namen. Sie zaehlen in keinem Rezept als Erz,
 * und ein Filter mit Kupfererz und "Ore Dictionary" laesst weiter nur
 * oreCopper durch.
 *
 * BuildCraft: Seine Rohre fragen bei jedem Filterplatz, ob der Gegenstand
 * dort die Schnittstelle IList hat (wie BuildCrafts eigene Liste) - dann
 * entscheidet der (matches), was passt. Im diamantenen Transportrohr gehen die
 * Erze so in die Richtung der Reihe, in der der Filter liegt; das hoelzerne
 * Diamant- und das Emzuli-Transportrohr ziehen nur diese Erze heraus (bzw. mit
 * Blacklist alles andere).
 *
 * Ohne CoFH Core bzw. BuildCraft nimmt FML die Schnittstelle wieder heraus
 * (@Optional.Interface). Registriert werden die Erzfilter ohnehin nur mit
 * Thermal Dynamics, siehe MilifiItems.
 */
@Optional.InterfaceList({
        @Optional.Interface(iface = "cofh.api.item.ISpecialFilterItem", modid = "cofhcore"),
        @Optional.Interface(iface = "buildcraft.api.items.IList", modid = "buildcraftapi_items") })
public class ItemOreFilter extends Item implements ISpecialFilterItem, IList {

    public enum Kind {
        /** Typ 1: die Erze fuer Mekanisms Fuenffach-Verarbeitung. */
        MEKANISM,
        /** Typ 2: alle anderen Erze. */
        OTHER
    }

    private final Kind kind;

    public ItemOreFilter(Kind kind) {
        this.kind = kind;
        setCreativeTab(CreativeTabs.MISC);
    }

    public Kind kind() {
        return kind;
    }

    /** Laesst dieser Filter den Gegenstand durch (bei Whitelist)? */
    public boolean matches(ItemStack stack) {
        return kind == Kind.MEKANISM ? AllOres.isMekanismOre(stack) : AllOres.isOtherOre(stack);
    }

    /** Thermal Dynamics fragt hier fuer jeden Gegenstand, der am Filter vorbei will. */
    @Override
    public boolean matchesItem(ItemStack filter, ItemStack stack) {
        return matches(stack);
    }

    /** BuildCraft fragt hier fuer jeden Gegenstand, der an einem Filterplatz vorbei will. */
    @Override
    public boolean matches(ItemStack filter, ItemStack stack) {
        return !stack.isEmpty() && matches(stack);
    }

    /** Fuer BuildCraft: eine Liste hat einen Namen, den man aendern kann - ein Erzfilter nicht. */
    @Override
    public String getName(ItemStack stack) {
        return stack.getDisplayName();
    }

    @Override
    public boolean setName(ItemStack stack, String name) {
        return false;
    }

    @Override
    public void addInformation(ItemStack stack, World world, List<String> list, ITooltipFlag flag) {
        list.add("\u00a77" + Milifi.localize(getUnlocalizedName() + ".tooltip.ores"));
        list.add("\u00a77\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line1"));
        list.add("\u00a77\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line2"));
        if (Loader.isModLoaded("buildcrafttransport")) {
            list.add("\u00a77\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip.line3"));
        }
    }
}
