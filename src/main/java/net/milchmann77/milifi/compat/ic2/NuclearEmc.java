package net.milchmann77.milifi.compat.ic2;

import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import org.apache.logging.log4j.LogManager;

import moze_intel.projecte.api.event.EMCRemapEvent;
import moze_intel.projecte.emc.EMCMapper;
import moze_intel.projecte.emc.SimpleStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Kein EMC fuer den Kernbrennstoff aus Gasen und Fluessigkeiten (Radon,
 * Copernicium, Oganesson).
 *
 * Er wird mit einer vollen Zelle, einem Eimer oder einem Tank gecraftet (siehe
 * NuclearRecipes). Den Behaelter gibt das Rezept zurueck - ProjectE rechnet ihn
 * aber mit, als waere er verbraucht, und gibt dem Brennstoff so den EMC des
 * Behaelters. Richtig waere: so viel wie seine Zutaten, und die Elemente haben
 * keinen. Darum wird der Wert nach jeder Berechnung entfernt - wie bei der
 * Geldboerse (compat/WalletEmc), spaet im EMCRemapEvent, wenn ProjectE und alle
 * anderen fertig sind und bevor die Werte an die Spieler gehen.
 *
 * Nur registrieren, wenn ProjectE und IC2 da sind.
 */
public final class NuclearEmc {

    private NuclearEmc() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(NuclearEmc.class);
    }

    /** Die Metadaten der Kernbrennstoffe, die mit einem Behaelter gecraftet werden. */
    static Set<Integer> fluidFuels() {
        Set<Integer> metas = new HashSet<Integer>();
        for (FuelRods.Rod rod : FuelRods.all()) {
            if (rod.fluid()) {
                metas.add(rod.element.z);
            }
        }
        return metas;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRemap(EMCRemapEvent event) {
        if (!NuclearItems.present() || NuclearItems.fuel.getRegistryName() == null) {
            return;
        }
        try {
            int removed = remove(EMCMapper.emc.keySet(), NuclearItems.fuel.getRegistryName(), fluidFuels());
            if (removed > 0) {
                LogManager.getLogger("milifi").info(
                        "EMC: {} Kernbrennstoffe aus Gasen und Fluessigkeiten hatten den EMC ihres Behaelters - entfernt.", removed);
            }
        } catch (RuntimeException | LinkageError e) {
            // Innereien von ProjectE koennen sich aendern - dann lieber eine Warnung als ein Absturz.
            LogManager.getLogger("milifi").warn("EMC: Der Wert der Kernbrennstoffe liess sich nicht entfernen.", e);
        }
    }

    /** Entfernt die Eintraege dieses Gegenstands mit diesen Metadaten; gibt zurueck, wie viele. */
    static int remove(Collection<SimpleStack> keys, ResourceLocation id, Set<Integer> metas) {
        int removed = 0;
        for (Iterator<SimpleStack> it = keys.iterator(); it.hasNext();) {
            SimpleStack stack = it.next();
            if (id.equals(stack.id) && metas.contains(stack.damage)) {
                it.remove();
                removed++;
            }
        }
        return removed;
    }
}
