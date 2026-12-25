package net.milchmann77.milifi.compat.ir;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import cam72cam.immersiverailroading.gui.container.TankContainer;
import cam72cam.mod.gui.container.IContainerBuilder;
import cam72cam.mod.gui.container.ServerContainerBuilder;
import cam72cam.mod.item.ItemStackHandler;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Fuehrerstand fuer die Loks von Immersive Railroading - Haken aus core/IrCabTransformer in
 * TankContainer.draw, dem Fenster der Dieselloks (und Kesselwagen):
 *
 * - Elektroloks (ElectricTrains, irCabScreen) bekommen statt des Dieseltanks eine Anzeige:
 *   Stromquelle, Geschwindigkeit, Kilometerstand, Reichweite mit den Akkus, Verbrauch oder
 *   Rueckspeisung, Stromabnehmer und Akkustand - mit den beiden Akku-Plaetzen. Die Plaetze kommen in
 *   derselben Reihenfolge wie bei IR (Platz 0, Platz 1, dann das Inventar), nur an anderer Stelle.
 * - Dieselloks behalten IRs Tank-Fenster und bekommen eine Zeile mit dem Kilometerstand (Odometer).
 *
 * UMC ruft draw einmal mit dem ServerContainerBuilder (Plaetze anlegen, auf beiden Seiten) und auf dem
 * Client jedes Bild mit dem ClientContainerBuilder (zeichnen, TrainCabClient). Der Server merkt sich die
 * offenen Fenster (OPEN) und schickt dem Spieler alle CAB_TICKS Ticks die Werte (TrainCabNetwork).
 */
public final class TrainCab {

    /** So oft bekommt ein Spieler mit offenem Fenster neue Werte. */
    static final int CAB_TICKS = 5;
    /** Breite des Fensters in Plaetzen (wie IRs Tank-Fenster) und Zeilen der Anzeige. */
    static final int SLOTS_X = 10;
    static final int ROWS = 5;
    /** Nach so langer Zeit ohne Werte vergisst der Client eine Lok. */
    static final long FORGET_MS = 30_000L;

    /** Werte einer Lok, wie sie der Client vom Server bekommt. */
    public static final class CabState {
        public final double odometer;
        public final boolean electric;
        public final int flags;
        public final long rf;
        public final long regen;
        public final long rated;
        /** RF in den Akkus und ihr Fassungsvermoegen (Kommazahlen: Mekanisms Wuerfel fassen mehr als 2^31-1). */
        public final double stored;
        public final double capacity;
        public final float factor;
        public final double range;
        public final long time;

        CabState(TrainCabNetwork.Cab m) {
            this.odometer = m.odometer;
            this.electric = m.electric;
            this.flags = m.flags;
            this.rf = m.rf;
            this.regen = m.regen;
            this.rated = m.rated;
            this.stored = m.stored;
            this.capacity = m.capacity;
            this.factor = m.factor;
            this.range = m.range;
            this.time = System.currentTimeMillis();
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    /** Vom Server gemeldete Werte je Entity-Nummer (nur auf dem Client gefuellt). */
    public static final Map<Integer, CabState> CLIENT = new ConcurrentHashMap<Integer, CabState>();

    /** Offene Fenster (ServerContainerBuilder) und ihre Lok. */
    private static final Map<Object, LocomotiveDiesel> OPEN =
            Collections.synchronizedMap(new WeakHashMap<Object, LocomotiveDiesel>());
    /** Welches Fenster ein Spieler zuletzt bekommen hat. */
    private static final Map<EntityPlayer, Container> SENT =
            Collections.synchronizedMap(new WeakHashMap<EntityPlayer, Container>());

    public TrainCab() {
    }

    // ------------------------------------------------------------------
    // Haken aus core/IrCabTransformer
    // ------------------------------------------------------------------

    /** Anfang von TankContainer.draw: Elektrolok - eigene Anzeige, IR zeichnet nichts (true). */
    public static boolean draw(TankContainer container, IContainerBuilder builder) {
        LocomotiveDiesel loco = electricCab(container);
        if (loco == null) {
            return false;
        }
        boolean server = builder instanceof ServerContainerBuilder;
        if (server) {
            OPEN.put(builder, loco);
        }
        layout(builder, loco.cargoItems, server ? null : loco);
        return true;
    }

    /**
     * Das Fenster der Elektrolok: obere Leiste, der Bildschirm ueber ROWS Zeilen, in seiner letzten
     * Zeile links die beiden Akku-Plaetze (0 und 1), darunter das Inventar. Mit client != null wird
     * auch gezeichnet (TrainCabClient), sonst legt UMC nur die Plaetze an.
     */
    static void layout(IContainerBuilder builder, ItemStackHandler slots, LocomotiveDiesel client) {
        int y = builder.drawTopBar(0, 0, SLOTS_X);
        int top = y;
        for (int i = 0; i < ROWS; i++) {
            y = builder.drawSlotRow(null, 0, SLOTS_X, 0, y);
        }
        int bottom = y;
        int slotY = top + (ROWS - 1) * 18;
        if (client != null) {
            TrainCabClient.panel(builder, top, bottom);
        }
        builder.drawSlot(slots, 0, 1, slotY);
        builder.drawSlot(slots, 1, 19, slotY);
        y = builder.drawPlayerInventoryConnector(0, y, SLOTS_X);
        builder.drawPlayerInventory(y, SLOTS_X);
        if (client != null) {
            TrainCabClient.electric(builder, client, top, slotY);
        }
    }

    /** Ende von TankContainer.draw (IR hat gezeichnet): bei einer Diesellok der Kilometerstand. */
    public static void drawn(TankContainer container, IContainerBuilder builder) {
        try {
            if (!Milchmann77ConfigHandler.irOdometer || container == null
                    || !(container.stock instanceof LocomotiveDiesel)) {
                return;
            }
            LocomotiveDiesel loco = (LocomotiveDiesel) container.stock;
            if (builder instanceof ServerContainerBuilder) {
                OPEN.put(builder, loco);
                return;
            }
            TrainCabClient.dieselLine(builder, loco);
        } catch (RuntimeException e) {
            TickGuard.fail("Fuehrerstand", e);
        }
    }

    /** Die Lok, wenn dieses Fenster die Anzeige einer Elektrolok bekommt; sonst null. */
    static LocomotiveDiesel electricCab(TankContainer container) {
        try {
            if (!Milchmann77ConfigHandler.irCabScreen || container == null
                    || !(container.stock instanceof LocomotiveDiesel)) {
                return null;
            }
            LocomotiveDiesel loco = (LocomotiveDiesel) container.stock;
            return loco.cargoItems != null && ElectricTrains.electric(loco) ? loco : null;
        } catch (RuntimeException e) {
            TickGuard.fail("Fuehrerstand", e);
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Server: Werte an die Spieler mit offenem Fenster
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != Side.SERVER
                || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        try {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            Container open = player.openContainer;
            LocomotiveDiesel loco = open == null || open == player.inventoryContainer ? null : OPEN.get(open);
            if (loco == null) {
                SENT.remove(player);
                return;
            }
            if (SENT.get(player) == open && player.ticksExisted % CAB_TICKS != 0) {
                return;
            }
            SENT.put(player, open);
            TrainCabNetwork.send(player, message(loco));
        } catch (RuntimeException e) {
            TickGuard.fail("Fuehrerstand", e);
        }
    }

    /** Was der Server ueber die Lok weiss: Kilometerstand und bei einer Elektrolok Strom und Akkus. */
    static TrainCabNetwork.Cab message(LocomotiveDiesel loco) {
        TrainCabNetwork.Cab m = new TrainCabNetwork.Cab();
        m.entity = loco.getId();
        m.odometer = Milchmann77ConfigHandler.irOdometer ? Odometer.meters(loco) : -1;
        ElectricTrains.State s = ElectricTrains.electric(loco) ? ElectricTrains.serverState(loco) : null;
        if (s != null) {
            m.electric = true;
            m.flags = ElectricTrains.cabFlags(loco, s);
            m.rf = s.rf;
            m.regen = s.regen;
            m.rated = s.rated;
            m.stored = s.stored;
            m.capacity = s.capacity;
            m.factor = s.factor;
            m.range = ElectricTrains.rangeMeters(loco, s);
        }
        return m;
    }

    /** Client: Werte vergessen, die lange keiner mehr geschickt hat. */
    static void prune() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<Integer, CabState>> it = CLIENT.entrySet().iterator(); it.hasNext();) {
            if (now - it.next().getValue().time > FORGET_MS) {
                it.remove();
            }
        }
    }
}
