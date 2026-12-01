package net.milchmann77.milifi.client;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

import javax.sound.sampled.AudioFormat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.audio.MusicFormat;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import paulscode.sound.ICodec;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;
import paulscode.sound.codecs.CodecJOrbis;
import paulscode.sound.codecs.CodecWav;

/**
 * Minecraft spielt jeden Klang, der auf .ogg endet, mit dem Codec, der bei
 * Paulscode fuer "ogg" angemeldet ist - und die Biommusik heisst immer
 * NAME.ogg, auch wenn die Datei eine MP3 oder WAV ist (client/MusicPack).
 * Deshalb meldet sich diese Klasse fuer "ogg" an und entscheidet je Klang:
 *
 *   - Klaenge von Minecraft und anderen Mods gehen ungesehen an den Codec, der
 *     vorher angemeldet war (sonst CodecJOrbis) - fuer sie aendert sich nichts.
 *   - Bei Klaengen von milifi entscheiden die ersten Bytes (audio/MusicFormat):
 *     Ogg an den bisherigen Codec, WAV an CodecWav von Paulscode, MP3 an
 *     Mp3Codec. Was nichts davon ist, versucht noch Mp3Codec (vielleicht steht
 *     vor dem MPEG etwas anderes) - sonst spielt es nicht. An CodecJOrbis geht
 *     so etwas nicht mehr: Der liest an einer Datei, die keine Ogg-Datei ist,
 *     endlos weiter und haelt den Klang-Thread auf.
 *
 * Angemeldet in init (ClientProxy): Minecraft setzt CodecJOrbis fuer "ogg",
 * wenn es den SoundManager baut, und das ist dann schon geschehen.
 */
@SideOnly(Side.CLIENT)
public class MusicCodec implements ICodec {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So beginnt die Adresse jedes Klangs von milifi (SoundManager.getURLForSoundResource). */
    static final String MILIFI_SOUNDS = "mcsounddomain:" + Milchmann77Constants.MODID + ":";

    /** Der Codec, der vor milifi fuer "ogg" angemeldet war. */
    private static volatile Class<? extends ICodec> previous = CodecJOrbis.class;

    /** Schon gemeldet, dass ein anderer Mod sich nach milifi fuer "ogg" angemeldet hat? */
    private static volatile boolean replaced;

    /** Der Codec fuer den Klang, der gerade dran ist. */
    private volatile ICodec codec;
    private volatile boolean reverse;

    public MusicCodec() {
    }

    /** Meldet die Klasse fuer "ogg" an. Nur auf dem Client, in init. */
    public static synchronized void install() {
        try {
            ICodec current = SoundSystemConfig.getCodec("milifi.ogg");
            if (current instanceof MusicCodec) {
                return;
            }
            if (current != null) {
                previous = current.getClass();
            }
            SoundSystemConfig.setCodec("ogg", MusicCodec.class);
            LOG.info("Biommusik: spielt auch MP3 und WAV (Ogg weiter ueber {}).", previous.getName());
        } catch (SoundSystemException | RuntimeException e) {
            LOG.warn("Biommusik: MP3 und WAV lassen sich nicht einbinden - nur Ogg spielt.", e);
        }
    }

    /**
     * Fuer MusicPack, wenn ein Stueck geoeffnet wird, das keine Ogg-Datei ist:
     * Hat sich nach milifi ein anderer Mod fuer "ogg" angemeldet, spielt es
     * nicht - das steht dann einmal im Log.
     */
    static void checkStillInstalled() {
        if (replaced) {
            return;
        }
        ICodec current = SoundSystemConfig.getCodec("milifi.ogg");
        if (!(current instanceof MusicCodec)) {
            replaced = true;
            LOG.warn("Biommusik: Nach milifi hat sich ein anderer Codec fuer .ogg angemeldet ({}) - "
                    + "MP3- und WAV-Stuecke spielen deshalb nicht, Ogg schon.", current == null ? "keiner" : current.getClass().getName());
        }
    }

    @Override
    public void reverseByteOrder(boolean b) {
        this.reverse = b;
        ICodec current = this.codec;
        if (current != null) {
            current.reverseByteOrder(b);
        }
    }

    @Override
    public boolean initialize(URL url) {
        ICodec old = this.codec;
        this.codec = null;
        if (old != null) {
            try {
                old.cleanup();
            } catch (RuntimeException e) {
                // CodecJOrbis nach einem misslungenen Start - der alte Klang ist ohnehin vorbei
            }
        }
        if (url == null || !url.toString().startsWith(MILIFI_SOUNDS)) {
            return use(previous(), url);
        }
        InputStream in;
        byte[] head = new byte[MusicFormat.HEAD_BYTES];
        int length;
        try {
            in = new BufferedInputStream(url.openStream(), 65536);
        } catch (IOException e) {
            return use(previous(), url);   // der meldet den Fehler wie bisher
        }
        try {
            in.mark(head.length);
            length = 0;
            for (int n; length < head.length && (n = in.read(head, length, head.length - length)) > 0; ) {
                length += n;
            }
            in.reset();
        } catch (IOException e) {
            close(in);
            return use(previous(), url);
        }
        String name = describe(url);
        MusicFormat format = MusicFormat.guess(head, length);
        String problem = MusicFormat.problem(format, head, length);
        if (problem != null) {
            close(in);
            LOG.warn("Biommusik: {} ist {} - es spielt nicht.", name, problem);
            return false;
        }
        if (format == MusicFormat.OGG) {
            close(in);
            return use(previous(), url);
        }
        if (format == MusicFormat.WAV) {
            close(in);
            return use(new CodecWav(), url);
        }
        Mp3Codec mp3 = new Mp3Codec();
        mp3.reverseByteOrder(this.reverse);
        if (mp3.initialize(in, name, format == MusicFormat.MP3)) {
            this.codec = mp3;
            return true;
        }
        return false;
    }

    /** Fuer das Log: "das Stueck NAME" bei der Biommusik, sonst die Ressource. */
    static String describe(URL url) {
        String path = url.toString().substring(MILIFI_SOUNDS.length());
        String music = MusicPack.MUSIC_PREFIX;
        if (path.startsWith(music) && path.endsWith(".ogg")) {
            return "Das Stueck " + path.substring(music.length(), path.length() - 4) + " (milifi/music)";
        }
        return Milchmann77Constants.MODID + ":" + path;
    }

    private boolean use(ICodec chosen, URL url) {
        chosen.reverseByteOrder(this.reverse);
        this.codec = chosen;
        return chosen.initialize(url);
    }

    /** Ein neuer Codec der Art, die vor milifi angemeldet war. */
    private static ICodec previous() {
        Class<? extends ICodec> type = previous;
        if (type != MusicCodec.class) {
            try {
                return type.newInstance();
            } catch (ReflectiveOperationException | RuntimeException e) {
                // dann eben der von Minecraft
            }
        }
        return new CodecJOrbis();
    }

    @Override
    public boolean initialized() {
        ICodec current = this.codec;
        return current != null && current.initialized();
    }

    @Override
    public SoundBuffer read() {
        ICodec current = this.codec;
        return current == null ? null : current.read();
    }

    @Override
    public SoundBuffer readAll() {
        ICodec current = this.codec;
        return current == null ? null : current.readAll();
    }

    @Override
    public boolean endOfStream() {
        ICodec current = this.codec;
        return current == null || current.endOfStream();
    }

    /** Raeumt den Codec des Klangs ab - nur einmal: CodecJOrbis vertraegt kein zweites Mal. */
    @Override
    public void cleanup() {
        ICodec current = this.codec;
        this.codec = null;
        if (current != null) {
            current.cleanup();
        }
    }

    @Override
    public AudioFormat getAudioFormat() {
        ICodec current = this.codec;
        return current == null ? null : current.getAudioFormat();
    }

    private static void close(InputStream in) {
        try {
            in.close();
        } catch (IOException e) {
            // egal
        }
    }
}
