package net.milchmann77.milifi.util;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.mojang.authlib.GameProfile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.BlockEvent;

/**
 * Darf eine Maschine an einer Stelle etwas abbauen - mit den Rechten des
 * Spielers, der sie aufgestellt hat?
 *
 * Gefragt wird so, wie Schutz-Mods es erwarten: mit einem BlockEvent.BreakEvent
 * fuer einen FakePlayer, der Namen und UUID des Aufstellers traegt.
 * ForgeEssentials und FTB Utilities hoeren auf genau dieses Ereignis und brechen
 * es ab, wenn der Spieler dort nichts abbauen darf. Ohne Schutz-Mod darf die
 * Maschine alles, wie bisher.
 *
 * Die Antwort gilt je Stelle eine Weile (CACHE_TICKS), damit nicht jeder
 * Schritt einer Maschine das Ereignis neu ausloest.
 */
public final class MachinePermission {

    /** So lange gilt eine Antwort, in Ticks. */
    static final long CACHE_TICKS = 600L;

    /** Mehr Antworten merkt sich ein Cache nicht - dann faengt er neu an. */
    static final int CACHE_LIMIT = 16384;

    private final Map<Long, Long> allowedUntil = new HashMap<Long, Long>();
    private final Map<Long, Long> deniedUntil = new HashMap<Long, Long>();

    /**
     * Darf der Aufsteller hier abbauen? Ohne bekannten Aufsteller: ja - aeltere
     * Maschinen wissen nicht, wer sie gesetzt hat.
     *
     * @param column nur x und z zaehlen (fuer Schnee: je Spalte eine Antwort)
     */
    public boolean mayBreak(World world, BlockPos pos, @Nullable UUID owner, @Nullable String ownerName,
                            boolean column) {
        if (owner == null || !(world instanceof WorldServer)) {
            return true;
        }
        long key = column ? (((long) pos.getX()) << 32) ^ (pos.getZ() & 0xFFFFFFFFL) : pos.toLong();
        long now = world.getTotalWorldTime();
        Long until = allowedUntil.get(key);
        if (until != null && until.longValue() > now) {
            return true;
        }
        until = deniedUntil.get(key);
        if (until != null && until.longValue() > now) {
            return false;
        }
        boolean allowed = ask((WorldServer) world, pos, owner, ownerName);
        Map<Long, Long> cache = allowed ? allowedUntil : deniedUntil;
        if (cache.size() >= CACHE_LIMIT) {
            prune(cache, now);
        }
        cache.put(key, Long.valueOf(now + CACHE_TICKS));
        return allowed;
    }

    /** Alles vergessen - etwa wenn ein anderer Spieler die Maschine aufstellt. */
    public void clear() {
        allowedUntil.clear();
        deniedUntil.clear();
    }

    private static void prune(Map<Long, Long> cache, long now) {
        for (Iterator<Long> it = cache.values().iterator(); it.hasNext();) {
            if (it.next().longValue() <= now) {
                it.remove();
            }
        }
        if (cache.size() >= CACHE_LIMIT) {
            cache.clear();
        }
    }

    /** Die eigentliche Frage an die Schutz-Mods. */
    public static boolean ask(WorldServer world, BlockPos pos, UUID owner, @Nullable String ownerName) {
        IBlockState state = world.getBlockState(pos);
        EntityPlayer player = asPlayer(world, owner, ownerName, pos);
        if (player == null) {
            return true;
        }
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(world, pos, state, player);
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    /** Ein FakePlayer mit Namen und UUID des Aufstellers, an die Stelle gesetzt. */
    @Nullable
    static FakePlayer asPlayer(WorldServer world, UUID owner, @Nullable String ownerName, BlockPos at) {
        try {
            FakePlayer player = FakePlayerFactory.get(world,
                    new GameProfile(owner, ownerName == null || ownerName.isEmpty() ? "[milifi]" : ownerName));
            player.setPosition(at.getX() + 0.5D, at.getY() + 0.5D, at.getZ() + 0.5D);
            return player;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
