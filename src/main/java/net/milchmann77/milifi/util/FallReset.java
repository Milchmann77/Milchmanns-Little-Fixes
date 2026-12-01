package net.milchmann77.milifi.util;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;

/**
 * Kein Fallschaden mehr, weil der Server kurz gehangen hat, waehrend jemand
 * eine Leiter hinunter oder durchs Wasser nach unten unterwegs war.
 *
 * Der Server zaehlt den Fall eines Spielers aus jeder Bewegung, die dessen
 * Spiel meldet (EntityPlayerMP.handleFalling, aufgerufen aus
 * NetHandlerPlayServer.processPlayer). Zurueckgesetzt wird er auf Leitern und
 * im Wasser aber nur einmal pro Tick (EntityLivingBase.travel und
 * Entity.handleWaterMovement). Normal kommt eine Bewegung pro Tick, dann
 * stimmt das. Haengt der Server, sammeln sich die Bewegungen und werden alle
 * auf einmal gezaehlt, bevor der naechste Tick zuruecksetzt - die ganze Strecke
 * die Leiter hinunter wird zu einem einzigen Fall, und unten ist man tot. Mit
 * Quarks schnellem Abstieg (nach unten schauen) ist die Strecke pro Sekunde
 * mehr als doppelt so lang, darum trifft es dort fast jedes Mal.
 *
 * core/FallDamageTransformer haengt beforeFalling an den Anfang von
 * handleFalling: Steht der Spieler bei dieser Bewegung auf einer Leiter (auch
 * Ranken, Gerueste ...) oder im Wasser, faengt sein Fall dort neu an - wie
 * ohne die Verzoegerung. Wer von einer Leiter in die Tiefe springt, faellt
 * weiter ganz normal.
 */
public final class FallReset {

    private FallReset() {
    }

    /** Vor jeder gemeldeten Bewegung, die Position ist schon die neue. */
    public static void beforeFalling(EntityLivingBase entity) {
        if (!Milchmann77ConfigHandler.fallResetPerMovement || entity.fallDistance <= 0.0F) {
            return;
        }
        if (entity.isOnLadder() || inWater(entity)) {
            entity.fallDistance = 0.0F;
        }
    }

    /** Dieselbe Box, mit der Entity.handleWaterMovement nach Wasser sucht. */
    private static boolean inWater(EntityLivingBase entity) {
        return entity.world.isMaterialInBB(
                entity.getEntityBoundingBox().grow(0.0D, -0.4000000059604645D, 0.0D).shrink(0.001D), Material.WATER);
    }
}
