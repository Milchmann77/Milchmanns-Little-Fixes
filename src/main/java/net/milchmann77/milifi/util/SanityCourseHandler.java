package net.milchmann77.milifi.util;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Laesst eine eingenommene Klarheitskapsel ueber die Zeit wirken.
 *
 * Die laufende Kur haengt im PlayerPersisted-Teil der Spielerdaten. Der
 * ueberlebt sowohl das Ausloggen als auch den Tod, die Kapsel wirkt also
 * zuverlaessig zu Ende.
 */
public class SanityCourseHandler {

    /** Name der Kur im PlayerPersisted-Abschnitt. */
    private static final String COURSE_TAG = "MilifiSanityCourse";

    private static final String KEY_REMAINING = "Remaining";
    private static final String KEY_WAIT = "Wait";

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        EntityPlayer player = event.player;
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }

        NBTTagCompound persisted = persisted(player);
        if (!persisted.hasKey(COURSE_TAG, 10)) {
            return;
        }

        NBTTagCompound course = persisted.getCompoundTag(COURSE_TAG);

        int wait = course.getInteger(KEY_WAIT);
        if (wait > 0) {
            course.setInteger(KEY_WAIT, wait - 1);
            return;
        }

        int remaining = course.getInteger(KEY_REMAINING);
        if (remaining <= 0) {
            persisted.removeTag(COURSE_TAG);
            return;
        }

        int step = Math.min(Milchmann77ConfigHandler.sanityPillStep, remaining);
        Float now = SanityBridge.add(player, step);

        if (now == null) {
            // Keine Sanity-Mod da, oder sie nimmt die Aenderung nicht an.
            // Kur abbrechen statt still weiterzulaufen.
            persisted.removeTag(COURSE_TAG);
            player.sendStatusMessage(new TextComponentTranslation("item.clarity_capsule.failed"), true);
            return;
        }

        remaining -= step;
        course.setInteger(KEY_REMAINING, remaining);
        course.setInteger(KEY_WAIT, Math.max(1, Milchmann77ConfigHandler.sanityPillInterval));

        if (remaining <= 0) {
            persisted.removeTag(COURSE_TAG);
            player.sendStatusMessage(new TextComponentTranslation(
                    "item.clarity_capsule.done", Integer.valueOf(Math.round(now.floatValue()))), true);
        }
    }

    // ------------------------------------------------------------------
    // Kur starten
    // ------------------------------------------------------------------

    /**
     * Startet eine Kur oder verlaengert eine laufende.
     *
     * @return die Gesamtzahl der noch ausstehenden Punkte
     */
    public static int startOrExtend(EntityPlayer player, int points) {
        NBTTagCompound persisted = persisted(player);
        NBTTagCompound course;

        if (persisted.hasKey(COURSE_TAG, 10)) {
            course = persisted.getCompoundTag(COURSE_TAG);
        } else {
            course = new NBTTagCompound();
            // Erste Dosis wirkt sofort im naechsten Tick.
            course.setInteger(KEY_WAIT, 0);
            persisted.setTag(COURSE_TAG, course);
        }

        int remaining = course.getInteger(KEY_REMAINING) + points;
        course.setInteger(KEY_REMAINING, remaining);
        return remaining;
    }

    public static boolean hasCourse(EntityPlayer player) {
        return persisted(player).hasKey(COURSE_TAG, 10);
    }

    /**
     * Der PlayerPersisted-Abschnitt, bei Bedarf angelegt. Nur dieser Teil der
     * Spielerdaten ueberlebt den Tod - getEntityData() allein nicht.
     */
    private static NBTTagCompound persisted(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG, 10)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }
}
