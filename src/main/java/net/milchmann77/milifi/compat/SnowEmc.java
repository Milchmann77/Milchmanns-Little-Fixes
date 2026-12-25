package net.milchmann77.milifi.compat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import moze_intel.projecte.api.event.EMCRemapEvent;
import moze_intel.projecte.emc.EMCMapper;
import moze_intel.projecte.emc.SimpleStack;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * ProjectE gibt einem Schneeblock 1 EMC und einem Schneeball auch 1 (aus
 * seinen Standardwerten). Gibt ein Schneeblock beim Abbauen 16 Schneebaelle,
 * waere das ein Block fuer 1 EMC, der 16 EMC einbringt. Deshalb kostet ein
 * Schneeblock nach jedem Berechnen der EMC-Werte mindestens so viel wie seine
 * Schneebaelle (siehe SnowBlockValue).
 *
 * Gesetzt wird der fertig berechnete Wert, nicht einer davor: Einen Wert ueber
 * die API ueberschreiben ProjectEs Standardwerte wieder. EMCRemapEvent kommt,
 * nachdem die Werte feststehen und bevor ProjectE sie verteilt und an die
 * Spieler schickt.
 */
public class SnowEmc {

    private static final Logger LOG = LogManager.getLogger("milifi");

    @SubscribeEvent
    public void onRemap(EMCRemapEvent event) {
        try {
            Long ball = EMCMapper.emc.get(new SimpleStack(new ItemStack(Items.SNOWBALL)));
            SimpleStack key = new SimpleStack(new ItemStack(Blocks.SNOW));
            Long block = EMCMapper.emc.get(key);
            if (ball == null || ball.longValue() <= 0 || block == null) {
                return;   // ohne Wert laesst sich der Block ohnehin nicht herstellen
            }
            long want = ball.longValue() * Milchmann77ConfigHandler.snowBlockSnowballs;
            if (block.longValue() < want) {
                EMCMapper.emc.put(key, Long.valueOf(want));
                LOG.info("Schnee: ProjectE - ein Schneeblock kostet jetzt {} statt {} EMC.", want, block);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Schnee: ProjectE nicht angepasst ({}).", String.valueOf(e));
        }
    }
}
