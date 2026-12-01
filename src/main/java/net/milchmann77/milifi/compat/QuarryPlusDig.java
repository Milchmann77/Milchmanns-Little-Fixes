package net.milchmann77.milifi.compat;

import net.milchmann77.milifi.Milchmann77ConfigHandler;

/**
 * Der Chunk Destroyer von QuarryPlus (Additional Enchanted Miner) baut auf
 * Wunsch auch die Bloecke ab, die er sonst nur loescht.
 *
 * QuarryPlus fragt fuer jeden Block, ob er in seiner Liste steht
 * (Config.content.noDigBLOCKS, Standard: Stein mit Granit, Diorit und Andesit,
 * Bruchstein, Erde, Gras, Netherrack, Sandstein und roter Sandstein; die Liste
 * steht in config/quarryplus/quarryplus_noDigBlocks.json). Steht er drin,
 * verschwindet er ohne Drops. core/QuarryPlusTransformer leitet die Antwort
 * durch deletes(): Mit der Einstellung in milifi wird nichts mehr geloescht,
 * jeder Block wird abgebaut wie ein Erz - mit Behutsamkeit und Glueck wie sonst
 * auch. Ohne sie gilt die Liste von QuarryPlus.
 */
public final class QuarryPlusDig {

    private QuarryPlusDig() {
    }

    /** listed: Steht der Block in der Liste von QuarryPlus? Ergebnis: loeschen statt abbauen? */
    public static boolean deletes(boolean listed) {
        return listed && !Milchmann77ConfigHandler.chunkDestroyerMinesAll;
    }
}
