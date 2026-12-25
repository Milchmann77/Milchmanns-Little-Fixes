package net.milchmann77.milifi.compat;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * TekTopia gibt jedem Spieler beim ersten Einloggen das Buch "TekTopia Guide",
 * in dem nur ein Link auf die Webseite steht (ModEntities.onPlayerLoggedIn).
 * Ob er es schon bekommen hat, merkt sich TekTopia im Spieler-NBT
 * (tektopia_loggedInBefore). Steht das schon dort, wenn TekTopia nachsieht,
 * gibt es keins: milifi setzt es vorher (hoehere Prioritaet), solange die
 * Config das Buch abschaltet. Wer es schon hat, behaelt es.
 *
 * Angemeldet in CommonProxy.init, nur mit TekTopia.
 */
public final class TektopiaBook {

    /** TekTopias Merker im Spieler-NBT. */
    static final String TAG = "tektopia_loggedInBefore";

    private TektopiaBook() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        EntityPlayer player = event.player;
        if (player == null || player.world.isRemote || Milchmann77ConfigHandler.tektopiaStarterBook) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        if (!data.getBoolean(TAG)) {
            data.setBoolean(TAG, true);
        }
    }
}
