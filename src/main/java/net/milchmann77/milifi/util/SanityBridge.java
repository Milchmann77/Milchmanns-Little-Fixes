package net.milchmann77.milifi.util;

import java.lang.reflect.Field;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;

/**
 * Liest und schreibt den Sanity-Wert einer fremden Mod, ohne deren Klassen zu
 * kennen.
 *
 * Der Trick: Forge kann jede Capability ueber ihren IStorage serialisieren und
 * wieder einlesen. Wir laufen einmal ueber alle registrierten Capabilities,
 * serialisieren die, die der Spieler besitzt, und merken uns diejenige, deren
 * NBT einen Float namens "sanity" enthaelt - also genau die Form, die in den
 * ForgeCaps des Spielers auftaucht: {sanity:-200.0f}.
 *
 * Dadurch funktioniert die Bruecke mit jeder Sanity-Mod, die ihren Wert so
 * ablegt, und braucht weder eine Compile-Abhaengigkeit noch Klassennamen.
 *
 * Grenzen, die man kennen sollte:
 *   - Implementiert die fremde Mod readNBT() nicht (manche lassen den Storage
 *     leer), kommt der Wert nicht an. Deshalb wird nach jedem Schreiben
 *     gegengeprueft und im Zweifel null zurueckgegeben.
 *   - Ob der Client seine Anzeige sofort aktualisiert, entscheidet die fremde
 *     Mod - wir koennen ihr Sync-Paket nicht ausloesen.
 */
public final class SanityBridge {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Schluesselname im NBT der Capability. */
    private static final String SANITY_KEY = "sanity";

    private static boolean searched = false;
    private static Capability<Object> sanityCap = null;
    private static boolean warnedMissing = false;
    private static boolean warnedReadOnly = false;

    private SanityBridge() {
    }

    /** Aktueller Sanity-Wert, oder null wenn keine passende Capability da ist. */
    public static Float get(EntityPlayer player) {
        Capability<Object> cap = capability(player);
        if (cap == null) {
            return null;
        }
        Object instance = player.getCapability(cap, null);
        if (instance == null) {
            return null;
        }
        return readSanity(safeWrite(cap, instance));
    }

    /**
     * Addiert delta auf den Sanity-Wert und liefert den neuen Wert zurueck.
     * null bedeutet: keine Capability gefunden, oder das Schreiben kam nicht an.
     */
    public static Float add(EntityPlayer player, float delta) {
        Capability<Object> cap = capability(player);
        if (cap == null) {
            return null;
        }
        Object instance = player.getCapability(cap, null);
        if (instance == null) {
            return null;
        }

        NBTBase raw = safeWrite(cap, instance);
        if (!(raw instanceof NBTTagCompound)) {
            return null;
        }
        NBTTagCompound tag = (NBTTagCompound) raw;
        if (!tag.hasKey(SANITY_KEY)) {
            return null;
        }

        float target = tag.getFloat(SANITY_KEY) + delta;
        tag.setFloat(SANITY_KEY, target);

        try {
            cap.readNBT(instance, null, tag);
        } catch (Throwable t) {
            LOG.warn("Sanity liess sich nicht schreiben: {}", String.valueOf(t));
            return null;
        }

        // Gegenprobe. Manche Mods lassen readNBT leer - dann waere oben nichts
        // passiert und wir wuerden dem Spieler eine Wirkung vorspielen.
        Float after = readSanity(safeWrite(cap, instance));
        if (after == null || Math.abs(after.floatValue() - target) > 0.01F) {
            if (!warnedReadOnly) {
                LOG.warn("Die Sanity-Capability nimmt keine Aenderungen an "
                        + "(readNBT wirkt nicht). Die Pille bleibt wirkungslos.");
                warnedReadOnly = true;
            }
            return null;
        }
        return after;
    }

    // ------------------------------------------------------------------
    // Suche
    // ------------------------------------------------------------------

    private static Capability<Object> capability(EntityPlayer player) {
        if (!searched) {
            searched = true;
            sanityCap = search(player);
            if (sanityCap == null) {
                if (!warnedMissing) {
                    LOG.info("Keine Capability mit einem Float '{}' gefunden - "
                            + "ist eine Sanity-Mod installiert?", SANITY_KEY);
                    warnedMissing = true;
                }
            } else {
                LOG.info("Sanity-Capability gefunden: {}", sanityCap.getName());
            }
        }
        return sanityCap;
    }

    @SuppressWarnings("unchecked")
    private static Capability<Object> search(EntityPlayer player) {
        Map<String, Capability<?>> providers;
        try {
            Field field = CapabilityManager.class.getDeclaredField("providers");
            field.setAccessible(true);
            providers = (Map<String, Capability<?>>) field.get(CapabilityManager.INSTANCE);
        } catch (Throwable t) {
            LOG.warn("Capability-Register nicht lesbar: {}", String.valueOf(t));
            return null;
        }

        for (Capability<?> candidate : providers.values()) {
            Capability<Object> cap = (Capability<Object>) candidate;

            Object instance;
            try {
                if (!player.hasCapability(cap, null)) {
                    continue;
                }
                instance = player.getCapability(cap, null);
            } catch (Throwable t) {
                continue; // Fremde Capability mag die Abfrage nicht - weiter.
            }
            if (instance == null) {
                continue;
            }
            if (readSanity(safeWrite(cap, instance)) != null) {
                return cap;
            }
        }
        return null;
    }

    /** Serialisiert eine fremde Capability, ohne dass ein Fehler uns umbringt. */
    private static NBTBase safeWrite(Capability<Object> cap, Object instance) {
        try {
            return cap.writeNBT(instance, null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Float readSanity(NBTBase nbt) {
        if (nbt instanceof NBTTagCompound) {
            NBTTagCompound tag = (NBTTagCompound) nbt;
            if (tag.hasKey(SANITY_KEY)) {
                return Float.valueOf(tag.getFloat(SANITY_KEY));
            }
        }
        return null;
    }
}
