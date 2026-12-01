package net.milchmann77.milifi.audio;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.annotation.Nullable;

/**
 * Die Formate, die milifi als Musik abspielt - erkannt am Inhalt, nie an der
 * Endung:
 *
 *   OGG  Ogg Vorbis, wie Minecraft selbst (nicht Opus oder FLAC in Ogg)
 *   MP3  MPEG-1 Layer III mit 32, 44,1 oder 48 kHz (MP2 und MP1 ebenso) - der
 *        Decoder in audio/mp3; MPEG-2 und 2.5 (bis 24 kHz) gehen nicht
 *   WAV  PCM mit 8 oder 16 Bit, Mono oder Stereo - mehr liest Java 8 nicht,
 *        und mehr nimmt OpenAL nicht
 *
 * check prueft eine heruntergeladene Datei ganz (util/MusicDownloads), guess
 * und problem schauen beim Abspielen nur auf den Anfang (client/MusicCodec).
 */
public enum MusicFormat {

    OGG(".ogg"),
    MP3(".mp3"),
    MP2(".mp2"),
    MP1(".mp1"),
    WAV(".wav");

    /** Die Endungen, unter denen ein Stueck liegen kann - in dieser Reihenfolge wird gesucht. */
    public static final String[] ENDINGS = {".ogg", ".mp3", ".wav", ".mp2", ".mp1"};

    /** So viel vom Anfang lesen guess und problem: Darin stehen der Kopf von Vorbis und der fmt-Abschnitt. */
    public static final int HEAD_BYTES = 4096;

    /** So viel vom Anfang liest check. */
    static final int CHECK_BYTES = 64 * 1024;

    /** Die Endung der Datei: .ogg, .mp3 ... */
    public final String ending;

    MusicFormat(String ending) {
        this.ending = ending;
    }

    /**
     * Was die ersten Bytes versprechen: OGG, WAV oder MP3 (fuer jedes MPEG-Audio,
     * auch mit ID3-Tag davor) - null, wenn nichts davon.
     */
    @Nullable
    public static MusicFormat guess(byte[] head, int length) {
        if (length >= 4 && head[0] == 'O' && head[1] == 'g' && head[2] == 'g' && head[3] == 'S') {
            return OGG;
        }
        if (length >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'A' && head[10] == 'V' && head[11] == 'E') {
            return WAV;
        }
        if (length >= 3 && head[0] == 'I' && head[1] == 'D' && head[2] == '3') {
            return MP3;
        }
        if (length >= 2 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0) {
            return MP3;
        }
        return null;
    }

    /**
     * Was am Anfang einer Ogg- oder WAV-Datei sicher nicht spielt, als Text -
     * null, wenn nichts dagegen spricht (bei MP3 sieht das erst Mp3Codec).
     */
    @Nullable
    public static String problem(@Nullable MusicFormat format, byte[] head, int length) {
        if (format == OGG) {
            return vorbisProblem(head, length);
        }
        if (format == WAV) {
            return wavProblem(head, length, false);
        }
        return null;
    }

    /**
     * Prueft eine ganze Datei: das Format, wenn milifi sie abspielen kann -
     * sonst eine IOException, die sagt, warum nicht.
     */
    public static MusicFormat check(File file) throws IOException {
        byte[] head = new byte[CHECK_BYTES];
        int length;
        InputStream in = new FileInputStream(file);
        try {
            length = MpegAudio.readFully(in, head, 0, head.length);
        } finally {
            in.close();
        }
        MusicFormat guess = guess(head, length);
        if (guess == OGG || guess == WAV) {
            String problem = guess == OGG ? vorbisProblem(head, length) : wavProblem(head, length, true);
            if (problem != null) {
                throw new IOException(problem);
            }
            return guess;
        }
        // MPEG auch dann suchen, wenn vorne etwas anderes steht
        int layer;
        in = new FileInputStream(file);
        try {
            layer = MpegAudio.firstLayer(in);
        } finally {
            in.close();
        }
        if (layer == 3) {
            return MP3;
        }
        if (layer == 2) {
            return MP2;
        }
        if (layer == 1) {
            return MP1;
        }
        if (guess == MP3) {
            throw new IOException("eine MP3-Datei, aber nicht MPEG-1 mit 32, 44,1 oder 48 kHz (etwa 22 oder 24 kHz)");
        }
        throw new IOException("weder Ogg Vorbis noch MP3 noch WAV - stimmt der Link?");
    }

    /** Der erste Ogg-Abschnitt traegt den Kopf von Vorbis ("\1vorbis")? */
    @Nullable
    static String vorbisProblem(byte[] head, int length) {
        if (length >= 27) {
            int at = 27 + (head[26] & 0xFF);
            if (at + 7 <= length && head[at] == 1 && head[at + 1] == 'v' && head[at + 2] == 'o' && head[at + 3] == 'r'
                    && head[at + 4] == 'b' && head[at + 5] == 'i' && head[at + 6] == 's') {
                return null;
            }
        }
        return "eine Ogg-Datei, aber kein Vorbis (etwa Opus oder FLAC)";
    }

    /**
     * RIFF/WAVE mit einem fmt-Abschnitt fuer PCM, 1 oder 2 Kanaele, 8 oder 16
     * Bit? Steht kein fmt-Abschnitt im Gelesenen, zaehlt das nur bei whole.
     */
    @Nullable
    static String wavProblem(byte[] head, int length, boolean whole) {
        int at = 12;
        while (at + 8 <= length) {
            int size = le32(head, at + 4);
            if (head[at] == 'f' && head[at + 1] == 'm' && head[at + 2] == 't' && head[at + 3] == ' ') {
                if (size < 16 || at + 24 > length) {
                    break;
                }
                int format = le16(head, at + 8);
                int channels = le16(head, at + 10);
                int bits = le16(head, at + 22);
                if (format != 1) {
                    return "eine WAV-Datei, aber kein einfaches PCM (Format " + format
                            + (format == 0xFFFE ? ", \"Extensible\"" : "") + "; als PCM mit 16 Bit gespeichert geht sie)";
                }
                if (channels < 1 || channels > 2 || (bits != 8 && bits != 16)) {
                    return "eine WAV-Datei mit " + channels + " Kanaelen und " + bits
                            + " Bit (es gehen nur Mono oder Stereo mit 8 oder 16 Bit)";
                }
                return null;
            }
            long next = (long) at + 8 + size + (size & 1);
            if (size < 0 || next > length) {
                break;
            }
            at = (int) next;
        }
        return whole ? "eine WAV-Datei ohne lesbaren fmt-Abschnitt" : null;
    }

    static int le16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    static int le32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }
}
