package net.milchmann77.milifi.element;

import java.util.EnumSet;
import java.util.Set;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;

/**
 * Erz eines Elements - nur fuer die, die in echt als Erz vorkommen. Abbau mit
 * der Steinspitzhacke bei weichen Erzmineralen (Mohs unter 5: Borax, Kalisalz,
 * Calcit, Molybdaenglanz, Antimonglanz, Bastnaesit ...), sonst mit der eisernen.
 */
public class BlockElementOre extends BlockElement {

    static final Set<Element> SOFT = EnumSet.of(Element.BORON, Element.PHOSPHORUS, Element.POTASSIUM,
            Element.CALCIUM, Element.VANADIUM, Element.STRONTIUM, Element.MOLYBDENUM, Element.ANTIMONY,
            Element.BARIUM, Element.CERIUM, Element.SODIUM, Element.MAGNESIUM, Element.ALUMINUM, Element.SULFUR,
            Element.COPPER, Element.ZINC, Element.TIN, Element.LEAD, Element.NICKEL);

    public BlockElementOre(int group) {
        super(Material.ROCK, ElementForm.ORE, group);
        setHardness(3.0F);
        setResistance(5.0F);
        setSoundType(SoundType.STONE);
        for (int meta = 0; meta < 16; meta++) {
            Element e = element(meta);
            setHarvestLevel("pickaxe", e != null && SOFT.contains(e) ? 1 : 2, getStateFromMeta(meta));
        }
    }
}
