package net.milchmann77.milifi.compat;

import java.lang.reflect.Method;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import cam72cam.mod.world.World;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Universal Mod Core (Grundlage von Immersive Railroading) fuehrt je Welt eine eigene Liste ihrer
 * Entities und fuellt sie ueber einen Welt-Lauscher (onEntityAdded/onEntityRemoved).
 * BetterPortals reisst diese Liste auseinander: Es tauscht fuer seine Portal-Ansichten den Spieler
 * dauernd zwischen den Client-Welten, und der Spieler und die Kamera-Spieler der Ansichten tragen
 * dieselbe UUID. Danach fehlt der Spieler oft in der Liste seiner Welt (latest.log vom 7.12.2026:
 * nach jedem Wechsel der Hauptansicht "Adding entity that was not wrapped correctly" fuer den
 * eigenen Spieler). Universal Mod Core holt das nur fuer die Welt des Spielers nach, und nur
 * jede Sekunde - fuer die Welt hinter dem Portal nie.
 *
 * MinecraftClient.getPlayer verlaesst sich aber darauf, dass der Spieler drin ist:
 * World.get(spieler.world).getEntity(spieler).asPlayer() - mit null: Absturz "Ticking entity"
 * (Bericht vom 7.12.2026, 17:03): Eine Handdraisine fuhr ins Portal, BetterPortals liess sie in
 * der Nether-Ansicht weiterlaufen, sie spielte ein Geraeusch, ClientSound fragte nach dem Spieler.
 *
 * core/UmcWorldTransformer leitet deshalb jedes Ergebnis von World.getEntity(Entity) hier durch.
 * Fehlt ein Spieler, der in dieser Welt ist, traegt found ihn nach, wie es Universal Mod Core
 * selbst tut (onEntityAdded), und gibt ihn zurueck. Klappt das nicht (eine andere Entity hat
 * schon seine Nummer) oder ist er gar nicht in dieser Welt, bekommt der Aufrufer eine Huelle
 * nur fuer diesen Aufruf. Alles andere bleibt wie bisher, auch null fuer andere Entities.
 */
public final class UmcEntities {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final int MAX_LOGS = 10;
    private static Method added;
    private static boolean broken;
    private static int logs;

    private UmcEntities() {
    }

    /** Statt "return result" in World.getEntity(net.minecraft.entity.Entity). */
    public static Entity found(Entity result, World world, net.minecraft.entity.Entity entity) {
        if (result != null || world == null || !(entity instanceof EntityPlayer)) {
            return result;
        }
        boolean here = entity.world != null && entity.world == world.internal;
        if (here && register(world, entity)) {
            Entity again = world.getEntity(entity.getUniqueID(), Entity.class);
            if (again != null) {
                log(entity, world, "nachgetragen");
                return again;
            }
        }
        log(entity, world, here ? "Huelle fuer diesen Aufruf (Nummer belegt)" : "Huelle fuer diesen Aufruf (andere Welt)");
        return new Player((EntityPlayer) entity);
    }

    /** World.onEntityAdded(entity) - in Universal Mod Core nur im Paket sichtbar. */
    private static boolean register(World world, net.minecraft.entity.Entity entity) {
        if (broken) {
            return false;
        }
        try {
            Method method = added;
            if (method == null) {
                method = World.class.getDeclaredMethod("onEntityAdded", net.minecraft.entity.Entity.class);
                method.setAccessible(true);
                added = method;
            }
            method.invoke(world, entity);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken = true;
            LOG.warn("Universal Mod Core: World.onEntityAdded nicht erreichbar - fehlende Spieler bekommen nur eine Huelle.", e);
            return false;
        }
    }

    private static void log(net.minecraft.entity.Entity entity, World world, String what) {
        if (logs >= MAX_LOGS) {
            return;
        }
        logs++;
        try {
            LOG.info("Universal Mod Core: Spieler {} fehlte in der Entity-Liste von {} (Dimension {}, {}) - {}.{}",
                    entity.getName(), world.isClient ? "Client-Welt" : "Server-Welt", world.getId(),
                    entity.getClass().getSimpleName(), what, logs == MAX_LOGS ? " (weitere Meldungen unterdrueckt)" : "");
        } catch (RuntimeException e) {
            LOG.info("Universal Mod Core: ein Spieler fehlte in der Entity-Liste einer Welt - {}.", what);
        }
    }
}
