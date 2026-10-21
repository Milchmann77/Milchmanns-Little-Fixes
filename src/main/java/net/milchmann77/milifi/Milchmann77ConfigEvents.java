package net.milchmann77.milifi;

import net.milchmann77.milifi.needs.DrinkRegistry;
import net.milchmann77.milifi.needs.FoodRegistry;
import net.milchmann77.milifi.needs.ToiletRegistry;
import net.milchmann77.milifi.needs.WipeRegistry;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Uebernimmt Aenderungen aus dem Mod-Options-Menue sofort.
 *
 * Forge schreibt die neuen Werte zwar in die Config-Datei, die Felder in
 * Milchmann77ConfigHandler bleiben aber auf dem alten Stand, bis jemand
 * ConfigManager.sync aufruft - das passiert hier. Danach werden die Listen
 * neu aufgebaut, die aus der Config entstehen.
 *
 * Nur auf dem Client angemeldet: das Menue gibt es nur dort. Im Einzelspieler
 * teilen sich Client und eingebauter Server dieselben Felder, dort wirkt die
 * Aenderung damit auch auf die Spielregeln. Wer auf einem Dedicated Server die
 * Datei von Hand aendert, braucht weiterhin einen Neustart - Forge liest die
 * Datei selbst nur beim Start.
 *
 * Ein paar Werte werden ohnehin nur beim Start gelesen und bleiben bis zum
 * Neustart, wie sie sind: die Haerten von Commandbloecken und Grundgesteintuer
 * und das Abfrageintervall der Kurse.
 */
@Mod.EventBusSubscriber(modid = Milchmann77Constants.MODID, value = Side.CLIENT)
public final class Milchmann77ConfigEvents {

    private Milchmann77ConfigEvents() {
    }

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!Milchmann77Constants.MODID.equals(event.getModID())) {
            return;
        }

        ConfigManager.sync(Milchmann77Constants.MODID, Config.Type.INSTANCE);

        DrinkRegistry.reload();
        FoodRegistry.reload();
        ToiletRegistry.reload();
        WipeRegistry.reload();
    }
}
