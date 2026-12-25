package net.milchmann77.milifi.compat.ic2;

import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.mojang.authlib.GameProfile;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.management.PlayerList;

/**
 * IC2s Safe, Tausch-O-Mat und Energie-O-Mat (TileEntityPersonalChest.checkAccess): Wer nicht der Besitzer ist, kommt
 * als Operator trotzdem heran - IC2 fragt dazu PlayerList.canSendCommands(profil). Sucht ein Automat Lager in einer
 * Kiste daneben, ist das Profil der Besitzer des Automaten. Hat dieser Besitzer keine UUID (Daten aus alten
 * IC2-Versionen, von Hand per NBT geaendert), warf Minecrafts Operatorliste eine NullPointerException
 * (UserListOps.getObjectKey) - beim Laden der Welt im Server-Tick, also bei jedem Laden wieder
 * (crash-2026-12-21_23.10.47-server.txt). core/TradeOMatTransformer setzt isOperator statt canSendCommands ein.
 */
public final class PersonalAccess {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final AtomicBoolean REPORTED = new AtomicBoolean();

    private PersonalAccess() {
    }

    /**
     * Wie list.canSendCommands(profile). Ein Profil ohne UUID bekommt die UUID, die Minecraft einem Spieler dieses
     * Namens ohne Mojang-Konto gibt (Offline-UUID): Auf einem Server ohne Anmeldung bei Mojang ist das genau dieser
     * Spieler, sonst steht es in keiner Operatorliste. Die uebrigen Regeln von Minecraft gelten wie gehabt
     * (Einzelspieler mit Cheats: der Besitzer der Welt nach Namen; LAN mit Cheats: alle).
     */
    public static boolean isOperator(PlayerList list, GameProfile profile) {
        if (profile == null) {
            return false;
        }
        if (profile.getId() != null) {
            return list.canSendCommands(profile);
        }
        String name = profile.getName();
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (REPORTED.compareAndSet(false, true)) {
            LOG.info("IC2: Besitzer \"{}\" ohne UUID (altes oder geaendertes NBT) - Operator-Pruefung ueber den Namen"
                    + " statt eines Absturzes.", name);
        }
        return list.canSendCommands(new GameProfile(EntityPlayer.getOfflineUUID(name), name));
    }
}
