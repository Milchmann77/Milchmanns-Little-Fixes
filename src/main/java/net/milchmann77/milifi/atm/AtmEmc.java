package net.milchmann77.milifi.atm;

import moze_intel.projecte.api.ProjectEAPI;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/**
 * Der EMC-Stand von ProjectE - nur fuer Spieler, die gerade da sind (ProjectE
 * haelt ihn an der Spielerfigur). Nur laden, wenn ProjectE da ist.
 */
final class AtmEmc {

    private AtmEmc() {
    }

    static IKnowledgeProvider provider(EntityPlayer player) {
        if (player == null || ProjectEAPI.KNOWLEDGE_CAPABILITY == null) {
            return null;
        }
        return player.getCapability(ProjectEAPI.KNOWLEDGE_CAPABILITY, null);
    }

    /** Der EMC-Stand, -1 ohne ProjectE-Daten. */
    static long get(EntityPlayer player) {
        IKnowledgeProvider p = provider(player);
        return p == null ? -1L : Math.max(0L, p.getEmc());
    }

    /** Setzt den EMC-Stand und schickt ihn dem Spieler. false: ging nicht. */
    static boolean set(EntityPlayerMP player, long emc) {
        IKnowledgeProvider p = provider(player);
        if (p == null) {
            return false;
        }
        p.setEmc(Math.max(0L, emc));
        p.sync(player);
        return true;
    }

    /**
     * Zieht amount ab, aber nur, wenn so viel da ist - ohne den neuen Stand gleich
     * zu schicken: sync() schickt das ganze Wissen des Spielers, das ist fuer jeden
     * einzelnen Wuerfel zu viel (AtmPay sammelt). false: zu wenig oder keine Daten.
     */
    static boolean take(EntityPlayer player, long amount) {
        IKnowledgeProvider p = provider(player);
        if (p == null) {
            return false;
        }
        long emc = Math.max(0L, p.getEmc());
        if (amount < 0L || emc < amount) {
            return false;
        }
        p.setEmc(emc - amount);
        return true;
    }

    /** Schreibt amount gut (eine Rueckbuchung), ebenfalls ohne sync(). */
    static boolean give(EntityPlayer player, long amount) {
        IKnowledgeProvider p = provider(player);
        if (p == null || amount < 0L) {
            return false;
        }
        long emc = Math.max(0L, p.getEmc());
        p.setEmc(emc > Long.MAX_VALUE - amount ? Long.MAX_VALUE : emc + amount);
        return true;
    }

    /** Schickt dem Spieler seinen EMC-Stand. */
    static void sync(EntityPlayerMP player) {
        IKnowledgeProvider p = provider(player);
        if (p != null) {
            p.sync(player);
        }
    }
}
