package net.milchmann77.milifi.compat;

import java.io.DataOutputStream;
import java.io.IOException;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.SourceDataLine;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Mekanisms Walkie-Talkie (Mekanism 9.8.3: Sprechfunk ueber einen eigenen TCP-Port, Ton 16 kHz, 16 Bit, mono).
 * Aufgerufen aus den Klassen, die core/MekanismVoiceTransformer anpasst:
 * <ul>
 * <li>{@link #talking}: Mekanism fragte die Sprechtaste mit KeyBinding.isPressed ab - das gilt nur einmal je
 * Druecken, und die erste Abfrage verbrauchte es schon. Gesendet wurde darum nie etwas. Jetzt gilt sie, solange sie
 * gedrueckt ist und kein Fenster offen ist (sonst funkte jeder Buchstabe im Chat).</li>
 * <li>{@link #available}: wartet auf 20 ms Ton statt in einer Leerlaufschleife einen Kern auszulasten, und gibt nur
 * ganze Abtastwerte her.</li>
 * <li>{@link #send}: schickt jedes Stueck sofort ab (sonst sammelte Mekanism eine Viertelsekunde).</li>
 * <li>{@link #play}: hebt einen halben Abtastwert fuer das naechste Stueck auf. Java wirft sonst einen Fehler, und
 * Mekanism las den Rest des Stuecks als naechste Laenge - danach war alles Rauschen.</li>
 * <li>{@link #connecting}: Mekanism legte den Sprechfunk eines Gastes nur an, wenn der Gast ihn in der eigenen Config
 * eingeschaltet hatte. Jetzt immer; ob er laeuft, entscheidet wie bisher die Config des Servers beim Anmelden.</li>
 * </ul>
 * Mit der Einstellung aus verhaelt sich alles wie in Mekanism.
 */
@SideOnly(Side.CLIENT)
public final class MekanismVoice {

    /** 20 ms Ton (16 kHz, 2 Byte je Abtastwert). */
    static final int CHUNK = 640;
    /** So lange wartet {@link #available} hoechstens auf ein volles Stueck. */
    static final long MAX_WAIT_NANOS = 40000000L;

    private static final ThreadLocal<Rest> REST = new ThreadLocal<Rest>() {
        @Override
        protected Rest initialValue() {
            return new Rest();
        }
    };

    private MekanismVoice() {
    }

    private static boolean on() {
        return Milchmann77ConfigHandler.mekanismWalkieTalkie;
    }

    /** Statt voiceKey.isPressed() in VoiceInput.run: gedrueckt und kein Fenster offen. */
    public static boolean talking(KeyBinding key) {
        if (!on()) {
            return key.isPressed();
        }
        if (!key.isKeyDown()) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null || mc.currentScreen == null;
    }

    /** Statt AudioInputStream.available() in VoiceInput.run: wartet kurz auf ein Stueck, nur ganze Abtastwerte. */
    public static int available(AudioInputStream in) throws IOException {
        int n = in.available();
        if (!on()) {
            return n;
        }
        long end = System.nanoTime() + MAX_WAIT_NANOS;
        while (n < CHUNK && System.nanoTime() < end) {
            try {
                Thread.sleep(5L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            n = in.available();
        }
        int frame = Math.max(1, in.getFormat().getFrameSize());
        return n - n % frame;
    }

    /** Statt DataOutputStream.write(byte[]) in VoiceInput.run: dazu gleich abschicken. */
    public static void send(DataOutputStream out, byte[] data) throws IOException {
        out.write(data);
        if (on()) {
            out.flush();
        }
    }

    /**
     * Statt SourceDataLine.write in VoiceOutput.run: nur ganze Abtastwerte an Java, der Rest wartet auf das naechste
     * Stueck. Gibt alles als verbraucht zurueck (Mekanism wirft das Ergebnis ohnehin weg).
     */
    public static int play(SourceDataLine line, byte[] data, int off, int len) {
        if (!on()) {
            return line.write(data, off, len);
        }
        int frame = Math.min(Rest.MAX_FRAME, Math.max(1, line.getFormat().getFrameSize()));
        Rest rest = REST.get();
        int end = off + len;
        int i = off;
        while (rest.count > 0 && i < end) {
            rest.bytes[rest.count++] = data[i++];
            if (rest.count >= frame) {
                line.write(rest.bytes, 0, frame);
                rest.count = 0;
            }
        }
        int whole = (end - i) - (end - i) % frame;
        if (whole > 0) {
            line.write(data, i, whole);
            i += whole;
        }
        while (i < end) {
            rest.bytes[rest.count++] = data[i++];
        }
        return len;
    }

    /** Nach Mekanisms Abfrage seiner Config in ClientConnectionHandler.onConnection. */
    public static boolean connecting(boolean enabled, FMLNetworkEvent.ClientConnectedToServerEvent event) {
        return connecting(enabled, event.isLocal());
    }

    static boolean connecting(boolean enabled, boolean local) {
        return enabled || on() && !local;
    }

    /** Angefangener Abtastwert eines Wiedergabe-Fadens. */
    private static final class Rest {
        static final int MAX_FRAME = 16;
        final byte[] bytes = new byte[MAX_FRAME];
        int count;
    }
}
