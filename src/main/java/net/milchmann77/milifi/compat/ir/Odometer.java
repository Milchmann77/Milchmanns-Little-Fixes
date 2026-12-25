package net.milchmann77.milifi.compat.ir;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import cam72cam.immersiverailroading.entity.EntityBuildableRollingStock;
import cam72cam.immersiverailroading.entity.EntityMoveableRollingStock;
import cam72cam.immersiverailroading.entity.EntityRollingStock;
import cam72cam.immersiverailroading.util.Speed;
import cam72cam.mod.entity.Player;
import cam72cam.mod.item.ItemStack;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/**
 * Kilometerzaehler fuer die Fahrzeuge von Immersive Railroading. IRs eigenes distanceTraveled ist nur
 * fuer die Raeder da (Drehung, Gleiten) und faengt nach 32.000 Bloecken (32 km) wieder bei 0 an. milifi
 * zaehlt die wirklich gefahrene Strecke selbst - jede Lok und jeder Wagen, auf dem Server:
 *
 * - Je Tick der Weg seit dem letzten Tick (1 Block = 1 m), sofern er zur Geschwindigkeit passt. Ein
 *   Sprung (Portal, Teleport, neu gesetzt) zaehlt nicht, ein Wrack faehrt nicht.
 * - Gespeichert in den Forge-Daten der Entity (TAG) - uebersteht Neustart und Portale. Hebt man das
 *   Fahrzeug auf, kommt der Stand ins Item (drop) und beim Aufstellen wieder ins Fahrzeug (placed).
 *
 * Haken aus core/IrCabTransformer: tick (Ende von EntityMoveableRollingStock.onTick), drop
 * (EntityBuildableRollingStock.onDamage), placed (SpawnUtil.placeStock). Anzeigen: TrainCab.
 */
public final class Odometer {

    /** Meter, in den Forge-Daten der Entity und im NBT des Items. */
    public static final String TAG = "milifiOdometer";
    static final ResourceLocation ROLLING_STOCK = new ResourceLocation("immersiverailroading", "item_rolling_stock");
    /** Mehr als so viele Bloecke je Tick (720 km/h) sind kein Fahren mehr. */
    static final double MAX_STEP = 10;

    /** Position im letzten Tick (nur Server). */
    private static final Map<EntityMoveableRollingStock, double[]> LAST =
            Collections.synchronizedMap(new WeakHashMap<EntityMoveableRollingStock, double[]>());

    private Odometer() {
    }

    /** Ende von EntityMoveableRollingStock.onTick (Client und Server; gezaehlt wird nur auf dem Server). */
    public static void tick(EntityMoveableRollingStock stock) {
        try {
            if (!Milchmann77ConfigHandler.irOdometer) {
                return;
            }
            World world = stock.getWorld();
            if (world == null || world.isClient || stock.internal == null) {
                return;
            }
            Vec3d pos = stock.getPosition();
            double[] last = LAST.get(stock);
            if (last == null) {
                LAST.put(stock, new double[] {pos.x, pos.y, pos.z});
                return;
            }
            double moved = step(last[0], last[1], last[2], pos.x, pos.y, pos.z, expected(stock));
            last[0] = pos.x;
            last[1] = pos.y;
            last[2] = pos.z;
            if (moved > 0 && !DerailTrains.isWreck(stock)) {
                add(stock.internal.getEntityData(), moved);
            }
        } catch (RuntimeException e) {
            TickGuard.fail("Kilometerzaehler", e);
        }
    }

    /** So weit faehrt der Wagen laut IR in diesem Tick (Bloecke): Tempo mal Zeitschritt der Simulation. */
    static double expected(EntityMoveableRollingStock stock) {
        Speed speed = stock.getCurrentSpeed();
        double v = speed == null ? 0 : Math.abs(speed.minecraft());
        return v * Math.max(0, stock.getTickSkew());
    }

    /**
     * Der Weg eines Ticks, der zaehlt: der Abstand der beiden Positionen, wenn der Wagen faehrt und der
     * Abstand zum Tempo passt (hoechstens doppelt so weit, plus ein Zehntel Block); sonst 0 - im Stand,
     * oder ein Sprung.
     */
    static double step(double x0, double y0, double z0, double x1, double y1, double z1, double expected) {
        if (!(expected > 1e-4) || expected > MAX_STEP) {
            return 0;
        }
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double moved = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (Double.isNaN(moved) || moved > expected * 2 + 0.1 || moved > MAX_STEP) {
            return 0;
        }
        return moved;
    }

    static void add(NBTTagCompound data, double meters) {
        data.setDouble(TAG, Math.max(0, data.getDouble(TAG)) + meters);
    }

    /** Kilometerstand in Metern (Server: aus den Forge-Daten). */
    public static double meters(EntityRollingStock stock) {
        if (stock == null || stock.internal == null) {
            return 0;
        }
        NBTTagCompound data = stock.internal.getEntityData();
        return data.hasKey(TAG, 99) ? Math.max(0, data.getDouble(TAG)) : 0;
    }

    // ------------------------------------------------------------------
    // Item: aufheben und wieder aufstellen
    // ------------------------------------------------------------------

    /** Ersetzt world.dropItem(stack, pos) in EntityBuildableRollingStock.onDamage. */
    public static void drop(World world, ItemStack stack, Vec3i pos, EntityBuildableRollingStock stock) {
        try {
            if (Milchmann77ConfigHandler.irOdometer && stack != null) {
                toItem(stack.internal, meters(stock));
            }
        } catch (RuntimeException e) {
            TickGuard.fail("Kilometerzaehler", e);
        }
        world.dropItem(stack, pos);
    }

    /** Den Stand ins Item der Lok/des Wagens schreiben (nur dorthin, und nur, wenn schon gefahren). */
    static void toItem(net.minecraft.item.ItemStack stack, double meters) {
        if (stack == null || stack.isEmpty() || !(meters > 0)
                || !ROLLING_STOCK.equals(stack.getItem().getRegistryName())) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setDouble(TAG, meters);
    }

    /** Kilometerstand (Meter), den ein Item mitbringt; 0 ohne. */
    public static double fromItem(net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return 0;
        }
        NBTTagCompound tag = stack.getTagCompound();
        return tag.hasKey(TAG, 99) ? Math.max(0, tag.getDouble(TAG)) : 0;
    }

    /** Nach EntityRollingStockDefinition.spawn in SpawnUtil.placeStock: Stand aus dem Item in der Hand. */
    public static void placed(EntityRollingStock stock, Player player, Player.Hand hand) {
        try {
            if (!Milchmann77ConfigHandler.irOdometer || stock == null || stock.internal == null || player == null) {
                return;
            }
            ItemStack held = player.getHeldItem(hand);
            double meters = held == null ? 0 : fromItem(held.internal);
            if (meters > 0) {
                stock.internal.getEntityData().setDouble(TAG, meters);
            }
        } catch (RuntimeException e) {
            TickGuard.fail("Kilometerzaehler", e);
        }
    }
}
