package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.event.entity.living.PotionEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Laesst Trankeffekte sich addieren statt sich zu ueberschreiben.
 *
 * Vanilla ruft in EntityLivingBase.addPotionEffect die Methode
 * PotionEffect.combine() auf, und die nimmt bei gleicher Stufe nur das
 * Maximum beider Dauern. Zwei Acht-Minuten-Traenke ergeben deshalb acht
 * Minuten statt sechzehn.
 *
 * Der Ansatzpunkt ist PotionAddedEvent. Forge feuert das Event, bevor
 * combine() laeuft - die Restdauer des bereits aktiven Effekts ist dort also
 * noch unveraendert lesbar. Alles Noetige passt damit in ein einziges Event:
 *
 *   gleiche Stufe   -> Dauern addieren. Wir setzen die Summe vorab; Vanillas
 *                      combine() nimmt danach das Maximum und laesst sie
 *                      stehen, und onChangedPotionEffect schickt die neue
 *                      Dauer von selbst an den Client.
 *   hoehere Stufe   -> verdraengt die laufende. Vanilla wirft deren Restzeit
 *                      weg, wir legen sie vorher auf einen Stapel.
 *   schwaechere St. -> Vanilla ignoriert sie. Wir heben sie fuer spaeter auf.
 *
 * Laeuft die starke Stufe ab, nimmt der Stapel die naechststaerkere wieder
 * auf. Die schwaechere Stufe ruht in der Zwischenzeit, ihre Restzeit laeuft
 * also nicht mit ab.
 *
 * Verweiltraenke bekommen eine Vorbehandlung: ihre Wolke wendet den Effekt
 * mehrfach an, waehrend sie schrumpft, deshalb wird die Einzeldauer vorher
 * geteilt - siehe onPotionApplicable.
 *
 * Fuer einzelne Effekte aus der Config gilt eine Sonderregel: dort addiert
 * sich auch die STUFE. Absorption ist der klassische Fall - zwei verzauberte
 * goldene Aepfel geben damit Absorption VIII und 16 goldene Herzen statt
 * zweimal derselben 8.
 *
 * Bei Absorption kommen dabei nur die Herzen der neuen Stufen dazu, je Stufe
 * zwei. Vanilla nimmt nach jeder Aenderung die Herzen der neuen Stufe ab und
 * setzt sie wieder voll auf - wer seine gelben Herzen schon verbraucht hatte,
 * bekaeme sie damit alle zurueck. Was Vanilla zu viel gibt, ziehen wir am Ende
 * des Server-Ticks wieder ab (keepAbsorption).
 *
 * Nichts addiert sich, wenn ein Effekt nur laufend aufgefrischt wird: IC2
 * setzt seine Strahlung jeden Tick neu, solange man Uran traegt, Ruestung und
 * Ringe tun Aehnliches. Erkannt wird das daran, dass derselbe Effekt binnen
 * weniger Ticks wiederkommt (Trinken dauert 32 Ticks, Traenke bleiben also
 * unberuehrt) - und an einer Liste von Effekten, die nie addieren. Dann gilt
 * Vanilla: die laengere Dauer bleibt. Die Wolke eines Verweiltranks wirkt
 * alle 20 Ticks; fuer sie gilt ein Fenster knapp darunter, damit sie sich
 * weiter addiert.
 *
 * Der Stapel haengt in den ForgeData des Lebewesens. Der Teil wird mit der
 * Welt gespeichert, ueberlebt also das Ausloggen, wird beim Tod aber nicht
 * mitkopiert - genau wie die Effekte selbst.
 */
public class PotionStackHandler {

    private static final String STACK_TAG = "MilifiPotionStack";
    private static final String KEY_POTION = "Potion";
    private static final String KEY_AMP = "Amp";
    private static final String KEY_DUR = "Dur";
    private static final String KEY_AMBIENT = "Amb";
    private static final String KEY_PARTICLES = "Par";

    /** NBT-Typkennungen: 9 = Liste, 10 = Compound. */
    private static final int NBT_LIST = 9;
    private static final int NBT_COMPOUND = 10;

    /** So viele verschiedene Stufen merken wir uns hoechstens je Effekt. */
    private static final int MAX_ENTRIES_PER_POTION = 8;

    /** Harte Obergrenze, damit die Addition nie in den Ueberlauf laeuft. */
    private static final int HARD_CEILING = Integer.MAX_VALUE / 2;

    /**
     * Hoechster uebertragbarer Verstaerker. NBT und das Netzwerkpaket geben
     * ihn als einzelnes Byte weiter - darueber kaeme er beim Client negativ an.
     */
    private static final int HARD_MAX_AMPLIFIER = 127;

    /** Schuetzt das eigene Nachlegen davor, sich selbst wieder abzufangen. */
    private static boolean rescaling = false;

    /**
     * Eine Effektwolke wirkt auf dasselbe Lebewesen hoechstens alle so viele
     * Ticks (reapplicationDelay in EntityAreaEffectCloud).
     */
    private static final int CLOUD_REAPPLICATION_TICKS = 20;

    /** Zwischenspeicher der Config-Liste, damit nicht jedes Mal geparst wird. */
    private static String[] additiveSource = null;
    private static Set<String> additiveNames = Collections.emptySet();

    /** Dasselbe fuer die Liste der Effekte, die nie addieren. */
    private static String[] excludedSource = null;
    private static Set<String> excludedNames = Collections.emptySet();

    /**
     * Wann ein Lebewesen einen Effekt zuletzt bekam (Weltzeit) - fuer das
     * Auffrisch-Fenster. Nur im Speicher; verschwindet mit dem Lebewesen.
     */
    private static final Map<EntityLivingBase, Map<Potion, Long>> LAST_ARRIVAL =
            new WeakHashMap<EntityLivingBase, Map<Potion, Long>>();

    /** Effekte, deren schwaechere Stufe im naechsten Tick anlaufen soll. */
    private static final List<PendingResume> RESUMES = new ArrayList<PendingResume>();

    /**
     * Absorption, die Vanilla in diesem Tick zu viel aufgefuellt hat - je
     * Lebewesen. Wird am Ende des Server-Ticks abgezogen und geleert.
     */
    private static final Map<EntityLivingBase, Float> ABSORPTION_EXCESS = new HashMap<EntityLivingBase, Float>();

    private static final class PendingResume {
        private final EntityLivingBase entity;
        private final Potion potion;

        private PendingResume(EntityLivingBase entity, Potion potion) {
            this.entity = entity;
            this.potion = potion;
        }
    }

    // ------------------------------------------------------------------
    // Verweiltraenke: Einzeldauer kuerzen, bevor irgendetwas passiert
    // ------------------------------------------------------------------

    /**
     * Eine Effektwolke wendet ihren Effekt mehrfach an, waehrend sie schrumpft -
     * bei senkrechtem Wurf genau fuenfmal, weil sie mit Radius 3,0 startet und
     * je Anwendung 0,5 verliert. Zusammen mit der Dauer-Addition waere das die
     * fuenffache Wirkung eines getrunkenen Tranks, deshalb wird hier geteilt.
     *
     * Der Eingriff sitzt bewusst in PotionApplicableEvent: dort ist noch nichts
     * geschehen, wir koennen Vanilla absagen und den gekuerzten Effekt selbst
     * nachlegen. Spaeter ginge es nicht mehr - combine() kann eine Dauer nur
     * verlaengern, nie verkuerzen.
     */
    @SubscribeEvent
    public void onPotionApplicable(PotionEvent.PotionApplicableEvent event) {
        if (rescaling || !Milchmann77ConfigHandler.potionStackingEnabled) {
            return;
        }

        // Auch bei 1 (keine Kuerzung) legen wir selbst nach - so erkennt
        // onPotionAdded die Wolke, und ihre Anwendungen addieren sich weiter.
        int divisor = Math.max(1, Milchmann77ConfigHandler.potionStackingLingeringDivisor);

        EntityLivingBase entity = event.getEntityLiving();
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return;
        }

        PotionEffect incoming = event.getPotionEffect();
        if (incoming == null || incoming.getPotion() == null || incoming.getDuration() <= 1) {
            return;
        }
        if (!isInsideLingeringCloud(entity)) {
            return;
        }

        PotionEffect scaled = new PotionEffect(incoming.getPotion(),
                Math.max(1, incoming.getDuration() / divisor),
                incoming.getAmplifier(),
                incoming.getIsAmbient(),
                incoming.doesShowParticles());

        rescaling = true;
        try {
            entity.addPotionEffect(scaled);
        } finally {
            rescaling = false;
        }

        // Vanilla soll den ungekuerzten Effekt nicht mehr anwenden.
        event.setResult(Event.Result.DENY);
    }

    /**
     * Steckt das Lebewesen gerade in einer Effektwolke?
     *
     * Wer selbst trinkt oder isst, waehrend er in einer Wolke steht, wird
     * ausgenommen - sein Trank soll die volle Dauer behalten. Waehrend
     * onItemUseFinish laeuft, ist die Hand noch aktiv, die Pruefung greift also.
     */
    private static boolean isInsideLingeringCloud(EntityLivingBase entity) {
        if (entity.isHandActive()) {
            return false;
        }

        AxisAlignedBB box = entity.getEntityBoundingBox();
        List<EntityAreaEffectCloud> clouds =
                entity.world.getEntitiesWithinAABB(EntityAreaEffectCloud.class, box.grow(2.0D));

        for (EntityAreaEffectCloud cloud : clouds) {
            if (cloud.isDead) {
                continue;
            }
            float radius = cloud.getRadius();
            double dx = entity.posX - cloud.posX;
            double dz = entity.posZ - cloud.posZ;
            // Dieselbe Pruefung wie in EntityAreaEffectCloud: nur waagerecht,
            // die Hoehe deckt der Schnitt der Huellkoerper ab.
            if (dx * dx + dz * dz <= (double) (radius * radius)
                    && box.intersects(cloud.getEntityBoundingBox())) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Effekt kommt an
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onPotionAdded(PotionEvent.PotionAddedEvent event) {
        if (!Milchmann77ConfigHandler.potionStackingEnabled) {
            return;
        }

        EntityLivingBase entity = event.getEntityLiving();
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return;
        }

        PotionEffect incoming = event.getPotionEffect();
        PotionEffect active = event.getOldPotionEffect();

        // Jede Ankunft merken, auch die erste - so ist eine Quelle, die den
        // Effekt laufend neu setzt, schon beim zweiten Mal erkannt.
        boolean refreshed = incoming != null && incoming.getPotion() != null
                && arrivedRecently(entity, incoming.getPotion(), refreshWindow());

        if (incoming == null || active == null) {
            // Ohne laufenden Effekt gibt es nichts zu addieren.
            return;
        }

        // Leuchtfeuer und aehnliche Dauerquellen markieren ihre Effekte als
        // ambient. Sie wenden alle vier Sekunden neu an und wuerden sich sonst
        // ohne Ende aufaddieren.
        if (Milchmann77ConfigHandler.potionStackingIgnoreAmbient
                && (incoming.getIsAmbient() || active.getIsAmbient())) {
            return;
        }

        Potion potion = incoming.getPotion();
        if (potion == null) {
            return;
        }

        // Laufend aufgefrischt oder ausgenommen: wie in Vanilla, die laengere
        // Dauer bleibt, nichts wird addiert und nichts auf den Stapel gelegt.
        if (refreshed || isExcluded(potion)) {
            return;
        }

        int activeAmp = active.getAmplifier();
        int incomingAmp = incoming.getAmplifier();

        if (isLevelAdditive(potion)) {
            // Stufe 4 + Stufe 4 soll Stufe 8 ergeben. In Verstaerker-Zahlen,
            // die bei 0 beginnen, heisst das 3 + 3 + 1 = 7.
            int mergedAmp = clampAmplifier(activeAmp + incomingAmp + 1);
            int mergedDur = addDurations(active.getDuration(), incoming.getDuration());

            // combine() uebernimmt bei hoeherem Verstaerker auch dessen Dauer,
            // setzt also beides in einem Zug. Vanillas anschliessendes
            // onChangedPotionEffect nimmt die Absorption mit der NEUEN Stufe
            // ab und gleich wieder voll drauf - keepAbsorption laesst davon nur
            // die Herzen der hinzugekommenen Stufen stehen.
            keepAbsorption(entity, potion, incomingAmp, mergedAmp);
            active.combine(new PotionEffect(potion, mergedDur, mergedAmp,
                    active.getIsAmbient(), active.doesShowParticles()));
            return;
        }

        if (incomingAmp == activeAmp) {
            int total = addDurations(active.getDuration(), incoming.getDuration());
            // combine() nimmt das Maximum - unsere Summe ist groesser und
            // setzt sich damit durch. Vanillas eigenes combine() direkt danach
            // findet dann nichts Laengeres mehr vor.
            active.combine(new PotionEffect(potion, total, activeAmp,
                    active.getIsAmbient(), active.doesShowParticles()));
            return;
        }

        if (incomingAmp > activeAmp) {
            push(entity, potion, activeAmp, active.getDuration(),
                    active.getIsAmbient(), active.doesShowParticles());
        } else {
            push(entity, potion, incomingAmp, incoming.getDuration(),
                    incoming.getIsAmbient(), incoming.doesShowParticles());
            // Die schwaechere Stufe ruht auf dem Stapel und bringt ihre Herzen
            // erst mit, wenn sie anlaeuft. Vanilla wuerde die laufende Stufe
            // trotzdem wieder voll auffuellen.
            keepAbsorption(entity, potion, -1, activeAmp);
        }
    }

    /**
     * Merkt sich, wie viel Absorption Vanilla gleich zu viel gibt.
     *
     * Nach PotionAddedEvent ruft Vanilla onChangedPotionEffect auf: Absorption
     * der Endstufe ab (nie unter 0) und wieder drauf - das Ergebnis ist
     * max(jetzt, voll). Gewollt ist der echte Stand plus zwei Herzen (4 Punkte)
     * je hinzugekommener Stufe, hoechstens voll. Den Unterschied zieht
     * onServerTick am Ende des Ticks ab; bis dahin ist Vanilla fertig, auch bei
     * Spielern, die ihren Apfel erst im Netzwerk-Tick aufessen. Mehrere
     * Ankuenfte im selben Tick rechnen vom echten Stand aus weiter.
     *
     * @param gainAmp  Verstaerker der hinzukommenden Stufen, -1 fuer keine
     * @param finalAmp Verstaerker, mit dem der Effekt danach laeuft
     */
    private static void keepAbsorption(EntityLivingBase entity, Potion potion, int gainAmp, int finalAmp) {
        if (potion != MobEffects.ABSORPTION) {
            return;
        }
        float current = entity.getAbsorptionAmount();
        Float pending = ABSORPTION_EXCESS.get(entity);
        float real = Math.max(0.0F, current - (pending == null ? 0.0F : pending.floatValue()));
        float full = 4.0F * (finalAmp + 1);
        float gain = gainAmp < 0 ? 0.0F : 4.0F * (gainAmp + 1);
        float wanted = Math.min(real + gain, Math.max(real, full));
        float vanilla = Math.max(current, full);
        float excess = vanilla - wanted;
        if (excess > 0.0F) {
            ABSORPTION_EXCESS.put(entity, Float.valueOf(excess));
        } else {
            ABSORPTION_EXCESS.remove(entity);
        }
    }

    // ------------------------------------------------------------------
    // Effekt laeuft ab
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onPotionExpiry(PotionEvent.PotionExpiryEvent event) {
        if (!Milchmann77ConfigHandler.potionStackingEnabled) {
            return;
        }

        EntityLivingBase entity = event.getEntityLiving();
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return;
        }

        PotionEffect effect = event.getPotionEffect();
        if (effect == null || effect.getPotion() == null) {
            return;
        }
        if (!hasEntry(entity, effect.getPotion())) {
            return;
        }

        // Bewusst nicht hier anwenden: Vanilla iteriert in diesem Moment ueber
        // activePotionsMap und entfernt den Eintrag unmittelbar nach dem Event.
        // Ein addPotionEffect an dieser Stelle gaebe eine
        // ConcurrentModificationException.
        RESUMES.add(new PendingResume(entity, effect.getPotion()));
    }

    /** Milcheimer und gezielte Entfernungen raeumen auch den Stapel ab. */
    @SubscribeEvent
    public void onPotionRemove(PotionEvent.PotionRemoveEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return;
        }
        Potion potion = event.getPotion();
        if (potion != null) {
            clear(entity, potion);
        }
    }

    /**
     * Der aufgeschobene Wiedereinstieg, einen Tick nach dem Ablauf - und die
     * Korrektur der Absorption aus keepAbsorption.
     */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!ABSORPTION_EXCESS.isEmpty()) {
            for (Map.Entry<EntityLivingBase, Float> entry : ABSORPTION_EXCESS.entrySet()) {
                EntityLivingBase entity = entry.getKey();
                if (entity == null || entity.isDead || entity.world == null || entity.world.isRemote
                        || entity.getActivePotionEffect(MobEffects.ABSORPTION) == null) {
                    continue;
                }
                // Was das Lebewesen seit der Ankunft verloren hat, bleibt verloren.
                entity.setAbsorptionAmount(Math.max(0.0F,
                        entity.getAbsorptionAmount() - entry.getValue().floatValue()));
            }
            ABSORPTION_EXCESS.clear();
        }
        if (RESUMES.isEmpty()) {
            return;
        }

        List<PendingResume> due = new ArrayList<PendingResume>(RESUMES);
        RESUMES.clear();

        for (PendingResume pending : due) {
            EntityLivingBase entity = pending.entity;
            if (entity == null || entity.isDead || entity.world == null || entity.world.isRemote) {
                continue;
            }
            // In der Zwischenzeit koennte etwas anderes den Effekt erneuert
            // haben - dann bleibt der Stapel, wo er ist.
            if (entity.getActivePotionEffect(pending.potion) != null) {
                continue;
            }
            PotionEffect next = pop(entity, pending.potion);
            if (next != null) {
                entity.addPotionEffect(next);
            }
        }
    }

    // ------------------------------------------------------------------
    // Stapel
    // ------------------------------------------------------------------

    private static void push(EntityLivingBase entity, Potion potion, int amplifier,
                             int duration, boolean ambient, boolean particles) {
        if (duration <= 0) {
            return;
        }
        String id = idOf(potion);
        if (id == null) {
            return;
        }

        NBTTagList list = list(entity, true);

        // Gleiche Stufe desselben Effekts: zusammenfassen statt einen zweiten
        // Eintrag anzulegen. Damit bleibt der Stapel auch nach vielen
        // Traenken kurz.
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (id.equals(entry.getString(KEY_POTION)) && entry.getInteger(KEY_AMP) == amplifier) {
                entry.setInteger(KEY_DUR, addDurations(entry.getInteger(KEY_DUR), duration));
                return;
            }
        }

        if (countFor(list, id) >= MAX_ENTRIES_PER_POTION) {
            return;
        }

        NBTTagCompound entry = new NBTTagCompound();
        entry.setString(KEY_POTION, id);
        entry.setInteger(KEY_AMP, amplifier);
        entry.setInteger(KEY_DUR, addDurations(0, duration));
        entry.setBoolean(KEY_AMBIENT, ambient);
        entry.setBoolean(KEY_PARTICLES, particles);
        list.appendTag(entry);
    }

    /** Nimmt die staerkste gemerkte Stufe dieses Effekts vom Stapel. */
    private static PotionEffect pop(EntityLivingBase entity, Potion potion) {
        NBTTagList list = list(entity, false);
        String id = idOf(potion);
        if (list == null || id == null) {
            return null;
        }

        int bestIndex = -1;
        int bestAmp = Integer.MIN_VALUE;
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (!id.equals(entry.getString(KEY_POTION))) {
                continue;
            }
            int amp = entry.getInteger(KEY_AMP);
            if (amp > bestAmp) {
                bestAmp = amp;
                bestIndex = i;
            }
        }
        if (bestIndex < 0) {
            return null;
        }

        NBTTagCompound entry = list.getCompoundTagAt(bestIndex);
        PotionEffect effect = new PotionEffect(potion,
                entry.getInteger(KEY_DUR),
                entry.getInteger(KEY_AMP),
                entry.getBoolean(KEY_AMBIENT),
                entry.getBoolean(KEY_PARTICLES));

        list.removeTag(bestIndex);
        if (list.tagCount() == 0) {
            entity.getEntityData().removeTag(STACK_TAG);
        }
        return effect;
    }

    private static boolean hasEntry(EntityLivingBase entity, Potion potion) {
        NBTTagList list = list(entity, false);
        String id = idOf(potion);
        return list != null && id != null && countFor(list, id) > 0;
    }

    private static void clear(EntityLivingBase entity, Potion potion) {
        NBTTagList list = list(entity, false);
        String id = idOf(potion);
        if (list == null || id == null) {
            return;
        }
        for (int i = list.tagCount() - 1; i >= 0; i--) {
            if (id.equals(list.getCompoundTagAt(i).getString(KEY_POTION))) {
                list.removeTag(i);
            }
        }
        if (list.tagCount() == 0) {
            entity.getEntityData().removeTag(STACK_TAG);
        }
    }

    private static int countFor(NBTTagList list, String id) {
        int count = 0;
        for (int i = 0; i < list.tagCount(); i++) {
            if (id.equals(list.getCompoundTagAt(i).getString(KEY_POTION))) {
                count++;
            }
        }
        return count;
    }

    private static NBTTagList list(EntityLivingBase entity, boolean create) {
        NBTTagCompound data = entity.getEntityData();
        if (!data.hasKey(STACK_TAG, NBT_LIST)) {
            if (!create) {
                return null;
            }
            data.setTag(STACK_TAG, new NBTTagList());
        }
        return data.getTagList(STACK_TAG, NBT_COMPOUND);
    }

    /**
     * Registryname statt Zahlen-ID - damit bleiben gemerkte Effekte auch dann
     * richtig zugeordnet, wenn sich die Mod-Reihenfolge aendert.
     */
    private static String idOf(Potion potion) {
        ResourceLocation name = potion.getRegistryName();
        return name == null ? null : name.toString();
    }

    /**
     * Steht dieser Effekt in der Config-Liste der stufenaddierenden Effekte?
     *
     * Die Menge wird gepuffert und neu aufgebaut, sobald der ConfigManager ein
     * neues Array einsetzt - also beim Speichern im Konfigurationsmenue.
     */
    private static boolean isLevelAdditive(Potion potion) {
        String[] configured = Milchmann77ConfigHandler.potionStackingAdditiveLevel;
        if (configured != additiveSource) {
            Set<String> rebuilt = new HashSet<String>();
            if (configured != null) {
                for (String entry : configured) {
                    if (entry != null && !entry.trim().isEmpty()) {
                        rebuilt.add(entry.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
            additiveNames = rebuilt;
            additiveSource = configured;
        }
        if (additiveNames.isEmpty()) {
            return false;
        }
        String id = idOf(potion);
        return id != null && additiveNames.contains(id.toLowerCase(Locale.ROOT));
    }

    /**
     * Das Auffrisch-Fenster in Ticks. In der Wolke eines Verweiltranks kuerzer:
     * Sie wirkt alle 20 Ticks, so oft wie viele Dauerquellen auch, und soll sich
     * trotzdem addieren. Dort gilt deshalb nur als aufgefrischt, was schneller
     * wiederkommt, als eine Wolke wirken kann - etwa ein Ruestungseffekt, der
     * jeden Tick neu gesetzt wird, waehrend man in der Wolke steht.
     */
    private static int refreshWindow() {
        int window = Milchmann77ConfigHandler.potionStackingRefreshTicks;
        return rescaling ? Math.min(window, CLOUD_REAPPLICATION_TICKS - 1) : window;
    }

    /**
     * Kam dieser Effekt eben schon einmal an, hoechstens window Ticks zuvor?
     * Merkt sich dabei die jetzige Ankunft.
     */
    static boolean arrivedRecently(EntityLivingBase entity, Potion potion, int window) {
        long now = entity.world.getTotalWorldTime();
        Map<Potion, Long> times = LAST_ARRIVAL.get(entity);
        if (times == null) {
            times = new HashMap<Potion, Long>();
            LAST_ARRIVAL.put(entity, times);
        }
        Long last = times.put(potion, now);
        return window > 0 && last != null && now >= last && now - last <= window;
    }

    /** Steht dieser Effekt in der Config-Liste der Effekte, die nie addieren? */
    private static boolean isExcluded(Potion potion) {
        String[] configured = Milchmann77ConfigHandler.potionStackingExcluded;
        if (configured != excludedSource) {
            Set<String> rebuilt = new HashSet<String>();
            if (configured != null) {
                for (String entry : configured) {
                    if (entry != null && !entry.trim().isEmpty()) {
                        rebuilt.add(entry.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
            excludedNames = rebuilt;
            excludedSource = configured;
        }
        if (excludedNames.isEmpty()) {
            return false;
        }
        String id = idOf(potion);
        return id != null && excludedNames.contains(id.toLowerCase(Locale.ROOT));
    }

    private static int clampAmplifier(int amplifier) {
        int configured = Milchmann77ConfigHandler.potionStackingMaxAmplifier;
        int ceiling = configured > 0
                ? Math.min(configured, HARD_MAX_AMPLIFIER)
                : HARD_MAX_AMPLIFIER;
        if (amplifier > ceiling) {
            return ceiling;
        }
        return amplifier < 0 ? 0 : amplifier;
    }

    private static int addDurations(int a, int b) {
        long sum = (long) a + (long) b;
        int max = Milchmann77ConfigHandler.potionStackingMaxDuration;
        long ceiling = max > 0 ? Math.min(max, HARD_CEILING) : HARD_CEILING;
        if (sum > ceiling) {
            sum = ceiling;
        }
        if (sum < 0L) {
            sum = 0L;
        }
        return (int) sum;
    }
}
