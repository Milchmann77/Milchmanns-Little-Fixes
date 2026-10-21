package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.BiomeMusicRules;
import net.milchmann77.milifi.util.MusicDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.gui.GuiWinGame;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Musik, die zum Biom passt.
 *
 * Minecraft spielt seine Musik ueber den MusicTicker, und der kennt nur Menue,
 * Spiel, Kreativ, Nether und End. Hier laeuft deshalb ein eigener Spieler:
 * Er schaut regelmaessig, in welchem Biom man steht, sucht in den Regeln aus der
 * Config die passende Musik (BiomeMusicRules) und laesst den MusicDirector
 * entscheiden, wann ein Stueck beginnt, ausblendet oder Pause ist.
 *
 * Die Stuecke laufen als Klang der Kategorie Musik - der Musik-Regler in den
 * Optionen gilt also weiter. Ein- und ausgeblendet wird ueber die Lautstaerke
 * des Klangs, die Minecraft bei solchen Klaengen jeden Tick neu abfragt.
 *
 * Solange dieser Spieler zustaendig ist, schweigt die normale Spielmusik:
 * Was der MusicTicker an music.game und music.creative abspielen will, faellt
 * weg, und was beim Uebernehmen schon laeuft, wird gestoppt. Nie zwei Stuecke
 * gleichzeitig.
 *
 * Zustaendig ist er nur in den Dimensionen aus der Config, und nie dort, wo die
 * Dimension ihre eigene Musik mitbringt (Nether, End und alles, was ueber
 * WorldProvider.getMusicType eigene Musik spielt).
 *
 * Alles nur auf dem Client: kein Paket, nichts auf dem Server. Im LAN hoert
 * jeder die Musik seiner eigenen Umgebung.
 */
public class BiomeMusic {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /**
     * So lange gilt ein gestartetes Stueck als laufend, auch wenn es noch nicht
     * zu hoeren ist - ein Stream braucht einen Moment, bis er anlaeuft.
     */
    private static final int START_GRACE = 40;

    /** Alle so viele Ticks wird das Biom neu angesehen. */
    private static final int LOOK_EVERY = 10;

    private final MusicDirector director = new MusicDirector(new Random());

    @Nullable
    private String[] rulesFrom;
    private BiomeMusicRules rules;

    /** Das laufende Stueck, oder null. */
    @Nullable
    private Track track;
    private int sinceStart;

    /** Schweigt die normale Spielmusik gerade? */
    private boolean inCharge;

    private int look;
    @Nullable
    private String wanted;

    /** Musik, die in keiner sounds.json steht - nur einmal melden. */
    private final Set<String> missing = new HashSet<String>();

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.isGamePaused()) {
            return;   // Pausenmenue im Einzelspieler: die Zeit steht, die Musik auch
        }
        this.director.configure(
                seconds(Milchmann77ConfigHandler.biomeMusicSwitchDelay),
                seconds(Milchmann77ConfigHandler.biomeMusicFadeOut),
                seconds(Milchmann77ConfigHandler.biomeMusicFadeIn),
                seconds(Milchmann77ConfigHandler.biomeMusicPauseMin),
                seconds(Milchmann77ConfigHandler.biomeMusicPauseMax));

        String wanted = wanted(mc);
        boolean running = this.track != null
                && (++this.sinceStart <= START_GRACE || mc.getSoundHandler().isSoundPlaying(this.track));

        MusicDirector.Action action = this.director.tick(wanted, running);
        if (action == MusicDirector.Action.START) {
            stop();
            start(mc, this.director.playing());
        } else if (action == MusicDirector.Action.STOP || this.director.playing() == null) {
            stop();   // ausgeblendet - oder von selbst zu Ende
        }

        boolean inCharge = wanted != null || this.director.playing() != null;
        if (inCharge && !this.inCharge) {
            // Laeuft schon ein Stueck von Minecraft, wuerde es sich mit unserem ueberlagern.
            mc.getSoundHandler().stop("minecraft:music.game", SoundCategory.MUSIC);
            mc.getSoundHandler().stop("minecraft:music.creative", SoundCategory.MUSIC);
        }
        this.inCharge = inCharge;
    }

    /** Die normale Spielmusik faellt weg, solange die Biommusik zustaendig ist. */
    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent event) {
        if (!this.inCharge || event.getSound() == null || event.getSound() == this.track) {
            return;
        }
        ResourceLocation location = event.getSound().getSoundLocation();
        if ("minecraft".equals(location.getResourceDomain())
                && ("music.game".equals(location.getResourcePath())
                        || "music.creative".equals(location.getResourcePath()))) {
            event.setResultSound(null);
        }
    }

    /** Welt verlassen oder Dimension gewechselt: von vorn. */
    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            return;
        }
        stop();
        this.director.reset();
        this.inCharge = false;
        this.look = 0;
        this.wanted = null;
    }

    /** Die Musik, die hier passt - oder null, wenn hier keine Biommusik spielt. */
    @Nullable
    private String wanted(Minecraft mc) {
        if (!Milchmann77ConfigHandler.biomeMusicEnabled || mc.world == null || mc.player == null
                || mc.currentScreen instanceof GuiWinGame) {
            this.look = 0;
            return null;
        }
        WorldProvider provider = mc.world.provider;
        if (provider.getMusicType() != null || !allowed(provider.getDimension())) {
            this.look = 0;   // die Dimension spielt ihre eigene Musik
            return null;
        }
        if (this.look-- > 0) {
            return this.wanted;
        }
        this.look = LOOK_EVERY;
        String current = this.director.playing() != null ? this.director.playing() : this.director.stable();
        this.wanted = rules().pick(types(mc), current);
        return this.wanted;
    }

    /** Die Biomtypen an der Stelle des Spielers, in Grossbuchstaben. */
    private static Set<String> types(Minecraft mc) {
        Set<String> names = new HashSet<String>();
        try {
            Biome biome = mc.world.getBiome(new BlockPos(mc.player));
            for (BiomeDictionary.Type type : BiomeDictionary.getTypes(biome)) {
                names.add(type.getName().toUpperCase(Locale.ROOT));
            }
        } catch (RuntimeException e) {
            // Ein Biom ohne Namen oder Eintrag: dann eben ohne Typen - es gilt "*".
        }
        return names;
    }

    private static boolean allowed(int dimension) {
        for (int id : Milchmann77ConfigHandler.biomeMusicDimensions) {
            if (id == dimension) {
                return true;
            }
        }
        return false;
    }

    /** Die Regeln - neu gelesen, sobald sie in der Config geaendert wurden. */
    private BiomeMusicRules rules() {
        String[] lines = Milchmann77ConfigHandler.biomeMusicRules;
        if (this.rules == null || lines != this.rulesFrom) {
            List<String> problems = new ArrayList<String>();
            this.rules = BiomeMusicRules.parse(lines, problems);
            this.rulesFrom = lines;
            for (String problem : problems) {
                LOG.warn("Biommusik: {}", problem);
            }
            Set<String> known = new HashSet<String>();
            for (BiomeDictionary.Type type : BiomeDictionary.Type.getAll()) {
                known.add(type.getName().toUpperCase(Locale.ROOT));
            }
            for (String type : this.rules.types()) {
                if (!known.contains(type)) {
                    LOG.warn("Biommusik: den Biomtyp {} kennt kein Biom - die Regel greift nie.", type);
                }
            }
        }
        return this.rules;
    }

    private void start(Minecraft mc, @Nullable String music) {
        if (music == null) {
            return;
        }
        ResourceLocation location = new ResourceLocation(BiomeMusicRules.location(music));
        if (mc.getSoundHandler().getAccessor(location) == null) {
            // Ohne Eintrag in einer sounds.json gibt es nichts zu spielen. Der
            // Director haelt das fuer ein beendetes Stueck und wartet die Pause ab.
            if (this.missing.add(location.toString())) {
                LOG.warn("Biommusik: {} steht in keiner sounds.json - dort spielt keine Musik.", location);
            }
            return;
        }
        this.track = new Track(location, this.director);
        this.sinceStart = 0;
        mc.getSoundHandler().playSound(this.track);
    }

    private void stop() {
        if (this.track != null) {
            this.track.finish();
            this.track = null;
        }
    }

    private static int seconds(int seconds) {
        return Math.max(0, seconds) * 20;
    }

    /**
     * Ein Stueck Musik. Es folgt dem Spieler, damit auch Mono-Dateien mittig
     * klingen, und nimmt seine Lautstaerke jeden Tick vom Director.
     */
    static final class Track extends PositionedSound implements ITickableSound {

        private final MusicDirector director;
        private boolean done;

        Track(ResourceLocation location, MusicDirector director) {
            super(location, SoundCategory.MUSIC);
            this.director = director;
            this.attenuationType = ISound.AttenuationType.NONE;
            this.repeat = false;
            this.repeatDelay = 0;
            this.volume = director.volume();
            this.pitch = 1.0F;
            follow();
        }

        @Override
        public void update() {
            if (!this.done) {
                this.volume = this.director.volume();
                follow();
            }
        }

        private void follow() {
            Entity view = Minecraft.getMinecraft().getRenderViewEntity();
            if (view != null) {
                this.xPosF = (float) view.posX;
                this.yPosF = (float) (view.posY + view.getEyeHeight());
                this.zPosF = (float) view.posZ;
            }
        }

        @Override
        public boolean isDonePlaying() {
            return this.done;
        }

        void finish() {
            this.done = true;
        }
    }
}
