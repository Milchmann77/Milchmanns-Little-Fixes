package net.milchmann77.milifi.compat;

import cofh.core.util.oredict.OreDictionaryArbiter;
import net.minecraft.item.ItemStack;

/**
 * Meldet milifis OreDict-Eintraege auch bei CoFH Core an.
 *
 * CoFH Core fragt das OreDict nicht jedes Mal neu, sondern schreibt es sich zur
 * IMC-Zeit ab - zwischen init und postInit - und frischt diese Abschrift erst
 * auf, wenn die Registries eingefroren werden: nach dem Laden aller Mods und
 * beim Betreten einer Welt. Was Thermal Expansion ueber ItemHelper wissen will
 * ("ist das ein Erz?"), kommt bis dahin aus der Abschrift.
 *
 * milifi traegt seine Elemente erst in postInit ein, weil es vorher sehen muss,
 * was die anderen Mods mitbringen. JEI baut seine Listen aber schon am Ende des
 * Ladens (FMLLoadCompleteEvent), noch vor dem Auffrischen. Fuer CoFH waren
 * milifis Erze da noch "Unknown" statt "oreCerium" - und die Augment-Reiter
 * (Tektonischer Initiator, Pyrokonzentrator, Fluxanodisator), die nur Rezepte
 * mit einem Erz als Zutat zeigen, liessen sie weg.
 *
 * Deshalb traegt milifi jeden seiner Eintraege gleich selbst in die Abschrift
 * ein, genau so, wie CoFH es beim Auffrischen tut. Beim naechsten Auffrischen
 * baut CoFH die Abschrift ohnehin neu aus dem OreDict.
 */
public final class CofhOreDictionary {

    private CofhOreDictionary() {
    }

    /** Einen Eintrag nachtragen, wenn CoFH ihn noch nicht kennt. Gibt zurueck, ob er neu war. */
    public static boolean register(String name, ItemStack stack) {
        if (name == null || name.isEmpty() || stack == null || stack.isEmpty()) {
            return false;
        }
        if (OreDictionaryArbiter.getAllOreNames(stack).contains(name)) {
            return false;
        }
        OreDictionaryArbiter.registerOreDictionaryEntry(stack, name);
        return true;
    }
}
