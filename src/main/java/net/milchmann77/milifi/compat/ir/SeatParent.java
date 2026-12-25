package net.milchmann77.milifi.compat.ir;

import javax.annotation.Nullable;

import cam72cam.mod.entity.SeatEntity;
import net.minecraft.entity.Entity;

/**
 * Zu welchem Fahrzeug ein Sitz von Universal Mod Core gehoert (Immersive Railroading): Der Spieler reitet
 * nicht das Fahrzeug, sondern einen SeatEntity, der es ueber seine UUID kennt. Nur aufrufen, wenn seat
 * wirklich ein SeatEntity ist (client/TopVehicles prueft den Klassennamen) - sonst braucht diese Klasse
 * Universal Mod Core nicht.
 */
public final class SeatParent {

    private SeatParent() {
    }

    /** Das Fahrzeug (Minecraft-Entity) zum Sitz seat, oder null. */
    @Nullable
    public static Entity of(Entity seat) {
        if (!(seat instanceof SeatEntity)) {
            return null;
        }
        cam72cam.mod.entity.Entity parent = ((SeatEntity) seat).getParent();
        return parent == null ? null : parent.internal;
    }
}
