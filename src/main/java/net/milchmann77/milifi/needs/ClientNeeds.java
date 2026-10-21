package net.milchmann77.milifi.needs;

/**
 * Was der Client ueber die eigene Notdurft weiss.
 *
 * Bewusst ohne einen einzigen Minecraft-Client-Import: das Netzwerkpaket
 * schreibt hierhin, und zwar direkt aus dem Netty-Thread. Waere hier eine
 * Client-Klasse erwaehnt, wuerde der Paket-Handler auf einem Dedicated Server
 * beim Laden krachen.
 *
 * volatile statt Synchronisierung - es sind ein paar Zahlen fuer eine Anzeige,
 * die naechste Bildwiederholung holt sie ohnehin neu ab.
 */
public final class ClientNeeds {

    public static volatile int urine;
    public static volatile int urineMax = 1000;
    public static volatile int feces;
    public static volatile int fecesMax = 1000;

    /** Gegessen oder getrunken, aber noch nicht in Blase oder Darm angekommen. */
    public static volatile int pendingUrine;
    public static volatile int pendingFeces;

    /** Laeuft gerade ein Geschaeft? Dann bleibt die Anzeige stehen. */
    public static volatile boolean busy;

    /**
     * Wer die Geraeusche abspielt. Setzt der ClientProxy; auf einem Dedicated
     * Server bleibt es null, dort kommt aber auch nie ein Geraeusch-Paket an.
     */
    private static volatile SoundListener soundListener;

    /** Spielt die Geraeusche - die Umsetzung liegt auf der Client-Seite. */
    public interface SoundListener {

        /**
         * @param entityId der Spieler, bei dem es passiert
         * @param sound    NeedsSync.SOUND_NONE, SOUND_PEE oder SOUND_POOP
         */
        void onSound(int entityId, int sound);
    }

    private ClientNeeds() {
    }

    public static void set(int urine, int pendingUrine, int urineMax,
                           int feces, int pendingFeces, int fecesMax, boolean busy) {
        ClientNeeds.urine = urine;
        ClientNeeds.pendingUrine = pendingUrine;
        ClientNeeds.urineMax = Math.max(1, urineMax);
        ClientNeeds.feces = feces;
        ClientNeeds.pendingFeces = pendingFeces;
        ClientNeeds.fecesMax = Math.max(1, fecesMax);
        ClientNeeds.busy = busy;
    }

    public static void setSoundListener(SoundListener listener) {
        soundListener = listener;
    }

    /** Aus dem Geraeusch-Paket, schon im Client-Thread. */
    public static void sound(int entityId, int sound) {
        SoundListener listener = soundListener;
        if (listener != null) {
            listener.onSound(entityId, sound);
        }
    }
}
