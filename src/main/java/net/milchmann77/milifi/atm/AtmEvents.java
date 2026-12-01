package net.milchmann77.milifi.atm;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/** Beim Einloggen: Ueberweisungen, die waehrend der Abwesenheit kamen, melden und einbuchen. */
public final class AtmEvents {

    private AtmEvents() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP && !event.player.world.isRemote) {
            AtmBank.login((EntityPlayerMP) event.player);
        }
    }
}
