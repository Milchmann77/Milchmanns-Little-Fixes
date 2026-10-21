package net.milchmann77.milifi.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;

/**
 * Liest den Durstbalken einer fremden Mod, ohne deren Klassen zu kennen.
 *
 * Derselbe Trick wie in der SanityBridge: einmal ueber alle registrierten
 * Capabilities laufen, die serialisieren, die der Spieler besitzt, und
 * diejenige merken, deren NBT einen Integer "thirstLevel" enthaelt. So sieht
 * der Durst von ToughAsNails in den ForgeCaps aus:
 *
 *   {thirstLevel:14, thirstTimer:0, thirstHydrationLevel:9.4f, ...}
 *
 * Gefragt wird danach nicht mehr ueber NBT, sondern - falls die fremde Klasse
 * sie hat - ueber ihre eigene Methode getThirst(). Das spart jedes Mal ein
 * NBTTagCompound, und der Waechter in NeedsHandler fragt in jedem Tick je
 * Spieler.
 *
 * Gelesen wird hier nur. Geschrieben wird der Durst nie: dafuer waere ein
 * Sync-Paket der fremden Mod noetig, das wir nicht ausloesen koennen.
 */
public final class ThirstBridge {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Schluesselname im NBT der Capability. */
    private static final String THIRST_KEY = "thirstLevel";

    private static boolean searched = false;
    private static Capability<Object> thirstCap = null;
    private static String description = "noch nicht gesucht";

    /** Zwischengespeicherte getThirst()-Methode samt der Klasse, zu der sie passt. */
    private static Class<?> getterOwner = null;
    private static Method getter = null;

    private ThirstBridge() {
    }

    /**
     * Durststand des Spielers, ueblicherweise 0 bis 20.
     *
     * null heisst: keine Mod da, die einen Durst fuehrt - dann gibt es auch
     * nichts zu ueberwachen.
     */
    public static Integer get(EntityPlayer player) {
        Capability<Object> cap = capability(player);
        if (cap == null) {
            return null;
        }

        Object instance;
        try {
            instance = player.getCapability(cap, null);
        } catch (Throwable t) {
            return null;
        }
        if (instance == null) {
            return null;
        }

        Method own = getterFor(instance);
        if (own != null) {
            try {
                Object value = own.invoke(instance);
                if (value instanceof Number) {
                    return Integer.valueOf(((Number) value).intValue());
                }
            } catch (Throwable t) {
                // Einmal schiefgegangen reicht: ab jetzt wieder ueber NBT.
                getter = null;
                getterOwner = null;
            }
        }
        return readThirst(safeWrite(cap, instance));
    }

    /** Was gefunden wurde, fuer die Ausgabe von /harndrang. */
    public static String describe() {
        return description;
    }

    // ------------------------------------------------------------------
    // Suche
    // ------------------------------------------------------------------

    private static Capability<Object> capability(EntityPlayer player) {
        if (!searched) {
            searched = true;
            thirstCap = search(player);
            if (thirstCap == null) {
                description = "keine gefunden";
                LOG.info("Harndrang: keine Capability mit einem Integer '{}' gefunden - "
                        + "ohne Durst-Mod wird nur Essen und Trinken gezaehlt.", THIRST_KEY);
            } else {
                description = thirstCap.getName();
                LOG.info("Harndrang: Durst-Capability gefunden: {}", description);
            }
        }
        return thirstCap;
    }

    @SuppressWarnings("unchecked")
    private static Capability<Object> search(EntityPlayer player) {
        Map<String, Capability<?>> providers;
        try {
            Field field = CapabilityManager.class.getDeclaredField("providers");
            field.setAccessible(true);
            providers = (Map<String, Capability<?>>) field.get(CapabilityManager.INSTANCE);
        } catch (Throwable t) {
            LOG.warn("Harndrang: Capability-Register nicht lesbar: {}", String.valueOf(t));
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
                continue;   // Fremde Capability mag die Abfrage nicht - weiter.
            }
            if (instance == null) {
                continue;
            }
            if (readThirst(safeWrite(cap, instance)) != null) {
                return cap;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Lesen
    // ------------------------------------------------------------------

    /**
     * Die eigene getThirst()-Methode der fremden Klasse, oder null.
     *
     * Gemerkt wird sie zusammen mit ihrer Klasse: taucht auf einem Server eine
     * andere Umsetzung auf, wird neu gesucht statt blind weiterzurufen.
     */
    private static Method getterFor(Object instance) {
        Class<?> clazz = instance.getClass();
        if (clazz != getterOwner) {
            getterOwner = clazz;
            getter = null;
            try {
                Method m = clazz.getMethod("getThirst");
                if (m.getReturnType() == int.class || m.getReturnType() == Integer.class) {
                    m.setAccessible(true);
                    getter = m;
                }
            } catch (Throwable t) {
                // Kein solcher Name - dann eben ueber NBT.
            }
        }
        return getter;
    }

    /** Serialisiert eine fremde Capability, ohne dass ein Fehler uns umbringt. */
    private static NBTBase safeWrite(Capability<Object> cap, Object instance) {
        try {
            return cap.writeNBT(instance, null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Integer readThirst(NBTBase nbt) {
        if (nbt instanceof NBTTagCompound) {
            NBTTagCompound tag = (NBTTagCompound) nbt;
            if (tag.hasKey(THIRST_KEY)) {
                return Integer.valueOf(tag.getInteger(THIRST_KEY));
            }
        }
        return null;
    }
}
