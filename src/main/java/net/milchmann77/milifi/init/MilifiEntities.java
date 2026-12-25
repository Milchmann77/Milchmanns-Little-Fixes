package net.milchmann77.milifi.init;

import net.milchmann77.milifi.entity.EntityFallingSnow;
import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.entity.EntitySeat;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

/**
 * Registrierung der eigenen Entities und das Umschreiben alter Namen.
 *
 * EntityEntryBuilder statt EntityRegistry.registerModEntity, weil dafuer keine
 * Mod-Instanz gebraucht wird - Milifi hat naemlich keine.
 */
public class MilifiEntities {

    @SubscribeEvent
    public static void register(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(EntityEntryBuilder.<EntityPoop>create()
                .entity(EntityPoop.class)
                .id(new ResourceLocation("milifi", "poop"), 0)
                .name("milifi.poop")
                .tracker(64, 20, false)   // keine Geschwindigkeitspakete noetig
                .build());

        // Der unsichtbare Sitz fuer die Toilette. Er muss trotzdem beim Client
        // ankommen, sonst sitzt der Spieler dort nur auf dem Server.
        event.getRegistry().register(EntityEntryBuilder.<EntitySeat>create()
                .entity(EntitySeat.class)
                .id(new ResourceLocation("milifi", "seat"), 1)
                .name("milifi.seat")
                .tracker(64, 20, false)
                .build());

        // Fallender Schnee (util/SnowGravity). Verfolgt wie Minecrafts fallender
        // Block: weit sichtbar, mit Geschwindigkeit, damit er beim Client nicht ruckelt.
        event.getRegistry().register(EntityEntryBuilder.<EntityFallingSnow>create()
                .entity(EntityFallingSnow.class)
                .id(new ResourceLocation("milifi", "falling_snow"), 2)
                .name("milifi.falling_snow")
                .tracker(160, 20, true)
                .build());
    }

    /**
     * Aus milifi:dog_poop wird milifi:poop.
     *
     * Ohne das hier waeren alle Haeufchen, die schon in Kisten und Inventaren
     * liegen, beim naechsten Weltstart verschwunden - Minecraft wirft
     * Gegenstaende weg, deren Registry-Name es nicht mehr gibt.
     */
    @SubscribeEvent
    public static void remapItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getAllMappings()) {
            if (!"milifi".equals(mapping.key.getResourceDomain())) {
                continue;
            }
            if ("dog_poop".equals(mapping.key.getResourcePath())) {
                mapping.remap(MilifiItems.poop);
            }
        }
    }
}
