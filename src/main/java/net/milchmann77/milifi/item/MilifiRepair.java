package net.milchmann77.milifi.item;

import org.apache.logging.log4j.LogManager;

import net.milchmann77.milifi.Milifi;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Womit sich milifis Werkzeuge und Ruestungen am Amboss reparieren lassen -
 * mit dem Werkstoff aus ihrem Rezept:
 *
 *   Grundgestein   Grundgestein-Pflasterstein (Extra Utilities 2), ohne die
 *                  Mod Grundgestein
 *   Feuerstein     Feuerstein
 *   Ender          Enderperle
 *   HDPE           HDPE-Pellets (Mekanism) - auch die Schneeschaufel
 *   Holz           Holzbretter jeder Sorte (Ore Dictionary plankWood)
 *   Stein          Bruchstein jeder Sorte (Ore Dictionary cobblestone)
 *
 * Iridium ist unzerstoerbar und braucht nichts. Die Materie-Werkzeuge nutzen
 * sich wie bei ProjectE nie ab.
 *
 * Minecraft fragt dafuer den Werkstoff (setRepairItem). Hacken fragt es in
 * 1.12 gar nicht - die erledigen das selbst ueber repairs(). Erst in init,
 * wenn die Gegenstaende der anderen Mods registriert sind.
 */
public final class MilifiRepair {

    private static boolean done;

    private MilifiRepair() {
    }

    public static void init() {
        if (done) {
            return;
        }
        done = true;
        ItemStack bedrock = stack("extrautils2", "decorativebedrock", 2);
        if (bedrock.isEmpty()) {
            bedrock = new ItemStack(Blocks.BEDROCK);
        }
        set(Milifi.bedrockToolMaterial, bedrock);
        set(Milifi.bedrockArmorMaterial, bedrock);
        set(Milifi.flintToolMaterial, new ItemStack(Items.FLINT));
        set(Milifi.enderToolMaterial, new ItemStack(Items.ENDER_PEARL));
        set(Milifi.plasticToolMaterial, hdpePellet());
        set(Milifi.woodArmorMaterial, new ItemStack(Blocks.PLANKS, 1, OreDictionary.WILDCARD_VALUE));
        set(Milifi.stoneArmorMaterial, new ItemStack(Blocks.COBBLESTONE));
    }

    /** Das HDPE-Pellet von Mekanism, oder leer ohne Mekanism. */
    public static ItemStack hdpePellet() {
        return stack("mekanism", "polyethene", 0);
    }

    /** Taugt repair fuer ein Werkzeug dieses Werkstoffs? Fuer Hacken, die Minecraft nicht fragt. */
    public static boolean repairs(Item.ToolMaterial material, ItemStack repair) {
        ItemStack wanted = material.getRepairItemStack();
        return !wanted.isEmpty() && OreDictionary.itemMatches(wanted, repair, false);
    }

    /** Steht repair unter diesem Namen im Ore Dictionary? */
    public static boolean isOre(ItemStack repair, String oreName) {
        if (repair.isEmpty() || !OreDictionary.doesOreNameExist(oreName)) {
            return false;
        }
        int wanted = OreDictionary.getOreID(oreName);
        for (int id : OreDictionary.getOreIDs(repair)) {
            if (id == wanted) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack stack(String modid, String name, int meta) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(modid, name));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, 1, meta);
    }

    private static void set(Item.ToolMaterial material, ItemStack stack) {
        if (stack.isEmpty() || !material.getRepairItemStack().isEmpty()) {
            return;
        }
        try {
            material.setRepairItem(stack);
        } catch (RuntimeException e) {
            LogManager.getLogger("milifi").warn("Reparatur: {} laesst sich nicht setzen.", material, e);
        }
    }

    private static void set(ItemArmor.ArmorMaterial material, ItemStack stack) {
        if (stack.isEmpty() || !material.getRepairItemStack().isEmpty()) {
            return;
        }
        try {
            material.setRepairItem(stack);
        } catch (RuntimeException e) {
            LogManager.getLogger("milifi").warn("Reparatur: {} laesst sich nicht setzen.", material, e);
        }
    }
}
