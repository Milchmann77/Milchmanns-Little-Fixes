package net.milchmann77.milifi.client;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.ByteOrder;
import java.util.Arrays;

import javax.sound.sampled.AudioFormat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.audio.MpegAudio;
import net.milchmann77.milifi.audio.mp3.Sound;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import paulscode.sound.ICodec;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;

/**
 * MP3 (auch MP2 und MP1) fuer Minecrafts Klangsystem (Paulscode), mit dem
 * Decoder aus audio/mp3. Wird nie fuer sich angemeldet: client/MusicCodec
 * reicht ihm die Biommusik, die keine Ogg-Datei ist.
 *
 * Liefert 16 Bit wie die Codecs von Minecraft, in der Byte-Reihenfolge des
 * Rechners (wie CodecWav) - reverseByteOrder braucht es deshalb nicht. Ein
 * kaputter Frame mitten im Stueck beendet nur das Stueck, nie den Klang-Thread.
 */
@SideOnly(Side.CLIENT)
public class Mp3Codec implements ICodec {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** readAll nimmt nicht mehr - Biommusik wird ohnehin gestreamt. */
    static final int MAX_ALL = 64 * 1024 * 1024;

    /**
     * So viel wird auf einmal aus dem Decoder gelesen: ein Frame in Stereo.
     * Bricht er ab, ist nur das verloren, was er in diesem Aufruf schon lieferte.
     */
    static final int CHUNK = 1152 * 4;

    private volatile InputStream stream;
    private volatile Sound sound;
    private volatile AudioFormat format;
    private volatile boolean initialized;
    private volatile boolean endOfStream;
    /** Bytes je Abtastung ueber alle Kanaele: 2 oder 4. */
    private int frameBytes = 2;
    private String name = "?";

    public Mp3Codec() {
    }

    @Override
    public void reverseByteOrder(boolean b) {
    }

    @Override
    public boolean initialize(URL url) {
        cleanup();
        if (url == null) {
            return false;
        }
        try {
            return initialize(url.openStream(), url.toString(), true);
        } catch (IOException e) {
            LOG.warn("Biommusik: {} laesst sich nicht oeffnen: {}", url, e.toString());
            return false;
        }
    }

    /**
     * Mit einem schon geoeffneten Strom (MusicCodec hat hineingeschaut) -
     * claimed: sah er wie MP3 aus? Schliesst ihn, wenn es nicht geht.
     */
    boolean initialize(InputStream in, String name, boolean claimed) {
        cleanup();
        this.name = name;
        try {
            InputStream audio = MpegAudio.toFirstFrame(in instanceof BufferedInputStream ? in : new BufferedInputStream(in, 65536));
            if (audio == null) {
                if (claimed) {
                    LOG.warn("Biommusik: {} ist kein MP3, das milifi spielen kann (MPEG-1 mit 32, 44,1 oder 48 kHz).", name);
                } else {
                    LOG.warn("Biommusik: {} ist weder Ogg Vorbis noch MP3 noch WAV - es spielt nicht.", name);
                }
                close(in);
                return false;
            }
            Sound decoded = new Sound(audio);
            this.frameBytes = decoded.isStereo() ? 4 : 2;
            this.format = new AudioFormat(decoded.getSamplingFrequency(), 16, decoded.isStereo() ? 2 : 1, true, false);
            this.sound = decoded;
            this.stream = audio;
            this.endOfStream = false;
            this.initialized = true;
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.warn("Biommusik: {} laesst sich nicht abspielen: {}", name, e.toString());
            close(in);
            return false;
        }
    }

    @Override
    public boolean initialized() {
        return initialized;
    }

    @Override
    public SoundBuffer read() {
        int size = SoundSystemConfig.getStreamingBufferSize();
        byte[] buffer = new byte[Math.max(4096, size - size % 4)];
        int filled = fill(buffer);
        if (filled <= 0) {
            return null;
        }
        return new SoundBuffer(nativeOrder(filled == buffer.length ? buffer : Arrays.copyOf(buffer, filled)), format);
    }

    @Override
    public SoundBuffer readAll() {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        while (!endOfStream && all.size() < MAX_ALL) {
            int filled = fill(buffer);
            if (filled <= 0) {
                break;
            }
            all.write(buffer, 0, filled);
        }
        if (all.size() == 0) {
            return null;
        }
        return new SoundBuffer(nativeOrder(all.toByteArray()), format);
    }

    /** Fuellt buffer, so weit es geht; gibt zurueck, wie viele Bytes ganzer Abtastungen es sind. */
    private int fill(byte[] buffer) {
        Sound decoded = this.sound;
        if (decoded == null || endOfStream) {
            endOfStream = true;
            return 0;
        }
        int filled = 0;
        try {
            while (filled < buffer.length) {
                int n = decoded.read(buffer, filled, Math.min(CHUNK, buffer.length - filled));
                if (n < 0) {
                    endOfStream = true;
                    break;
                }
                filled += n;
            }
        } catch (EOFException e) {
            endOfStream = true;   // der letzte Frame ist abgeschnitten - kommt oft vor
        } catch (IOException | RuntimeException e) {
            endOfStream = true;
            LOG.warn("Biommusik: {} bricht ab ({}) - das Stueck endet hier.", name, e.toString());
        }
        return filled - filled % frameBytes;
    }

    /** Der Decoder liefert Little Endian; auf einem Big-Endian-Rechner umdrehen. */
    static byte[] nativeOrder(byte[] data) {
        if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
            return data;
        }
        for (int i = 0; i + 1 < data.length; i += 2) {
            byte b = data[i];
            data[i] = data[i + 1];
            data[i + 1] = b;
        }
        return data;
    }

    @Override
    public boolean endOfStream() {
        return endOfStream;
    }

    @Override
    public void cleanup() {
        InputStream in = this.stream;
        this.stream = null;
        this.sound = null;
        this.initialized = false;
        this.endOfStream = true;
        close(in);
    }

    @Override
    public AudioFormat getAudioFormat() {
        return format;
    }

    private static void close(InputStream in) {
        if (in != null) {
            try {
                in.close();
            } catch (IOException e) {
                // egal
            }
        }
    }
}
