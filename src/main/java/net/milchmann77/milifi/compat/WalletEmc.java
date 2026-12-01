package net.milchmann77.milifi.compat;

import java.util.Iterator;

import org.apache.logging.log4j.LogManager;

import moze_intel.projecte.api.event.EMCRemapEvent;
import moze_intel.projecte.emc.EMCMapper;
import moze_intel.projecte.emc.SimpleStack;
import net.milchmann77.milifi.init.MilifiItems;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Die Geldboerse hat nie einen EMC-Wert.
 *
 * Ohne EMC nimmt ProjectE sie nirgends an: kein Relais, kein Kondensator, kein
 * Transmutationstisch kann sie verschlingen - auch nicht die von ProjectEX.
 * Ein Fremder koennte sonst die Boerse eines anderen samt Inhalt einfach in
 * ein Relais werfen.
 *
 * ProjectE rechnet den Wert selbst aus den Rezepten aus (Leder, Faden,
 * Goldnugget) und koennte ihn auch aus pregenerated_emc.json oder
 * custom_emc.json holen. Deshalb wird er nach jeder Berechnung entfernt -
 * EMCRemapEvent kommt beim Serverstart und nach /projecte reloadEMC, immer
 * bevor ProjectE die Werte an die Spieler schickt. Spaet, damit auch Mods, die
 * im selben Ereignis Werte eintragen (wie milifi selbst, siehe MatterEmc),
 * schon fertig sind.
 *
 * WICHTIG: Nur registrieren, wenn ProjectE geladen ist und es die Geldboerse gibt.
 */
public final class WalletEmc {

    private WalletEmc() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(WalletEmc.class);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRemap(EMCRemapEvent event) {
        ResourceLocation wallet = MilifiItems.wallet.getRegistryName();
        if (wallet == null) {
            return;
        }
        try {
            int removed = 0;
            for (Iterator<SimpleStack> it = EMCMapper.emc.keySet().iterator(); it.hasNext();) {
                if (wallet.equals(it.next().id)) {
                    it.remove();
                    removed++;
                }
            }
            if (removed > 0) {
                LogManager.getLogger("milifi").info(
                        "EMC: Die Geldboerse hatte einen EMC-Wert - entfernt, sie bleibt ohne.");
            }
        } catch (RuntimeException | LinkageError e) {
            // Innereien von ProjectE koennen sich aendern - dann lieber eine Warnung als ein Absturz.
            LogManager.getLogger("milifi").warn("EMC: Der Wert der Geldboerse liess sich nicht entfernen.", e);
        }
    }
}
