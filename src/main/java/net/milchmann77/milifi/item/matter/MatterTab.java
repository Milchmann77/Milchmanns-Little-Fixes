package net.milchmann77.milifi.item.matter;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Kreativ-Tab der Materie-Werkzeuge und -Ruestungen.
 *
 * Eine eigene kleine Klasse, damit die Werkzeuge beim Bauen den Tab erreichen,
 * ohne dabei die Liste in MilifiMatterTools anzustossen, die sie gerade baut.
 */
public final class MatterTab {

    public static final CreativeTabs TAB = new CreativeTabs(Milchmann77Constants.MODID + "_matter") {
        @Override
        @SideOnly(Side.CLIENT)
        public ItemStack getTabIconItem() {
            Item star = Item.getByNameOrId(Milchmann77Constants.MODID + ":magenta_morning_star");
            return new ItemStack(star != null ? star : Items.DIAMOND_PICKAXE);
        }
    };

    private MatterTab() {
    }
}
