package net.milchmann77.milifi.audio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;

/**
 * Findet in einer Datei das MPEG-Audio (MP3, auch MP2 und MP1), das der
 * Decoder in audio/mp3 abspielen kann: MPEG-1 mit 32, 44,1 oder 48 kHz. MPEG-2
 * und 2.5 (16 bis 24 kHz und weniger) kann er nicht.
 *
 * Vor dem ersten Frame duerfen ID3v2-Tags stehen - auch grosse mit Titelbild,
 * die werden uebersprungen - und etwas Muell. Ein Frame zaehlt erst, wenn
 * direkt hinter ihm der naechste passende beginnt: In einem Titelbild oder
 * einer Fehlerseite fangen sonst gern ein paar Bytes zufaellig wie ein Kopf an.
 */
public final class MpegAudio {

    /** So weit wird hinter den ID3-Tags nach dem ersten Frame gesucht. */
    public static final int SEARCH = 64 * 1024;

    /** Mehr ID3-Tags hintereinander nimmt niemand. */
    static final int MAX_TAGS = 8;

    /** kbit/s je Schicht (Layer I, II, III) und Index im Kopf; 0 = "free format". */
    private static final int[][] BITRATES = {
        {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448},
        {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384},
        {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320}
    };

    private static final int[] RATES = {44100, 48000, 32000};

    private MpegAudio() {
    }

    /**
     * Ein Kopf von MPEG-1 Layer I, II oder III mit bekannter Bitrate und
     * Abtastrate - so, wie ihn audio/mp3/Decoder annimmt.
     */
    public static boolean isHeader(int header) {
        if ((header >>> 19) != 0x1FFF) {
            return false;
        }
        int layer = (header >>> 17) & 3;
        int bitrate = (header >>> 12) & 15;
        int rate = (header >>> 10) & 3;
        return layer != 0 && bitrate != 0 && bitrate != 15 && rate != 3;
    }

    /** Die Schicht eines gueltigen Kopfs: 1, 2 oder 3. */
    public static int layer(int header) {
        return 4 - ((header >>> 17) & 3);
    }

    /** Wie lang der Frame hinter einem gueltigen Kopf ist, Kopf eingeschlossen. */
    public static int frameLength(int header) {
        int layer = layer(header);
        int bitrate = BITRATES[layer - 1][(header >>> 12) & 15] * 1000;
        int rate = RATES[(header >>> 10) & 3];
        int padding = (header >>> 9) & 1;
        return layer == 1 ? (12 * bitrate / rate + padding) * 4 : 144 * bitrate / rate + padding;
    }

    /** Gehoeren zwei Koepfe zum selben Strom: Schicht, Abtastrate, Mono oder nicht? */
    public static boolean sameStream(int a, int b) {
        return ((a ^ b) & 0x00060C00) == 0 && (((a >>> 6) & 3) == 3) == (((b >>> 6) & 3) == 3);
    }

    /** Die 4 Bytes ab at als Zahl. */
    static int read32(byte[] data, int at) {
        return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | (data[at + 3] & 0xFF);
    }

    /**
     * Wo der erste Frame beginnt, hinter dem direkt ein passender zweiter
     * steht - in data[from, to). -1, wenn keiner.
     */
    public static int firstFrame(byte[] data, int from, int to) {
        for (int at = from; at + 4 <= to; at++) {
            if ((data[at] & 0xFF) != 0xFF) {
                continue;
            }
            int header = read32(data, at);
            if (!isHeader(header)) {
                continue;
            }
            int next = at + frameLength(header);
            if (next + 4 <= to) {
                int second = read32(data, next);
                if (isHeader(second) && sameStream(header, second)) {
                    return at;
                }
            }
        }
        return -1;
    }

    /**
     * Wie lang ein ID3v2-Tag ist, das mit diesen 10 Bytes anfaengt (Kopf und
     * Fuss eingeschlossen) - 0, wenn dort keins anfaengt.
     */
    public static int id3v2Length(byte[] head) {
        if (head[0] != 'I' || head[1] != 'D' || head[2] != '3' || (head[3] & 0xFF) == 0xFF || (head[4] & 0xFF) == 0xFF) {
            return 0;
        }
        int size = 0;
        for (int i = 6; i < 10; i++) {
            if ((head[i] & 0x80) != 0) {
                return 0;
            }
            size = size << 7 | head[i];
        }
        boolean footer = (head[5] & 0x10) != 0;
        return 10 + size + (footer ? 10 : 0);
    }

    /**
     * Ueberspringt ID3v2-Tags und alles bis zum ersten Frame (siehe
     * firstFrame). Gibt einen Strom zurueck, der genau dort anfaengt - oder
     * null, wenn in den ersten SEARCH Bytes keiner ist. Schliesst in nie.
     */
    public static InputStream toFirstFrame(InputStream in) throws IOException {
        byte[] head = new byte[10];
        for (int tags = 0; ; tags++) {
            int got = readFully(in, head, 0, head.length);
            int tag = got == head.length && tags < MAX_TAGS ? id3v2Length(head) : 0;
            if (tag == 0) {
                byte[] window = new byte[SEARCH];
                System.arraycopy(head, 0, window, 0, got);
                int length = got + readFully(in, window, got, window.length - got);
                int at = firstFrame(window, 0, length);
                if (at < 0) {
                    return null;
                }
                return new SequenceInputStream(new ByteArrayInputStream(window, at, length - at), in);
            }
            skipFully(in, tag - head.length);
        }
    }

    /**
     * Die Schicht (1, 2 oder 3) des ersten Frames in diesem Strom - 0, wenn
     * dort kein MPEG-1-Audio ist. Liest den Strom an, schliesst ihn nicht.
     */
    public static int firstLayer(InputStream in) throws IOException {
        InputStream audio = toFirstFrame(in);
        if (audio == null) {
            return 0;
        }
        byte[] head = new byte[4];
        return readFully(audio, head, 0, 4) == 4 ? layer(read32(head, 0)) : 0;
    }

    static int readFully(InputStream in, byte[] buffer, int offset, int length) throws IOException {
        int done = 0;
        while (done < length) {
            int n = in.read(buffer, offset + done, length - done);
            if (n < 0) {
                break;
            }
            done += n;
        }
        return done;
    }

    static void skipFully(InputStream in, long count) throws IOException {
        while (count > 0) {
            long n = in.skip(count);
            if (n <= 0) {
                if (in.read() < 0) {
                    return;
                }
                n = 1;
            }
            count -= n;
        }
    }
}
