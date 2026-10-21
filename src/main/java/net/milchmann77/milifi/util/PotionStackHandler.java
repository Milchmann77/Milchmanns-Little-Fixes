package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.entity.EntityLivingBase;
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

    /** Zwischenspeicher der Config-Liste, damit nicht jedes Mal geparst wird. */
    private static String[] additiveSource = null;
    private static Set<String> additiveNames = Collections.emptySet();

    /** Effekte, deren schwaechere Stufe im naechsten Tick anlaufen soll. */
    private static final List<PendingResume> RESUMES = new ArrayList<PendingResume>();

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

        int divisor = Milchmann77ConfigHandler.potionStackingLingeringDivisor;
        if (divisor <= 1) {
            return;
        }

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
            // ab und gleich wieder drauf - dadurch stimmt die Herzzahl.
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

    /** Der aufgeschobene Wiedereinstieg, einen Tick nach dem Ablauf. */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RESUMES.isEmpty()) {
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
