package net.milchmann77.milifi.compat;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

/**
 * TekTopia sucht beim Client jedes Mal, wenn der eigene Spieler eine Welt
 * betritt, seine Patreon-Lizenzdatei tango_patreon.lic
 * (LicenseTracker.onEntityJoinWorld). Fehlt sie, gibt es drei Exceptions und die
 * Zeile "Missing or invalid TekTopia licence file. (This is not a problem)".
 *
 * Ohne BetterPortals geschieht das ein- bis dreimal je Spiel. BetterPortals laesst
 * den Spieler aber fuer seine Portal-Ansichten dauernd neu in die Client-Welten
 * eintreten - am 6.12.2026 rund 80-mal pro Sekunde, fast 20.000 Zeilen in sechs
 * Minuten. core/TektopiaLicenseTransformer setzt deshalb firstJoin an den Anfang
 * der Methode: TekTopia prueft je Client-Welt und Spieler nur noch beim ersten Mal.
 * Eine neue Verbindung, ein Dimensionswechsel oder eine neue Ansicht bringen eine
 * neue Client-Welt und damit wieder eine Pruefung - eine gueltige Lizenz kommt
 * also weiterhin beim Server an.
 *
 * TekTopias Methode vergleicht dafuer die UUID jeder Entity, die eine Client-Welt
 * betritt, mit der des eigenen Spielers (Minecraft.player) - auch wenn es keinen
 * eigenen Spieler gibt: Absturz mit NullPointerException in LicenseTracker.java:104
 * (Bericht vom 7.12.2026, 17:04: nach einem abgefangenen Absturz setzte iChunUtil
 * noch eine Entity in die alte Welt, Minecraft.player war schon null). firstJoin
 * laesst TekTopia deshalb nur noch an den einen Fall, in dem seine Methode etwas tut:
 * ein Spieler betritt eine Client-Welt, und es gibt einen eigenen Spieler. Alle
 * anderen Entities und Server-Welten uebergeht TekTopia ohnehin.
 */
public final class TektopiaLicense {

    /** Je Client-Welt die Spieler, fuer die TekTopia schon nachgesehen hat. */
    private static final Map<World, Set<UUID>> SEEN = new WeakHashMap<World, Set<UUID>>();

    private TektopiaLicense() {
    }

    /** Darf TekTopia fuer dieses Betreten nach der Lizenz sehen? */
    public static boolean firstJoin(EntityJoinWorldEvent event) {
        World world = event.getWorld();
        Entity entity = event.getEntity();
        if (world == null || !world.isRemote || !(entity instanceof EntityPlayer)) {
            return false;  // TekTopia prueft nur beim eigenen Spieler im Client - sonst tut seine Methode nichts
        }
        if (!Client.hasPlayer()) {
            return false;  // kein eigener Spieler: TekTopia wuerde mit NullPointerException abstuerzen
        }
        synchronized (SEEN) {
            Set<UUID> players = SEEN.get(world);
            if (players == null) {
                players = new HashSet<UUID>();
                SEEN.put(world, players);
            }
            return players.add(entity.getUniqueID());
        }
    }

    /** Eigene Klasse: Minecraft wird nur fuer Client-Welten angefasst, nie beim Server. */
    private static final class Client {
        static boolean hasPlayer() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            return mc != null && mc.player != null;
        }
    }
}
