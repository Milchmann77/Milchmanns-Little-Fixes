package net.milchmann77.milifi.map;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapData;
import net.minecraft.world.storage.MapDecoration;

/**
 * Eine Karte, die als Bauble getragen wird (WornMapBauble), arbeitet wie eine
 * Karte in der Hand: Sie erkundet weiter, zeigt den Spieler als Pfeil und
 * schickt ihm, was sich geaendert hat - sonst koennte er sie im Bild
 * (client/WornMapHud) nicht sehen.
 *
 * Minecraft kuemmert sich darum nur bei Karten im Inventar. Hat er dieselbe
 * Karte auch dort, tut sich hier nichts.
 */
public final class WornMaps {

    /** Hoechstens so oft schickt der Server die ganze Karte neu (siehe tick). */
    private static final int FULL_RESEND_TICKS = 20;

    /** Je Spieler und Karte: welche Kartenverbindung zuletzt galt und wann sie neu war. */
    private static final Map<EntityPlayer, Map<Integer, Sent>> SENT = new WeakHashMap<EntityPlayer, Map<Integer, Sent>>();

    private static final class Sent {
        Object info;
        long fullAt = Long.MIN_VALUE / 2;
    }

    private WornMaps() {
    }

    /** Jeden Tick fuer eine getragene Karte, nur auf dem Server. */
    public static void tick(ItemStack stack, EntityPlayerMP player) {
        if (!(stack.getItem() instanceof ItemMap) || player.inventory.hasItemStack(stack)) {
            return;
        }
        ItemMap item = (ItemMap) stack.getItem();
        World world = player.world;
        MapData data = item.getMapData(stack, world);
        if (data == null) {
            return;
        }
        // Sorgt dafuer, dass Minecraft dem Spieler die Karte schickt.
        Object info = data.getMapInfo(player);
        if (world.provider.getDimension() == data.dimension) {
            // Weiter erkunden, wie in der Hand.
            item.updateMapData(world, player, data);
            if (data.trackingPosition) {
                marker(data, world, player);
            } else {
                data.mapDecorations.remove(player.getName());
            }
        } else {
            data.mapDecorations.remove(player.getName());
        }
        // Minecraft vergisst die Verbindung, sobald jemand anderes dieselbe Karte in
        // der Hand haelt (er hat sie ja nicht im Inventar) - eine neue schickt die ganze
        // Karte. Das dann nur einmal pro Sekunde, nicht jeden Tick.
        Map<Integer, Sent> perMap = SENT.get(player);
        if (perMap == null) {
            perMap = new HashMap<Integer, Sent>();
            SENT.put(player, perMap);
        }
        Integer id = Integer.valueOf(stack.getMetadata());
        Sent sent = perMap.get(id);
        if (sent == null) {
            sent = new Sent();
            perMap.put(id, sent);
        }
        long now = world.getTotalWorldTime();
        if (info != sent.info) {
            if (now - sent.fullAt < FULL_RESEND_TICKS) {
                return;
            }
            sent.info = info;
            sent.fullAt = now;
        }
        Packet<?> packet = item.createMapDataPacket(stack, world, player);
        if (packet != null) {
            player.connection.sendPacket(packet);
        }
    }

    /** Abgelegt oder ausgeloggt: den Pfeil des Spielers von der Karte nehmen. */
    public static void removed(ItemStack stack, EntityPlayer player) {
        if (!(stack.getItem() instanceof ItemMap) || player.world.isRemote || player.inventory.hasItemStack(stack)) {
            return;
        }
        MapData data = ItemMap.loadMapData(stack.getMetadata(), player.world);
        if (data != null) {
            data.mapDecorations.remove(player.getName());
        }
        Map<Integer, Sent> perMap = SENT.get(player);
        if (perMap != null) {
            perMap.remove(Integer.valueOf(stack.getMetadata()));
        }
    }

    /**
     * Der Pfeil fuer den Spieler, wie Minecraft ihn setzt (MapData.updateDecorations
     * ist privat): auf der Karte mit Blickrichtung, knapp daneben als Punkt am Rand,
     * weiter weg gar nicht - ausser bei Karten mit unbegrenzter Verfolgung.
     */
    private static void marker(MapData data, World world, EntityPlayer player) {
        String name = player.getName();
        int size = 1 << data.scale;
        float fx = (float) (player.posX - (double) data.xCenter) / (float) size;
        float fz = (float) (player.posZ - (double) data.zCenter) / (float) size;
        byte x = (byte) ((int) ((double) (fx * 2.0F) + 0.5D));
        byte z = (byte) ((int) ((double) (fz * 2.0F) + 0.5D));
        MapDecoration.Type type = MapDecoration.Type.PLAYER;
        byte rotation;
        if (fx >= -63.0F && fz >= -63.0F && fx <= 63.0F && fz <= 63.0F) {
            double yaw = (double) player.rotationYaw;
            yaw += yaw < 0.0D ? -8.0D : 8.0D;
            rotation = (byte) ((int) (yaw * 16.0D / 360.0D));
            if (world.provider.shouldMapSpin(name, player.posX, player.posZ, yaw)) {
                int t = (int) (world.getWorldTime() / 10L);
                rotation = (byte) (t * t * 34187121 + t * 121 >> 15 & 15);
            }
        } else {
            if (Math.abs(fx) < 320.0F && Math.abs(fz) < 320.0F) {
                type = MapDecoration.Type.PLAYER_OFF_MAP;
            } else {
                if (!data.unlimitedTracking) {
                    data.mapDecorations.remove(name);
                    return;
                }
                type = MapDecoration.Type.PLAYER_OFF_LIMITS;
            }
            rotation = 0;
            if (fx <= -63.0F) {
                x = -128;
            }
            if (fz <= -63.0F) {
                z = -128;
            }
            if (fx >= 63.0F) {
                x = 127;
            }
            if (fz >= 63.0F) {
                z = 127;
            }
        }
        data.mapDecorations.put(name, new MapDecoration(type, x, z, rotation));
    }
}
