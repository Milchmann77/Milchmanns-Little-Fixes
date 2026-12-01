package net.milchmann77.milifi.util;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Brenndauer im Ofen nach OreDict-Namen - abgestuft wie das Gras selbst
 * (minecraft:tallgrass brennt 0,5 Items):
 *
 *   plantShortgrass    Grashalme (Biomes O' Plenty)        0,125 Items = 25 Ticks
 *   plantMediumgrass   halbhohes Gras (Biomes O' Plenty)   0,25 Items  = 50 Ticks
 *
 * Ein Item im Ofen sind 200 Ticks. Der Wert gilt ueberall, wo Minecrafts
 * Brenndauer zaehlt: im Ofen, in JEI und bei Maschinen anderer Mods, die sie
 * abfragen. Laeuft als Letztes und auch dann, wenn ein anderer Mod schon einen
 * Wert gesetzt hat - der Wert hier gilt.
 */
public final class FurnaceFuels {

    /** OreDict-Name -> Brenndauer in Ticks */
    static final Map<String, Integer> TICKS = new HashMap<String, Integer>();

    static {
        TICKS.put("plantShortgrass", 25);
        TICKS.put("plantMediumgrass", 50);
    }

    private FurnaceFuels() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBurnTime(FurnaceFuelBurnTimeEvent event) {
        int ticks = ticks(event.getItemStack());
        if (ticks >= 0) {
            event.setBurnTime(ticks);
        }
    }

    /** Die Brenndauer nach dem OreDict - -1, wenn milifi fuer das Item keine hat. */
    static int ticks(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return -1;
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            Integer ticks = TICKS.get(OreDictionary.getOreName(id));
            if (ticks != null) {
                return ticks;
            }
        }
        return -1;
    }
}
