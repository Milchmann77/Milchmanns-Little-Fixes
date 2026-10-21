package net.milchmann77.milifi.util;

import java.util.Random;

import javax.annotation.Nullable;

/**
 * Der Taktgeber der Biommusik: wann ein Stueck beginnt, wann es ausblendet,
 * wie lange Pause ist.
 *
 * Er kennt weder Minecraft noch Klaenge, nur Namen. Jeden Tick erfaehrt er,
 * welche Musik zur Umgebung passt (wanted) und ob das zuletzt gestartete
 * Stueck noch laeuft. Daraus sagt er, was zu tun ist - starten, stoppen oder
 * nichts - und wie laut das laufende Stueck gerade sein soll.
 *
 * - Am Biomrand soll die Musik nicht hin und her springen: Eine neue Umgebung
 *   zaehlt erst, wenn sie switchDelay Ticks lang dieselbe bleibt.
 * - Wechselt sie, blendet das laufende Stueck aus (fadeOut), und das Stueck
 *   zur neuen Umgebung beginnt gleich danach.
 * - Laeuft gerade nichts und die Umgebung wechselt, beginnt deren Musik
 *   ebenfalls gleich. Die Pause gilt nur zwischen zwei Stuecken derselben Musik.
 * - Gibt es hier keine Biommusik (wanted == null, etwa in einer anderen
 *   Dimension), blendet das laufende Stueck sofort aus, ohne Verzoegerung.
 * - Kehrt man waehrend des Ausblendens in die alte Umgebung zurueck, blendet
 *   das Stueck wieder ein, statt abzubrechen.
 * - Neue Stuecke blenden ueber fadeIn ein. Ganz stumm beginnen sie dabei nicht,
 *   denn einen Klang mit Lautstaerke 0 spielt Minecraft gar nicht erst ab.
 *
 * Es laeuft immer hoechstens ein Stueck: Das neue beginnt erst, wenn das alte
 * ausgeblendet und gestoppt ist.
 */
public final class MusicDirector {

    /** Was in diesem Tick zu tun ist. */
    public enum Action {
        NONE,
        /** Das Stueck playing() starten. */
        START,
        /** Das laufende Stueck ist ausgeblendet - jetzt stoppen. */
        STOP
    }

    /** Lautstaerke, mit der ein eingeblendetes Stueck beginnt. */
    public static final float FADE_START = 0.02F;

    /** Kurze Luecke zwischen dem Ausblenden und dem naechsten Stueck, in Ticks. */
    static final int GAP = 20;

    private final Random random;

    private int switchDelay = 100;
    private int fadeOut = 60;
    private int fadeIn = 40;
    private int pauseMin = 1200;
    private int pauseMax = 3600;

    /** Die Musik der Umgebung, in der man lange genug ist - oder null. */
    @Nullable
    private String stable;
    /** Eine andere Musik, deren Umgebung man gerade betreten hat. */
    @Nullable
    private String candidate;
    private int candidateTicks;
    /** Das laufende Stueck, oder null. */
    @Nullable
    private String playing;
    /** Das zuletzt gestartete Stueck - die Pause gilt nur bis zum naechsten gleichen. */
    @Nullable
    private String last;
    private boolean fading;
    private float volume;
    /** Ticks bis zum naechsten Stueck, solange nichts laeuft. */
    private int wait;

    public MusicDirector(Random random) {
        this.random = random;
    }

    /** Alle Zeiten in Ticks. Darf jeden Tick aufgerufen werden. */
    public void configure(int switchDelay, int fadeOut, int fadeIn, int pauseMin, int pauseMax) {
        this.switchDelay = Math.max(0, switchDelay);
        this.fadeOut = Math.max(0, fadeOut);
        this.fadeIn = Math.max(0, fadeIn);
        this.pauseMin = Math.max(0, Math.min(pauseMin, pauseMax));
        this.pauseMax = Math.max(0, Math.max(pauseMin, pauseMax));
    }

    /**
     * Ein Tick.
     *
     * @param wanted  die Musik, die zur Umgebung passt, oder null, wenn es hier
     *                keine Biommusik gibt
     * @param running laeuft das zuletzt gestartete Stueck noch?
     */
    public Action tick(@Nullable String wanted, boolean running) {
        follow(wanted);
        return this.playing != null ? whilePlaying(running) : whileQuiet();
    }

    /** Alles vergessen - etwa beim Verlassen der Welt. */
    public void reset() {
        this.stable = null;
        this.candidate = null;
        this.candidateTicks = 0;
        this.playing = null;
        this.last = null;
        this.fading = false;
        this.volume = 0.0F;
        this.wait = 0;
    }

    /** Das laufende Stueck, oder null. */
    @Nullable
    public String playing() {
        return this.playing;
    }

    /** Die Musik der Umgebung, in der man lange genug ist, oder null. */
    @Nullable
    public String stable() {
        return this.stable;
    }

    /** Wie laut das laufende Stueck gerade sein soll, 0 bis 1. */
    public float volume() {
        return this.volume;
    }

    /** Blendet das laufende Stueck gerade aus? */
    public boolean fading() {
        return this.fading;
    }

    /** Der Umgebung folgen - aber erst, wenn sie lange genug dieselbe bleibt. */
    private void follow(@Nullable String wanted) {
        if (wanted == null) {
            // Hier gibt es keine Biommusik: das gilt sofort.
            this.stable = null;
            this.candidate = null;
            this.candidateTicks = 0;
            return;
        }
        if (wanted.equals(this.stable)) {
            this.candidate = null;
            this.candidateTicks = 0;
            return;
        }
        if (!wanted.equals(this.candidate)) {
            this.candidate = wanted;
            this.candidateTicks = 0;
        }
        if (this.candidateTicks >= this.switchDelay) {
            this.stable = wanted;
            this.candidate = null;
            this.candidateTicks = 0;
        } else {
            this.candidateTicks++;
        }
    }

    private Action whilePlaying(boolean running) {
        if (!running) {
            // Von selbst zu Ende - oder von aussen gestoppt, etwa mit dem
            // Musik-Regler auf 0. Zu stoppen gibt es dann nichts mehr.
            this.wait = this.fading ? GAP : pause();
            this.playing = null;
            this.fading = false;
            return Action.NONE;
        }
        boolean belongs = this.playing.equals(this.stable);
        if (this.fading && belongs) {
            this.fading = false;   // zurueck in der alten Umgebung: wieder einblenden
        } else if (!this.fading && !belongs) {
            this.fading = true;
        }
        if (this.fading) {
            this.volume -= this.fadeOut > 0 ? 1.0F / this.fadeOut : 1.0F;
            if (this.volume <= 0.0F) {
                this.volume = 0.0F;
                this.playing = null;
                this.fading = false;
                this.wait = GAP;
                return Action.STOP;
            }
            return Action.NONE;
        }
        if (this.volume < 1.0F) {
            this.volume = this.fadeIn > 0 ? Math.min(1.0F, this.volume + 1.0F / this.fadeIn) : 1.0F;
        }
        return Action.NONE;
    }

    private Action whileQuiet() {
        if (this.stable == null) {
            return Action.NONE;
        }
        if (!this.stable.equals(this.last) && this.wait > GAP) {
            this.wait = GAP;   // neue Umgebung: nicht die ganze Pause abwarten
        }
        if (this.wait > 0) {
            this.wait--;
            return Action.NONE;
        }
        this.playing = this.stable;
        this.last = this.stable;
        this.fading = false;
        this.volume = this.fadeIn > 0 ? FADE_START : 1.0F;
        return Action.START;
    }

    private int pause() {
        int spread = this.pauseMax - this.pauseMin;
        return this.pauseMin + (spread > 0 ? this.random.nextInt(spread + 1) : 0);
    }
}
