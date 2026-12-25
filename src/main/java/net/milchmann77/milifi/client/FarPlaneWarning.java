package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * FarPlane Two schickt jedem Spieler bei jedem Einloggen in eine Welt die
 * Warnung "FarPlaneTwo pre-pre-pre-alpha build: use at your own risk!"
 * (ServerEvents.onPlayerLoggedIn, als Uebersetzungsschluessel). Abschalten
 * laesst sie sich dort nicht. Hier faellt die Nachricht beim Client heraus,
 * bevor sie im Chat landet - auch auf einem fremden Server.
 */
@SideOnly(Side.CLIENT)
public final class FarPlaneWarning {

    static final String KEY = "fp2.playerJoinWarningMessage";

    private FarPlaneWarning() {
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        if (Milchmann77ConfigHandler.farPlaneHideJoinWarning && isWarning(event.getMessage())) {
            event.setCanceled(true);
        }
    }

    /** Die Warnung selbst - oder eine Nachricht, in der sie steckt (eine Mod setzt etwa eine Uhrzeit davor). */
    static boolean isWarning(@Nullable ITextComponent message) {
        if (message == null) {
            return false;
        }
        if (message instanceof TextComponentTranslation && KEY.equals(((TextComponentTranslation) message).getKey())) {
            return true;
        }
        for (ITextComponent sibling : message.getSiblings()) {
            if (sibling instanceof TextComponentTranslation && KEY.equals(((TextComponentTranslation) sibling).getKey())) {
                return true;
            }
        }
        return false;
    }
}
