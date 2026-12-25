package net.milchmann77.milifi.element;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Welche Elemente milifi in diesem Spiel hinzufuegt.
 *
 * Angelegt (registriert) sind immer alle - so sind die Registries auf jedem
 * Rechner gleich, egal was die anderen Mods mitbringen, und es kann kein
 * LAN-Spiel daran scheitern. Aktiv sind nur die fehlenden: nur sie stehen im
 * Kreativmenue und in JEI, im OreDict, in Rezepten und in der Welt. Das legt
 * ElementSetup beim Laden fest (postInit), wenn alle anderen Mods ihre
 * Elemente eingetragen haben.
 *
 * Dazu kommen Elemente, die es im Modpack gibt, aber nicht als Staub (Magnesium: nur Erz
 * und Barren): Von ihnen ist nur milifis Staub aktiv (ElementSetup.addDust) - fuer die
 * Zentrifuge (compat/te/CentrifugeMinerals).
 */
public final class Elements {

    private static final Set<Element> ACTIVE = EnumSet.noneOf(Element.class);

    /** Vorhandene Elemente, von denen nur milifis Staub aktiv ist. */
    private static final Set<Element> DUSTS = EnumSet.noneOf(Element.class);

    /** Was es schon gibt, und woran milifi das erkannt hat (fuer das Log). */
    private static final Map<Element, String> PRESENT = new EnumMap<Element, String>(Element.class);

    private Elements() {
    }

    public static boolean isActive(Element e) {
        return e != null && ACTIVE.contains(e);
    }

    public static Set<Element> active() {
        return Collections.unmodifiableSet(ACTIVE);
    }

    /** Gibt milifi von diesem vorhandenen Element nur den Staub dazu? */
    public static boolean hasExtraDust(Element e) {
        return e != null && DUSTS.contains(e);
    }

    public static Set<Element> extraDusts() {
        return Collections.unmodifiableSet(DUSTS);
    }

    static void addDust(Element e) {
        DUSTS.add(e);
    }

    public static Map<Element, String> present() {
        return Collections.unmodifiableMap(PRESENT);
    }

    static void set(Collection<Element> active, Map<Element, String> present) {
        ACTIVE.clear();
        ACTIVE.addAll(active);
        DUSTS.clear();
        PRESENT.clear();
        PRESENT.putAll(present);
    }
}
