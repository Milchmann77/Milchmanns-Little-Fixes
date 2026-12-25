package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.event.entity.living.LivingEvent;

/**
 * Gulliver Reborn sucht in GulliverReborn.onLivingTick fuer jedes Lebewesen in
 * jedem Tick alle Lebewesen in seiner Hitbox (getEntitiesWithinAABB) - erst
 * danach fragt es, ob ueberhaupt etwas passieren kann: Ein Riese, der nicht
 * schleicht, zerquetscht, was hoechstens ein Viertel so gross ist (Config
 * GIANTS_CRUSH_ENTITIES). Im Spark-Profil vom 4.12.2026 kostete das 8 % der
 * Server-Ticks und 7 % beim Client.
 *
 * Am Anfang der Methode fragt milifi jetzt check (core/GulliverTransformer):
 * - Beim Client nie - Schaden gibt es nur beim Server.
 * - Nicht, wenn das Lebewesen schleicht oder Zerquetschen aus ist: dann
 *   passiert nichts, wie bei Gulliver selbst.
 * - Sonst nur alle gulliverCrushInterval Ticks (je Lebewesen versetzt). Der
 *   Schaden bleibt gleich: Ein Lebewesen kann ohnehin nur alle 10 Ticks Schaden
 *   nehmen, und 5 teilt die 10.
 */
public final class GulliverCrush {

    /** Gullivers Config.GIANTS_CRUSH_ENTITIES, einmal gesucht. */
    @Nullable
    private static Field crush;
    private static boolean crushSearched;

    private GulliverCrush() {
    }

    /** Lohnt sich die Suche nach Zerquetschten fuer dieses Lebewesen jetzt? */
    public static boolean check(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (entity == null || entity.world == null) {
            return true;   // so, wie Gulliver es tut
        }
        if (entity.world.isRemote || entity.isSneaking() || !crushEnabled()) {
            return false;
        }
        int interval = Math.max(1, Milchmann77ConfigHandler.gulliverCrushInterval);
        return interval == 1 || Math.floorMod(entity.ticksExisted + entity.getEntityId(), interval) == 0;
    }

    /** Zerquetschen an? Laesst es sich nicht lesen: ja, dann sucht Gulliver wie bisher. */
    static boolean crushEnabled() {
        if (!crushSearched) {
            crushSearched = true;
            try {
                crush = Class.forName("com.camellias.gulliverreborn.Config", false, GulliverCrush.class.getClassLoader())
                        .getField("GIANTS_CRUSH_ENTITIES");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                crush = null;
            }
        }
        if (crush == null) {
            return true;
        }
        try {
            return crush.getBoolean(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }
}
