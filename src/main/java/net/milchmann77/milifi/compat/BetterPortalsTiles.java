package net.milchmann77.milifi.compat;

import net.minecraft.world.World;

/**
 * BetterPortals: Ein PortalTileEntityAccessor (bei uns der fuer die Teleporter von
 * Mekanism) suchte bei jedem Aufruf von getTileEntitiesList alle geladenen
 * TileEntities der Welt nach seiner Art ab - und das fragt BetterPortals bei jeder
 * Kollisionspruefung jedes Wesens (GetCollisionBoxesEvent). Im Spark-Profil vom
 * 13.12.2026 waren das 22 % der Arbeit des Servers.
 *
 * core/BetterPortalsTilesTransformer gibt dem Accessor ein Feld milifi$tick und
 * laesst getTileEntitiesList die letzte Liste zurueckgeben, solange key() gleich
 * bleibt: derselbe Welt-Tick und gleich viele geladene TileEntities. Kommt ein
 * Teleporter dazu oder faellt einer weg, aendert sich die Zahl, und es wird sofort
 * neu gesucht; spaetestens im naechsten Tick ohnehin.
 */
public final class BetterPortalsTiles {

    private BetterPortalsTiles() {
    }

    /**
     * Schluessel fuer "noch dieselbe Lage": (Welt-Tick + 1) * 1.000.003 + Zahl der
     * geladenen TileEntities. Nie 0 (der Anfangswert des Feldes) und eindeutig,
     * solange weniger als eine Million TileEntities geladen sind.
     */
    public static long key(World world) {
        if (world == null || world.loadedTileEntityList == null) {
            return Long.MIN_VALUE;
        }
        return (world.getTotalWorldTime() + 1L) * 1000003L + world.loadedTileEntityList.size();
    }
}
