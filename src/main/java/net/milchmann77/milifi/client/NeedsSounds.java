package net.milchmann77.milifi.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.needs.ClientNeeds;
import net.milchmann77.milifi.needs.NeedsSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Spielt die Geraeusche beim Pinkeln und Kacken ab.
 *
 * Der Server sagt nur, wann es losgeht und wann es aufhoert (NeedsSync). Das
 * Geraeusch haengt am Spieler, laeuft in Schleife und endet, sobald ein Paket
 * etwas anderes sagt - so passt es zu jeder Dateilaenge und hoert genau dann
 * auf, wenn nichts mehr kommt. Hoeren tun es alle in der Naehe, wie jedes
 * andere Geraeusch auch.
 *
 * Alles hier laeuft im Client-Thread: NeedsSync reicht das Paket vorher
 * dorthin weiter.
 *
 * Pinkeln und Kacken lassen sich in der Config getrennt abschalten; das gilt
 * hier fuer das, was dieser Client hoert (siehe NeedsSync.soundEnabled).
 *
 * Nahtlos wird die Schleife nur mit passenden Dateien:
 * - als Schleife geschnitten: keine Stille am Anfang oder Ende, das Ende geht
 *   in den Anfang ueber (ueberblendet);
 * - Mono: Stereo spielt Minecraft ohne Richtung und Entfernung ab, dann hoert
 *   jeder in Reichweite es so laut, als saesse er selbst auf der Schuessel;
 * - in sounds.json "stream": false - nur dann haelt OpenAL die ganze Datei
 *   im Speicher und wiederholt sie ohne Luecke.
 */
public class NeedsSounds implements ClientNeeds.SoundListener {

    /** So lange darf ein Paket auf einen Spieler warten, den der Client noch nicht kennt. */
    private static final int WAIT_TICKS = 100;

    /** Was gerade laeuft, je Spieler. */
    private final Map<Integer, Loop> playing = new HashMap<Integer, Loop>();

    /** Geraeusch und Restzeit fuer Spieler, die noch nicht da sind. */
    private final Map<Integer, int[]> waiting = new HashMap<Integer, int[]>();

    @Override
    public void onSound(int entityId, int sound) {
        this.waiting.remove(entityId);
        Loop old = this.playing.remove(entityId);
        if (old != null) {
            old.stop();
        }
        // In der eigenen Config abgeschaltet: gar nicht erst anfangen.
        if (sound != NeedsSync.SOUND_NONE && NeedsSync.soundEnabled(sound) && !start(entityId, sound)) {
            this.waiting.put(entityId, new int[] {sound, WAIT_TICKS});
        }
    }

    /** Startet das Geraeusch am Spieler - false, wenn der Client ihn (noch) nicht kennt. */
    private boolean start(int entityId, int sound) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity entity = mc.world == null ? null : mc.world.getEntityByID(entityId);
        if (entity == null) {
            return false;
        }
        Loop loop = new Loop(entity, sound);
        this.playing.put(entityId, loop);
        mc.getSoundHandler().playSound(loop);
        return true;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // Verstummtes wegraeumen - etwa wenn der Spieler verschwunden ist -, und
        // was man eben in der Config abgeschaltet hat, gleich verstummen lassen.
        for (Iterator<Loop> it = this.playing.values().iterator(); it.hasNext();) {
            Loop loop = it.next();
            if (!NeedsSync.soundEnabled(loop.sound)) {
                loop.stop();
            }
            if (loop.isDonePlaying()) {
                it.remove();
            }
        }
        for (Iterator<Map.Entry<Integer, int[]>> it = this.waiting.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Integer, int[]> entry = it.next();
            int[] state = entry.getValue();
            if (!NeedsSync.soundEnabled(state[0]) || start(entry.getKey(), state[0]) || --state[1] <= 0) {
                it.remove();
            }
        }
    }

    /** Welt verlassen oder Dimension gewechselt: alles verstummt. */
    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            return;
        }
        for (Loop loop : this.playing.values()) {
            loop.stop();
        }
        this.playing.clear();
        this.waiting.clear();
    }

    /** Ein Geraeusch, das dem Spieler folgt und sich wiederholt, bis es gestoppt wird. */
    private static final class Loop extends MovingSound {

        private final Entity entity;

        /** NeedsSync.SOUND_PEE oder SOUND_POOP. */
        final int sound;

        Loop(Entity entity, int sound) {
            super(sound == NeedsSync.SOUND_POOP ? Milchmann77Sounds.POOPING : Milchmann77Sounds.PEEING,
                    SoundCategory.PLAYERS);
            this.entity = entity;
            this.sound = sound;
            this.repeat = true;
            this.repeatDelay = 0;   // ohne Pause: dann schleift Minecraft die Datei nahtlos
            this.volume = 1.0F;
            this.pitch = 1.0F;
            follow();
        }

        @Override
        public void update() {
            if (this.entity.isDead) {
                this.donePlaying = true;
                return;
            }
            follow();
        }

        private void follow() {
            this.xPosF = (float) this.entity.posX;
            this.yPosF = (float) this.entity.posY;
            this.zPosF = (float) this.entity.posZ;
        }

        void stop() {
            this.donePlaying = true;
        }
    }
}
