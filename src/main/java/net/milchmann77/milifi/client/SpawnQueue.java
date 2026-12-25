package net.milchmann77.milifi.client;

import java.util.HashSet;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;

/**
 * Unsichtbare Mobs direkt neben dem Spieler (Woelfe, Schafe, explodierende Creeper ...).
 *
 * Kommt eine Entity beim Client an, bevor ihr Chunk - mit Cubic Chunks ihr Cube - geladen ist,
 * legt WorldClient sie in eine Warteschlange (entitySpawnQueue, ein HashSet). WorldClient.tick()
 * versucht dann bis zu zehnmal pro Tick, "die erste" daraus zu spawnen (iterator().next()).
 * Scheitert sie, kommt sie zurueck ins Set - und ist beim naechsten Versuch wieder die erste.
 * Eine Entity, die nie spawnen kann, blockiert so die ganze Schlange: Alles, was das HashSet
 * hinter ihr einsortiert, bleibt auf dem Client unsichtbar, obwohl es auf dem Server lebt,
 * angreift und explodiert.
 *
 * So eine Entity legt iChunUtil an: Betritt der Spieler die Welt, steht er einen Moment noch am
 * Platzhalter-Spawn des Clients (8.5, 65, 8.5), und iChunUtil haengt dort einen
 * EntityLatchedRenderer an ihn. Weit weg vom echten Spieler wird dieser Cube nie geladen. Im
 * Crash-Report stand er an erster Stelle der "Retry entities" - vor 163 Schafen, Maeusen, Loren
 * und Items.
 *
 * core/SpawnQueueTransformer ruft retry() am Anfang von WorldClient.tick() auf: Jede wartende
 * Entity bekommt einen Versuch pro Tick (hoechstens PER_TICK, sonst reihum), getoetete fallen
 * weg. Die Schleife von Vanilla danach bleibt, wie sie ist - sie findet nur noch, was gerade
 * nicht spawnen kann.
 */
public final class SpawnQueue {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Hoechstens so viele Versuche pro Tick; warten mehr, geht es im naechsten Tick weiter. */
    static final int PER_TICK = 256;
    /** So lange (10 s) muss die erste Entity scheitern, bis das Log einmal davon erzaehlt. */
    static final int STUCK_TICKS = 200;

    private static int next;
    /** Die erste Entity der Schlange, solange sie immer wieder scheitert (Nummer, keine Referenz). */
    private static int stuckId = Integer.MIN_VALUE;
    private static int stuckTicks;
    private static int behind;
    private static boolean reported;
    private static final Set<Class<?>> broken = new HashSet<Class<?>>();

    private SpawnQueue() {
    }

    /** Am Anfang von WorldClient.tick(), auf dem Client-Thread. */
    public static void retry(WorldClient world, Set<Entity> queue) {
        if (queue == null || queue.isEmpty()) {
            stuckId = Integer.MIN_VALUE;
            return;
        }
        Entity[] waiting = queue.toArray(new Entity[0]);
        int count = Math.min(waiting.length, PER_TICK);
        int start = count < waiting.length ? Math.floorMod(next, waiting.length) : 0;
        next = count < waiting.length ? (start + count) % waiting.length : 0;
        Entity first = waiting[0]; // die einzige, die Vanilla je versucht
        boolean firstTried = false;
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            Entity entity = waiting[(start + i) % waiting.length];
            if (entity == null || !queue.remove(entity)) {
                continue; // inzwischen gespawnt oder entfernt
            }
            if (entity.isDead || world.loadedEntityList.contains(entity)) {
                continue; // getoetet: faellt weg; schon in der Welt: wie in Vanilla
            }
            firstTried |= entity == first;
            try {
                if (world.spawnEntity(entity) && entity != first) {
                    spawned++;
                }
            } catch (RuntimeException e) {
                if (broken.add(entity.getClass())) {
                    LOG.warn("Client: {} liess sich nicht spawnen und faellt weg.", entity, e);
                }
            }
        }
        if (!queue.contains(first)) {
            stuckId = Integer.MIN_VALUE; // gespawnt oder weggefallen
        } else if (firstTried) {
            noteStuck(first, spawned);
        }
    }

    /** Nur fuers Log: eine erste Entity, die nie spawnt, haette in Vanilla alles dahinter versteckt. */
    private static void noteStuck(Entity first, int spawned) {
        if (stuckId != first.getEntityId()) {
            stuckId = first.getEntityId();
            stuckTicks = 0;
            behind = 0;
        }
        stuckTicks++;
        behind += spawned;
        if (!reported && stuckTicks >= STUCK_TICKS && behind > 0) {
            reported = true;
            LOG.info("Client: {} kann seit {} Sekunden nicht spawnen. In Vanilla haette sie die Warteschlange blockiert - {} Entities dahinter sind trotzdem erschienen.",
                    first, STUCK_TICKS / 20, behind);
        }
    }
}
