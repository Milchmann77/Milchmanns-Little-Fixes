package net.milchmann77.milifi.element;

import java.util.List;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.milchmann77.milifi.util.RadiationShielding;
import net.milchmann77.milifi.util.RadiationSources;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Strahlung in der Naehe: Wer im Umkreis eines radioaktiven Gegenstands am
 * Boden, eines radioaktiven Blocks, einer TileEntity mit Strahlendem darin oder
 * eines anderen Spielers oder Mobs mit Strahlendem dabei steht
 * (util/RadiationSources), dem wird uebel, und er bekommt die
 * Strahlenkrankheit - erst fuer eine Sekunde, eine Sekunde spaeter fuer zwei
 * und so weiter: Nach 15 Sekunden in der Naehe haelt sie 15 Sekunden an. Wer
 * wieder weg ist, verliert je Sekunde eine Sekunde davon; kommt er vorher
 * zurueck, geht es dort weiter - kurz hinausgehen setzt nichts zurueck.
 *
 * Wie weit etwas reicht, haengt an seiner Stufe (schwach 3 ... extrem 12
 * Bloecke, radiationRanges), wie sehr es schadet an der Dosis wie im Inventar
 * (ElementRadiation, Bloecke neunfach) - es zaehlt die staerkste, die ankommt.
 * Steht ein abschirmender Block wie Blei dazwischen, kommt nichts an
 * (RadiationShielding). Ein vollstaendiger Hazmat-Anzug schuetzt wie im
 * Inventar; im Kreativ- und Zuschauermodus passiert nichts.
 *
 * Der Zaehler steht in den Daten des Spielers und bleibt ueber das Abmelden.
 */
public final class RadiationNearby {

    /** Einmal je Sekunde. */
    static final int INTERVAL_TICKS = 20;

    /** Die Sekunden in der Naehe, in getEntityData() des Spielers. */
    static final String TAG = "milifiRadiationNearby";

    /** Laenger als eine Stunde waechst es nicht. */
    static final int MAX_SECONDS = 3600;

    /**
     * Die Uebelkeit haelt so viel laenger als die Strahlung: Minecraft zeigt sie
     * erst ab drei verbleibenden Sekunden - so wankt das Bild genau so lange, wie
     * die Strahlung wirkt.
     */
    static final int NAUSEA_EXTRA_SECONDS = 3;

    private RadiationNearby() {
    }

    /** Was ein Takt bringt. */
    static final class Step {
        /** Der Zaehler danach. */
        final int seconds;
        /** So lange Strahlung und Uebelkeit, in Ticks - 0: keine. */
        final int radiationTicks;
        final int nauseaTicks;
        final int amplifier;

        Step(int seconds, int radiationTicks, int nauseaTicks, int amplifier) {
            this.seconds = seconds;
            this.radiationTicks = radiationTicks;
            this.nauseaTicks = nauseaTicks;
            this.amplifier = amplifier;
        }
    }

    /**
     * Ein Takt: Kommt etwas an (und schuetzt nichts), eine Sekunde mehr, und
     * Strahlung und Uebelkeit fuer so viele Sekunden; sonst eine Sekunde weniger.
     */
    static Step step(int seconds, Dose exposure, boolean shielded) {
        int before = Math.max(0, Math.min(seconds, MAX_SECONDS));
        if (exposure == null || !exposure.any() || shielded) {
            return new Step(Math.max(0, before - 1), 0, 0, 0);
        }
        int now = Math.min(before + 1, MAX_SECONDS);
        return new Step(now, now * 20, (now + NAUSEA_EXTRA_SECONDS) * 20, exposure.amplifier);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase != TickEvent.Phase.END || player.world.isRemote || !Milchmann77ConfigHandler.radiationNearby
                || player.ticksExisted % INTERVAL_TICKS != 0) {
            return;
        }
        try {
            tick(player);
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Strahlung in der Naehe", e);
        }
    }

    /** Ein Takt fuer diesen Spieler. */
    static void tick(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        int seconds = data.getInteger(TAG);
        Dose exposure = Dose.NONE;
        if (!player.isCreative() && !player.isSpectator()) {
            exposure = exposure(player);
        }
        RadiationEffect effect = RadiationEffect.get();
        Step step = step(seconds, exposure, exposure.any() && effect.isProtected(player));
        if (step.radiationTicks > 0) {
            effect.apply(player, step.radiationTicks, step.amplifier);
            player.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, step.nauseaTicks, 0));
        }
        if (step.seconds > 0) {
            data.setInteger(TAG, step.seconds);
        } else if (data.hasKey(TAG)) {
            data.removeTag(TAG);
        }
    }

    /** Was beim Spieler ankommt - gemessen an seiner Mitte. */
    static Dose exposure(EntityPlayer player) {
        double x = player.posX;
        double y = player.posY + player.height * 0.5D;
        double z = player.posZ;
        List<RadiationSources.Source> sources = RadiationSources.around(player.world, x, y, z, RadiationSources.maxRange(), player);
        if (sources.isEmpty()) {
            return Dose.NONE;
        }
        return RadiationSources.exposure(sources, x, y, z, RadiationShielding.in(player.world));
    }
}
