package net.milchmann77.milifi.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.silvercatcher.reforged.ReforgedReferences;
import org.silvercatcher.reforged.items.weapons.ItemBoomerang;
import org.silvercatcher.reforged.material.MaterialDefinition;
import org.silvercatcher.reforged.material.MaterialManager;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.item.matter.MatterTab;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.EnumHelper;

/**
 * Ein Bumerang aus Materie: Reforgeds ItemBoomerang mit eigenem Werkstoff.
 *
 * Reforged richtet seinen Bumerang ganz nach dem Werkstoff (ToolMaterial)
 * und dessen MaterialDefinition aus - Name, Haltbarkeit, Schaden beim Wurf
 * und im Nahkampf, und ueber MaterialManager.addOthers auch das Bild des
 * fliegenden Bumerangs. Jede Stufe bekommt deshalb einen eigenen Werkstoff;
 * alles andere ist Reforgeds Bumerang, unveraendert.
 *
 * Unzerstoerbar wie die Materie-Werkzeuge von ProjectE. Haltbarkeit hat er
 * trotzdem: Reforged nimmt den zurueckkehrenden Bumerang nur wieder auf,
 * solange er Haltbarkeit uebrig hat - mit 0 gaelte er als zerbrochen.
 */
public class ItemMatterBoomerang extends ItemBoomerang {

    /** Haltbarkeit des Werkstoffs (Reforged nimmt davon 80 %). Verbraucht wird sie nie. */
    static final int MAX_USES = 1561;

    /** Woraus die Werkstoffe entstehen. Im Spiel ueber EnumHelper. */
    interface Materials {
        Item.ToolMaterial create(String name, float damage);
    }

    static final Materials ENUM_HELPER = new Materials() {
        @Override
        public Item.ToolMaterial create(String name, float damage) {
            // Abbaustufe und Effizienz braucht ein Bumerang nicht, Verzaubern
            // am Tisch auch nicht - Zielsucher kommt wie bei Reforged ueber ein Rezept.
            return EnumHelper.addToolMaterial(name, 0, MAX_USES, 1.0F, damage, 0);
        }
    };

    ItemMatterBoomerang(Item.ToolMaterial material, String id) {
        super(material, true);
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, id + "_boomerang"));
        // Reforged legt seine Waffen in den eigenen Reiter - diese gehoeren
        // zur uebrigen Materie-Ausruestung.
        setCreativeTab(MatterTab.TAB);
    }

    static List<Item> createAll() {
        return createAll(ENUM_HELPER);
    }

    static List<Item> createAll(Materials materials) {
        List<Item> items = new ArrayList<Item>();
        if (!ReforgedReferences.GlobalValues.BOOMERANG) {
            LogManager.getLogger("milifi").info(
                    "In der Config von Reforged sind die Bumerangs abgeschaltet - die Materie-Bumerangs damit auch.");
            return items;
        }
        for (MatterBoomerangs.Stage stage : MatterBoomerangs.STAGES) {
            Item.ToolMaterial material = materials.create(
                    "MILIFI_" + stage.id.toUpperCase(Locale.ROOT) + "_BOOMERANG", stage.materialDamage());
            // Vor dem Bumerang: dessen Konstruktor holt sich die Definition.
            MaterialManager.addMaterialDefinition(material, new MaterialDefinition(stage.id, material));
            ItemMatterBoomerang boomerang = new ItemMatterBoomerang(material, stage.id);
            // Das Bild des fliegenden Bumerangs. Ohne diesen Eintrag zeichnet
            // Reforged jeden fremden Werkstoff als Holzbumerang.
            MaterialManager.addOthers(material,
                    new ResourceLocation[] {new ResourceLocation(Milchmann77Constants.MODID,
                            "textures/entity/" + stage.id + "_boomerang.png")},
                    new Item[] {boomerang});
            items.add(boomerang);
        }
        return items;
    }
}
