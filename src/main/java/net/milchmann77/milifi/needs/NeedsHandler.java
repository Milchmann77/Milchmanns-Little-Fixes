package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.entity.EntitySeat;
import net.milchmann77.milifi.init.MilifiAdvancements;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.milchmann77.milifi.tileentity.TileEntityPuddle;
import net.milchmann77.milifi.util.ThirstBridge;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Die Notdurft: essen und trinken fuellen den Vorrat, der Vorrat sickert
 * langsam nach, die Toilette leert wieder - und zwar auch nicht auf einen
 * Schlag, sondern solange man sitzen bleibt.
 *
 * Sind Blase und Darm leer und man bleibt sitzen, wird auch abgepumpt, was
 * noch unterwegs ist, bis man aufsteht. Man kann also auf der Schuessel AFK
 * gehen. Gespuelt wird erst beim Aufstehen.
 *
 * Gezaehlt wird auf drei Wegen: Essen mit Ess-Animation ueber
 * LivingEntityUseItemEvent.Finish, Essen ohne Animation ueber den Rechtsklick
 * und das Nachzaehlen im naechsten Tick, und alles Uebrige ueber den Waechter,
 * der in jedem Tick Hunger- und Durstbalken vergleicht.
 *
 * Alles hier laeuft auf der Serverseite. Der Client bekommt die Zahlen ueber
 * NeedsSync, damit die Anzeige ueber der Hotbar etwas zeigen kann.
 */
public class NeedsHandler {

    /** Abstand zwischen zwei Pruefungen fuer Warnung, Verdauung und Abgleich. */
    private static final int CHECK_INTERVAL = 20;

    /** Wie oft die dringende Meldung ueber der Hotbar erscheint, in Ticks. */
    private static final int URGENT_INTERVAL = 60;

    /** Abgleich mit dem Client waehrend eines laufenden Geschaefts, in Ticks. */
    private static final int SYNC_WHILE_BUSY = 4;

    /** Platz der zweiten Hand in InventoryPlayer (36 Inventar + 4 Ruestung). */
    private static final int OFFHAND_SLOT = 40;

    /**
     * Rechtsklicks mit Essen oder Trinken ohne Ess-Animation, die im naechsten
     * Tick nachgezaehlt werden. Nur auf dem Server-Thread benutzt.
     */
    private final Map<UUID, List<Bite>> pendingBites = new HashMap<UUID, List<Bite>>();

    /**
     * Wer auf der Toilette Blase und Darm schon einmal leer hatte und jetzt nur
     * noch sitzt (AFKacken) - Aufstehen ist dann der normale Schluss, auch wenn
     * inzwischen ein Schluck nachgekommen ist. Nur auf dem Server-Thread benutzt.
     */
    private final Set<UUID> emptied = new HashSet<UUID>();

    /** Was vor dem Rechtsklick in welchem Platz lag. */
    private static final class Bite {
        final int slot;
        final ItemStack before;

        Bite(int slot, ItemStack before) {
            this.slot = slot;
            this.before = before;
        }
    }

    /**
     * Hunger- und Durststand beim letzten Blick des Waechters, je Spieler.
     * Nur auf dem Server-Thread benutzt.
     */
    private final Map<UUID, Watch> lastStats = new HashMap<UUID, Watch>();

    /** Ein Stand, wie der Waechter ihn zuletzt gesehen hat. -1 heisst unbekannt. */
    private static final class Watch {
        int food = -1;
        int thirst = -1;
    }

    // ------------------------------------------------------------------
    // Konto anhaengen, ueber den Tod retten, zum Client schicken
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(NeedsCapability.KEY, new NeedsCapability.Provider());
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        INeeds oldOne = NeedsCapability.get(event.getOriginal());
        INeeds newOne = NeedsCapability.get(event.getEntityPlayer());
        if (oldOne == null || newOne == null) {
            return;
        }
        boolean death = event.isWasDeath();

        if (death && Milchmann77ConfigHandler.bladderResetOnDeath) {
            newOne.setUrine(0);
        } else {
            newOne.setUrine(oldOne.getUrine());
            newOne.addPendingUrine(oldOne.getPendingUrine());
        }
        if (death && Milchmann77ConfigHandler.bowelResetOnDeath) {
            newOne.setFeces(0);
        } else {
            newOne.setFeces(oldOne.getFeces());
            newOne.addPendingFeces(oldOne.getPendingFeces());
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerLoggedInEvent event) {
        // Ein Rechtsklick direkt vor dem Abmelden darf nach dem Wiederkommen
        // nicht gegen ein ganz anderes Inventar gerechnet werden.
        pendingBites.remove(event.player.getUniqueID());
        forget(event.player);
        push(event.player);
    }

    @SubscribeEvent
    public void onLogout(PlayerLoggedOutEvent event) {
        // Nichts liegen lassen, was sonst bis zum Neustart im Speicher bleibt.
        pendingBites.remove(event.player.getUniqueID());
        forget(event.player);
    }

    @SubscribeEvent
    public void onRespawn(PlayerRespawnEvent event) {
        forget(event.player);
        push(event.player);
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerChangedDimensionEvent event) {
        forget(event.player);
        push(event.player);
    }

    /**
     * Basislinie des Waechters wegwerfen.
     *
     * Nach dem Tod, beim Anmelden und beim Dimensionswechsel steht der
     * Hungerbalken wieder anders, ohne dass jemand gegessen haette - beim
     * Respawn gleich auf 20. Ohne dieses Vergessen wuerde der Waechter die
     * ganze Differenz als Mahlzeit verbuchen. Neu angelegt wird die Linie am
     * Anfang des naechsten Ticks oder beim naechsten Blick, je nachdem, was
     * zuerst kommt - gezaehlt wird dabei nichts.
     */
    private void forget(EntityPlayer player) {
        lastStats.remove(player.getUniqueID());
    }

    private void push(EntityPlayer player) {
        INeeds needs = NeedsCapability.get(player);
        if (needs != null) {
            needs.setActive(null, false);
            sound(player, needs, NeedsSync.SOUND_NONE);
        }
        if (player instanceof EntityPlayerMP) {
            NeedsSync.sendNow((EntityPlayerMP) player, needs, false);
        }
    }

    // ------------------------------------------------------------------
    // Essen und Trinken - geht in den Vorrat, nicht sofort in den Stand
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onUseFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (!counts(player)) {
            return;
        }

        INeeds needs = NeedsCapability.get(player);
        if (needs == null) {
            return;
        }

        ItemStack stack = event.getItem();
        int count = consumedCount(stack, event.getResultStack());
        boolean countedDrink = false;
        boolean countedFood = false;

        if (Milchmann77ConfigHandler.bladderEnabled) {
            int drink = DrinkRegistry.amountFor(stack);
            if (drink > 0) {
                needs.addPendingUrine(drink * count);
                countedDrink = true;
            }
        }
        if (Milchmann77ConfigHandler.bowelEnabled) {
            int food = FoodRegistry.amountFor(stack);
            if (food > 0) {
                needs.addPendingFeces(food * count);
                countedFood = true;
            }
        }

        // Was hier schon gezaehlt wurde, soll der Waechter nicht noch einmal
        // zaehlen. Was hier NICHT gezaehlt wurde, soll er sehr wohl bemerken -
        // deshalb wird nur die jeweils betroffene Seite abgehakt.
        anchor(player, countedFood, countedDrink);
    }

    /**
     * Wie viele Stueck wurden aufgebraucht?
     *
     * Fast immer eines. Isst eine Mod mehrere auf einmal, muss auch
     * entsprechend viel dabei herauskommen.
     */
    static int consumedCount(ItemStack before, ItemStack after) {
        if (before == null || before.isEmpty()) {
            return 1;
        }
        if (after == null || after.isEmpty()) {
            return Math.max(1, before.getCount());
        }
        if (after.getItem() == before.getItem() && after.getMetadata() == before.getMetadata()) {
            return Math.max(1, before.getCount() - after.getCount());
        }
        // Aus der Flasche wurde eine leere Flasche - das war genau eine.
        return 1;
    }

    /**
     * Essen und Trinken ohne Ess-Animation, etwa IndustrialCrafts gefuellte
     * Dosen: die verschwinden sofort beim Rechtsklick, ein
     * LivingEntityUseItemEvent.Finish kommt dafuer nie.
     *
     * Hier wird nur notiert, was im Platz lag. Ob und wie viel davon verzehrt
     * wurde, zaehlt onPlayerTick im naechsten Tick nach - IC2 isst gleich so
     * viele Dosen, wie in den Hunger passen, und gar keine, wenn man satt ist.
     *
     * LOWEST und ohne abgebrochene Events: hat eine andere Mod den Klick
     * abgefangen, wurde auch nichts gegessen.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        EntityPlayer player = event.getEntityPlayer();
        if (!counts(player)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || stack.getMaxItemUseDuration() > 0) {
            return;   // mit Animation: das zaehlt onUseFinish
        }
        boolean food = Milchmann77ConfigHandler.bowelEnabled && FoodRegistry.amountFor(stack) > 0;
        boolean drink = Milchmann77ConfigHandler.bladderEnabled && DrinkRegistry.amountFor(stack) > 0;
        if (!food && !drink) {
            return;
        }

        // Den Inventarplatz merken, nicht die Hand: wechselt jemand im selben
        // Tick den Hotbar-Platz, zaehlen wir sonst den falschen Stapel.
        int slot = event.getHand() == EnumHand.OFF_HAND ? OFFHAND_SLOT : player.inventory.currentItem;
        List<Bite> bites = pendingBites.get(player.getUniqueID());
        if (bites == null) {
            bites = new ArrayList<Bite>(2);
            pendingBites.put(player.getUniqueID(), bites);
        }
        bites.add(new Bite(slot, stack.copy()));
    }

    /** Zaehlt nach, was seit dem Rechtsklick aus dem Platz verschwunden ist. */
    private void settleBite(EntityPlayer player, INeeds needs, Bite bite) {
        ItemStack now = player.inventory.getStackInSlot(bite.slot);
        int left = !now.isEmpty()
                && now.getItem() == bite.before.getItem()
                && now.getMetadata() == bite.before.getMetadata()
                ? now.getCount() : 0;
        int eaten = bite.before.getCount() - left;
        if (eaten <= 0) {
            return;   // satt, Inventar voll oder sonst nichts passiert
        }

        boolean countedFood = false;
        boolean countedDrink = false;

        if (Milchmann77ConfigHandler.bowelEnabled) {
            int food = FoodRegistry.amountFor(bite.before);
            if (food > 0) {
                needs.addPendingFeces(food * eaten);
                countedFood = true;
            }
        }
        if (Milchmann77ConfigHandler.bladderEnabled) {
            int drink = DrinkRegistry.amountFor(bite.before);
            if (drink > 0) {
                needs.addPendingUrine(drink * eaten);
                countedDrink = true;
            }
        }

        anchor(player, countedFood, countedDrink);
    }

    // ------------------------------------------------------------------
    // Waechter: was gar nicht durch eine Hand geht
    // ------------------------------------------------------------------

    /**
     * Rechnet jede Zunahme von Hunger- und Durstbalken in den Vorrat, die
     * sonst niemand gemeldet hat.
     *
     * Es gibt Wege, auf denen Essen und Trinken nie in der Hand liegen:
     * IndustrialCrafts Quantenhelm isst Dosen aus dem Inventar, sobald der
     * Hunger sinkt, und der Thirst Quencher aus Tough Expansion fuellt den
     * Durstbalken aus seinem Wassertank. Beides loest weder einen Rechtsklick
     * noch ein Benutzen-Event aus - fuer die Registrierungen findet nichts
     * statt, im Bauch dagegen schon.
     *
     * Doppelt gezaehlt wird nichts: onUseFinish und settleBite haken ueber
     * anchor() ab, was sie schon verbucht haben.
     *
     * Geschaut wird in jedem Tick. Der Quantenhelm isst naemlich schon im Tick,
     * nachdem der Hunger um einen Punkt gesunken ist - tiefer steht der Balken
     * also nur einen einzigen Tick lang. Ein Blick pro Sekunde sieht fast
     * immer einen vollen Balken und bemerkt nie etwas. Dass Nachessen und
     * Sinken in denselben Tick fallen und sich aufheben, kommt nicht vor: nach
     * einer Dose puffert erst einmal die Saettigung, der Balken selbst sinkt
     * erst spaeter wieder. Ein Blick kostet zwei Abfragen - auch in jedem Tick
     * faellt das nicht ins Gewicht.
     */
    private void watch(EntityPlayer player, INeeds needs) {
        Watch last = lastStats.get(player.getUniqueID());
        if (last == null) {
            baseline(player);
            return;   // erster Blick: nur die Basislinie, gezaehlt wird nichts
        }
        int food = player.getFoodStats().getFoodLevel();
        int thirst = thirstOf(player);

        if (Milchmann77ConfigHandler.bowelEnabled && last.food >= 0 && food > last.food) {
            int mb = (int) Math.round((food - last.food)
                    * Milchmann77ConfigHandler.bowelPerFoodPoint);
            if (mb > 0) {
                needs.addPendingFeces(mb);
            }
        }
        last.food = food;

        if (Milchmann77ConfigHandler.bladderEnabled && last.thirst >= 0 && thirst > last.thirst) {
            int mb = (int) Math.round((thirst - last.thirst)
                    * Milchmann77ConfigHandler.bladderThirstToMilliBuckets);
            if (mb > 0) {
                needs.addPendingUrine(mb);
            }
        }
        last.thirst = thirst;
    }

    /** Legt die Basislinie des Waechters an, ohne etwas zu zaehlen. */
    private void baseline(EntityPlayer player) {
        Watch last = new Watch();
        last.food = player.getFoodStats().getFoodLevel();
        last.thirst = thirstOf(player);
        lastStats.put(player.getUniqueID(), last);
    }

    /**
     * Hakt den aktuellen Stand ab, damit der Waechter ihn nicht noch einmal
     * zaehlt - getrennt fuer Hunger und Durst, denn oft ist nur eines von
     * beidem verbucht worden.
     */
    private void anchor(EntityPlayer player, boolean food, boolean thirst) {
        Watch last = lastStats.get(player.getUniqueID());
        if (last == null) {
            return;   // noch keine Basislinie - der erste Blick legt sie an
        }
        if (food) {
            last.food = player.getFoodStats().getFoodLevel();
        }
        if (thirst) {
            last.thirst = thirstOf(player);
        }
    }

    /** Durststand, oder -1 wenn keine Mod einen Durst fuehrt. */
    private static int thirstOf(EntityPlayer player) {
        Integer value = ThirstBridge.get(player);
        return value == null ? -1 : value.intValue();
    }

    // ------------------------------------------------------------------
    // Jeder Tick: Waechter und laufendes Geschaeft. Jede Sekunde: Verdauung
    // und Warnung.
    // ------------------------------------------------------------------

    /**
     * HIGHEST, damit der Waechter am Tickende als Erster hinsieht: Minecraft
     * laesst den Hunger schon vorher sinken, was andere Mods am Tickende
     * nachfuettern - Baubles etwa ticken erst dort -, kommt aber danach. So
     * sieht er das Sinken in diesem Tick und das Nachfuettern im naechsten,
     * statt dass sich beides ungesehen aufhebt.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase != TickEvent.Phase.END) {
            // Fehlt dem Waechter die Basislinie - etwa nach dem Anmelden -,
            // wird sie jetzt angelegt, bevor in diesem Tick etwas passiert.
            // Sonst ginge verloren, was der Quantenhelm gleich im ersten Tick
            // isst.
            if (Milchmann77ConfigHandler.needsWatchStats && !player.world.isRemote
                    && !lastStats.containsKey(player.getUniqueID()) && counts(player)) {
                baseline(player);
            }
            return;
        }
        // Vor allen anderen Pruefungen abholen, damit nichts liegen bleibt.
        // Nur auf dem Server: im Einzelspieler tickt der Client im eigenen
        // Thread, und die Liste gehoert allein dem Server-Thread.
        List<Bite> bites = player.world.isRemote || pendingBites.isEmpty()
                ? null : pendingBites.remove(player.getUniqueID());
        if (!counts(player)) {
            return;
        }
        INeeds needs = NeedsCapability.get(player);
        if (needs == null) {
            return;
        }

        if (bites != null) {
            for (Bite bite : bites) {
                settleBite(player, needs, bite);
            }
        }

        // In jedem Tick, sonst entgeht ihm der Quantenhelm (siehe watch).
        // Erst nach den Bissen, damit die schon abgehakt sind.
        if (Milchmann77ConfigHandler.needsWatchStats) {
            watch(player, needs);
        }

        if (needs.getActivePos() != null) {
            relieve(player, needs);
            // Waehrend des Geschaefts oefter abgleichen, damit der Balken
            // sichtbar laeuft und nicht in Sekundenschritten springt.
            if (needs.getActivePos() != null && player.ticksExisted % SYNC_WHILE_BUSY == 0) {
                NeedsSync.sendIfChanged((EntityPlayerMP) player, needs, true);
            }
        }

        if (player.ticksExisted % CHECK_INTERVAL != 0) {
            return;
        }

        // 1200 Ticks sind eine Minute. Zum Grundtempo kommt ein Anteil dessen,
        // was noch unterwegs ist - nach mehreren Mahlzeiten geht es schneller.
        // Auch auf der Toilette: Was dabei in Blase und Darm ankommt, geht dort
        // gleich weiter in die Schuessel (relieve) - 2 Liter Tee kommen auch im
        // Sitzen nur nach und nach.
        needs.digest(Milchmann77ConfigHandler.needsDigestPerMinute / 1200.0D,
                Milchmann77ConfigHandler.needsDigestPercentPerMinute / 100.0D / 1200.0D,
                CHECK_INTERVAL);

        if (Milchmann77ConfigHandler.bladderEnabled) {
            check(player, needs, false,
                    needs.getUrine(), Milchmann77ConfigHandler.bladderCapacity,
                    Milchmann77ConfigHandler.bladderWarnPercent,
                    Milchmann77ConfigHandler.bladderUrgentPercent);
        }
        if (Milchmann77ConfigHandler.bowelEnabled) {
            check(player, needs, true,
                    needs.getFeces(), Milchmann77ConfigHandler.bowelCapacity,
                    Milchmann77ConfigHandler.bowelWarnPercent,
                    Milchmann77ConfigHandler.bowelUrgentPercent);
        }

        NeedsSync.sendIfChanged((EntityPlayerMP) player, needs,
                needs.getActivePos() != null);
    }

    private void check(EntityPlayer player, INeeds needs, boolean bowel,
                       int amount, int capacityRaw, int warnAt, int urgentAt) {

        int capacity = Math.max(1, capacityRaw);

        if (amount >= capacity) {
            if (relievingNow(needs, bowel)) {
                // Sitzt er auf der Toilette (die Blase: auch am Urinal oder
                // Waschbecken), geht es dort hinein - kein Unfall daneben, auch
                // wenn er erst noch pinkelt (relieve: ein voller Darm wartet nicht).
                return;
            }
            if (bowel) {
                bowelAccident(player, needs);
            } else {
                bladderAccident(player, needs);
            }
            return;
        }

        int percent = amount * 100 / capacity;
        String prefix = bowel ? "milifi.needs.feces." : "milifi.needs.urine.";

        if (percent >= urgentAt) {
            if (player.ticksExisted % URGENT_INTERVAL == 0) {
                player.sendStatusMessage(new TextComponentTranslation(prefix + "urgent", percent)
                        .setStyle(warningStyle(bowel)), true);
            }
            needs.setWarned(bowel, true);
        } else if (percent >= warnAt) {
            if (!needs.isWarned(bowel)) {
                player.sendMessage(new TextComponentTranslation(prefix + "warn", percent)
                        .setStyle(warningStyle(bowel)));
                needs.setWarned(bowel, true);
            }
        } else {
            needs.setWarned(bowel, false);
        }
    }

    /**
     * Wird das gerade an Toilette, Urinal oder Waschbecken erledigt? Die Blase an
     * allen dreien, der Darm nur auf der Toilette.
     */
    static boolean relievingNow(INeeds needs, boolean bowel) {
        return needs.getActivePos() != null && (!bowel || !needs.isActiveUrinal());
    }

    /**
     * Pinkeln gelb, Kacken braun - so weit es der Chat von 1.12 kann: er kennt
     * nur die 16 Farbcodes, und Gold kommt Braun am naechsten.
     *
     * Die Farbe haengt an der ganzen Nachricht. Der Farbcode in der
     * Sprachdatei allein gilt im Chat nur bis zur eingesetzten Prozentzahl,
     * danach waere alles weiss. Ueber der Hotbar ist es umgekehrt: dort zeigt
     * 1.12 nur den Text ohne Stil, da zaehlt allein der Code in der
     * Sprachdatei - deshalb steht die Farbe an beiden Stellen.
     */
    private static Style warningStyle(boolean bowel) {
        return new Style().setColor(bowel ? TextFormatting.GOLD : TextFormatting.YELLOW);
    }

    // ------------------------------------------------------------------
    // Unfall
    // ------------------------------------------------------------------

    private void bladderAccident(EntityPlayer player, INeeds needs) {
        World world = player.world;
        BlockPos feet = feetPos(player);

        // Im Wasser gibt es keine Pfuetze: das Wasser dort wird zu Abwasser.
        BlockPos sewage = SewageTanks.pollute(world, feet);
        if (sewage != null) {
            needs.setUrine(0);
            world.playSound(null, sewage, SoundEvents.ENTITY_GENERIC_SPLASH,
                    SoundCategory.PLAYERS, 0.6F, 1.4F);
            player.sendMessage(new TextComponentTranslation("milifi.needs.urine.accident.water"));
            shame(player, false);
            return;
        }

        // Unter die Fuesse, und liegt dort schon eine, direkt daneben. Ohne
        // Boden unter den Fuessen (im Sprung, im Flug) faellt sie hinunter.
        BlockPos spot = PuddleSpot.find(world, feet, player.posX, player.posZ);
        if (spot == null && PuddleGravity.canDropFrom(world, feet)) {
            spot = feet;
        }
        if (spot != null) {
            world.setBlockState(spot, MilifiBlocks.puddle.getDefaultState(), 3);
            TileEntity te = world.getTileEntity(spot);
            if (te instanceof TileEntityPuddle) {
                ((TileEntityPuddle) te).setOwner(player.getUniqueID(), player.getName());
            }
        } else if (!world.getBlockState(feet).getMaterial().isLiquid()) {
            // Eine Pfuetze muss immer entstehen - wo keine hinpasst, laeuft es
            // als Abwasser davon: an den Fuessen oder, wo die stecken, darueber.
            // Im Wasser nicht: dort gilt allein needsPolluteWater (oben).
            sewage = SewageTanks.placeSewage(world, feet);
            if (sewage == null) {
                sewage = SewageTanks.placeSewage(world, feet.up());
            }
        }

        needs.setUrine(0);

        BlockPos where = spot != null ? spot : sewage != null ? sewage : feet;
        world.playSound(null, where, SoundEvents.ENTITY_GENERIC_SPLASH,
                SoundCategory.PLAYERS, 0.6F, 1.4F);
        player.sendMessage(new TextComponentTranslation(spot != null ? "milifi.needs.urine.accident"
                : sewage != null ? "milifi.needs.urine.accident.sewage" : "milifi.needs.urine.accident.nospace"));
        shame(player, false);
    }

    private void bowelAccident(EntityPlayer player, INeeds needs) {
        World world = player.world;
        needs.setFeces(0);

        // Im Wasser bleibt kein Haeufchen liegen: das Wasser dort wird zu Abwasser.
        BlockPos sewage = SewageTanks.pollute(world, feetPos(player));
        if (sewage == null) {
            spawnPoop(world, player.posX, player.getEntityBoundingBox().minY + 0.1D, player.posZ,
                    player.getUniqueID(), player.getName());
        }

        world.playSound(null, player.getPosition(), Milchmann77Sounds.DOG_FARTING,
                SoundCategory.PLAYERS, Milchmann77ConfigHandler.fartVolume, 0.8F);
        player.sendMessage(new TextComponentTranslation(sewage != null
                ? "milifi.needs.feces.accident.water" : "milifi.needs.feces.accident"));
        shame(player, true);
    }

    /** So viele Sprueche je Art stehen in den Sprachdateien: milifi.needs.shame.urine.1 bis .25, feces ebenso. */
    static final int SHAME_LINES = 25;
    private static final Random SHAME_RANDOM = new Random();
    /** Der zuletzt gezeigte Spruch je Art (0-basiert) - nie zweimal hintereinander derselbe. */
    private static int lastUrineShame = -1;
    private static int lastFecesShame = -1;

    /**
     * Alle sollen es mitbekommen: ein Spruch im Chat des ganzen Servers, jedes
     * Mal ein anderer - gelb fuers Einnaessen, braun (Gold) fuers Einkacken.
     * Uebersetzt wird beim Empfaenger, jeder liest ihn in seiner Sprache.
     */
    static void shame(EntityPlayer player, boolean feces) {
        MinecraftServer server = player.getServer();
        if (!Milchmann77ConfigHandler.needsShameMessages || server == null) {
            return;
        }
        int last = feces ? lastFecesShame : lastUrineShame;
        int pick = pickShame(SHAME_RANDOM, last);
        if (feces) {
            lastFecesShame = pick;
        } else {
            lastUrineShame = pick;
        }
        TextComponentTranslation text = new TextComponentTranslation(
                "milifi.needs.shame." + (feces ? "feces." : "urine.") + (pick + 1), player.getDisplayName());
        text.setStyle(new Style().setColor(feces ? TextFormatting.GOLD : TextFormatting.YELLOW));
        server.getPlayerList().sendMessage(text);
    }

    /** Ein zufaelliger Spruch 0 .. SHAME_LINES-1, nicht der letzte (last, -1: keiner). */
    static int pickShame(Random random, int last) {
        if (last < 0 || last >= SHAME_LINES) {
            return random.nextInt(SHAME_LINES);
        }
        int pick = random.nextInt(SHAME_LINES - 1);
        return pick >= last ? pick + 1 : pick;
    }

    /** Setzt ein Haeufchen in die Welt. Auch fuer Tiere gedacht. */
    public static void spawnPoop(World world, double x, double y, double z,
                                 java.util.UUID ownerId, String ownerName) {
        if (world.isRemote) {
            return;
        }
        EntityPoop poop = new EntityPoop(world, x, y, z);
        poop.setOwner(ownerId, ownerName);
        world.spawnEntity(poop);
    }

    private static BlockPos feetPos(EntityPlayer player) {
        return new BlockPos(player.posX, player.getEntityBoundingBox().minY, player.posZ);
    }

    // ------------------------------------------------------------------
    // Rechtsklick: Pfuetze wegwischen, Toilette benutzen
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        if (player instanceof FakePlayer) {
            return;
        }

        BlockPos pos = event.getPos();

        // Aufwischen laeuft vor allen anderen Pruefungen und ohne counts():
        // auch wer im Kreativmodus baut, will die Sauerei loswerden.
        if (world.getBlockState(pos).getBlock() == MilifiBlocks.puddle) {
            wipe(event, player, world, pos);
            return;
        }

        ToiletRegistry.Kind kind = ToiletRegistry.kindOf(world, pos);
        if (kind == ToiletRegistry.Kind.NONE) {
            return;
        }

        // Besetzt? Dann geht es fuer niemanden weiter, auch nicht im
        // Kreativmodus. Der Klick wird ganz geschluckt, mit beiden Haenden -
        // sonst setzt eine Deko-Mod wie DecoCraft, die ihre Toilette als Stuhl
        // fuehrt, einen trotzdem dazu. Nur wer schleicht, bleibt unbehelligt:
        // damit wird der Block ohnehin nicht benutzt, man baut hoechstens
        // etwas daran.
        EntityPlayer occupant = occupant(world, pos, player);
        if (occupant != null) {
            if (!player.isSneaking()) {
                event.setCanceled(true);
                if (event.getHand() == EnumHand.MAIN_HAND) {
                    player.sendStatusMessage(new TextComponentTranslation(
                            "milifi.needs.occupied", occupant.getName()), true);
                }
            }
            return;
        }

        if (event.getHand() != EnumHand.MAIN_HAND) {
            return;   // sonst laeuft alles doppelt durch
        }
        if (!counts(player)) {
            return;
        }

        INeeds needs = NeedsCapability.get(player);
        if (needs == null) {
            return;
        }
        startSession(player, needs, world, pos, kind);
    }

    /**
     * Wer ist hier gerade dran? Ein anderer Spieler, der an dieser Stelle ein
     * Geschaeft laufen hat - oder darauf sitzt, auch wenn bei ihm gerade
     * nichts ansteht, und auch auf dem Sitz einer Deko-Mod. Oder null.
     *
     * Toilette, Urinal und Waschbecken sind so immer nur fuer einen da.
     */
    private static EntityPlayer occupant(World world, BlockPos pos, EntityPlayer self) {
        for (EntityPlayer other : world.playerEntities) {
            if (other == self || other.isDead) {
                continue;
            }
            INeeds needs = NeedsCapability.get(other);
            if ((needs != null && pos.equals(needs.getActivePos())) || sitsOn(other, pos)) {
                return other;
            }
        }
        return null;
    }

    /**
     * Sitzt der Spieler auf genau diesem Block? Gleich, worauf - unser Sitz
     * steht je nach Einstellung etwas hoeher oder tiefer, der von DecoCraft
     * woanders; entscheidend ist, dass er ueber diesem Block steht.
     */
    private static boolean sitsOn(EntityPlayer player, BlockPos pos) {
        Entity seat = player.getRidingEntity();
        return seat != null
                && Math.abs(seat.posX - (pos.getX() + 0.5D)) < 0.5D
                && Math.abs(seat.posZ - (pos.getZ() + 0.5D)) < 0.5D
                && seat.posY > pos.getY() - 1.0D
                && seat.posY < pos.getY() + 2.0D;
    }

    /** Hinsetzen und loslegen - oder erklaeren, warum nicht. */
    private void startSession(EntityPlayer player, INeeds needs, World world, BlockPos pos,
                              ToiletRegistry.Kind kind) {

        // Waschbecken gehen wie ein Urinal - im Stehen, nur die Blase.
        boolean urinal = kind.urineOnly();

        if (pos.equals(needs.getActivePos())) {
            return;   // laeuft hier schon, kein zweites Mal ansetzen
        }

        // Auf die Schuessel setzen darf man sich auch, wenn nichts ansteht -
        // die Meldung kommt dann trotzdem.
        if (!urinal) {
            sit(player, pos);
        }

        if (!SewageTanks.hasTank(world, pos)) {
            player.sendMessage(new TextComponentTranslation("milifi.needs.clogged"));
            return;
        }

        int urine = Milchmann77ConfigHandler.bladderEnabled ? needs.getUrine() : 0;
        int feces = !urinal && Milchmann77ConfigHandler.bowelEnabled ? needs.getFeces() : 0;
        // Auf der Schuessel geht auch weg, was noch unterwegs ist - siehe relieve().
        int transit = urinal ? 0
                : (Milchmann77ConfigHandler.bladderEnabled ? needs.getPendingUrine() : 0)
                + (Milchmann77ConfigHandler.bowelEnabled ? needs.getPendingFeces() : 0);

        if (urine + feces + transit <= 0) {
            boolean wrongPlace = urinal
                    && Milchmann77ConfigHandler.bowelEnabled
                    && needs.getFeces() > 0;
            // In den Chat, nicht ueber die Hotbar: sitzend liest man das sonst
            // gar nicht mehr.
            player.sendMessage(new TextComponentTranslation(
                    wrongPlace ? "milifi.needs.urinal.only" : "milifi.needs.nothing"));
            return;
        }

        needs.setActive(pos, urinal);
        NeedsSync.sendNow((EntityPlayerMP) player, needs, true);
    }

    /** Setzt den Spieler auf die Schuessel, falls er nicht ohnehin schon sitzt. */
    private void sit(EntityPlayer player, BlockPos pos) {
        if (player.isRiding()) {
            return;   // DecoCraft-Stuehle setzen einen selbst hin
        }
        EntitySeat seat = new EntitySeat(player.world, pos,
                Milchmann77ConfigHandler.needsSeatHeight);
        player.world.spawnEntity(seat);
        player.startRiding(seat, true);
    }

    // ------------------------------------------------------------------
    // Das eigentliche Geschaeft, ein Schluck pro Tick
    // ------------------------------------------------------------------

    private void relieve(EntityPlayer player, INeeds needs) {
        World world = player.world;
        BlockPos pos = needs.getActivePos();
        boolean urinal = needs.isActiveUrinal();

        ToiletRegistry.Kind kind = pos == null || !world.isBlockLoaded(pos)
                ? ToiletRegistry.Kind.NONE : ToiletRegistry.kindOf(world, pos);
        if (kind == ToiletRegistry.Kind.NONE) {
            stop(player, needs, null);
            return;
        }

        int urine = Milchmann77ConfigHandler.bladderEnabled ? needs.getUrine() : 0;
        int feces = !urinal && Milchmann77ConfigHandler.bowelEnabled ? needs.getFeces() : 0;

        if (urinal) {
            double range = Math.max(1.0D, Milchmann77ConfigHandler.needsUrinalRange);
            double distance = player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D,
                    pos.getZ() + 0.5D);
            if (distance > range * range) {
                stop(player, needs, "milifi.needs.interrupted");
                return;
            }
        } else {
            Entity seat = player.getRidingEntity();
            if (seat == null || seat.getDistanceSq(pos) > 4.0D) {
                // Aufgestanden. Waren Blase und Darm einmal leer, ist das der
                // normale Schluss - auch wenn seitdem ein Schluck nachgekommen
                // ist oder noch etwas unterwegs war. Sonst ein Abbruch.
                if (urine + feces <= 0 || emptied.contains(player.getUniqueID())) {
                    finish(player, needs, pos, kind);
                } else {
                    stop(player, needs, "milifi.needs.interrupted");
                }
                return;
            }
        }

        // Erst die Blase, dann der Darm - nacheinander, nicht gleichzeitig. Ist der
        // Darm aber schon voll (100 %), wartet er nicht, bis die Blase leer ist:
        // dann geht beides zugleich.
        int rate = Math.max(1, Milchmann77ConfigHandler.needsRelievePerTick);
        int fromUrine = Math.min(rate, urine);
        boolean bowelFull = feces >= Math.max(1, Milchmann77ConfigHandler.bowelCapacity);
        int fromFeces = Math.min(bowelFull ? rate : rate - fromUrine, feces);

        if (fromUrine + fromFeces <= 0) {
            if (urinal) {
                finish(player, needs, pos, kind);
                return;
            }
            // Beides leer, und man sitzt noch: AFKacken. Was noch unterwegs ist,
            // kommt mit der Verdauung nach und nach in Blase und Darm (onPlayerTick)
            // und geht von dort gleich hier ab. Das Geraeusch laeuft so lange
            // weiter, wie noch etwas unterwegs ist - sonst ginge es jede Sekunde
            // an und aus.
            emptied.add(player.getUniqueID());
            boolean pendingUrine = Milchmann77ConfigHandler.bladderEnabled && needs.getPendingUrine() > 0;
            boolean pendingFeces = Milchmann77ConfigHandler.bowelEnabled && needs.getPendingFeces() > 0;
            sound(player, needs, pendingUrine ? NeedsSync.SOUND_PEE
                    : pendingFeces ? NeedsSync.SOUND_POOP : NeedsSync.SOUND_NONE);
            return;
        }

        int total = fromUrine + fromFeces;
        int accepted;
        if (SewageTanks.fluidAvailable()) {
            accepted = SewageTanks.push(world, pos, total);
            if (accepted <= 0) {
                // Tank voll, oder er haelt schon eine andere Fluessigkeit.
                stop(player, needs, "milifi.needs.tankfull");
                return;
            }
        } else {
            // Die eingestellte Fluessigkeit gibt es nicht - etwa ohne
            // Industrial Foregoing. Gespuelt wird trotzdem, es landet nur
            // nichts im Tank. SewageTanks meldet das einmal im Log.
            accepted = total;
        }

        int takeUrine = Math.min(accepted, fromUrine);
        int takeFeces = Math.min(accepted - takeUrine, fromFeces);
        if (takeUrine > 0) {
            needs.setUrine(needs.getUrine() - takeUrine);
        }
        if (takeFeces > 0) {
            needs.setFeces(needs.getFeces() - takeFeces);
        }

        // Laeuft in diesem Tick beides, war die Blase eben fertig - dann ist
        // der Darm dran.
        sound(player, needs, takeFeces > 0 ? NeedsSync.SOUND_POOP
                : takeUrine > 0 ? NeedsSync.SOUND_PEE : NeedsSync.SOUND_NONE);

        // Das Osterei: wer ins Waschbecken pinkelt, ist ein Waschbeckenpisser.
        // Erst wenn wirklich etwas im Becken gelandet ist, nicht schon beim
        // Anklicken - sonst gaebe es den Fortschritt auch bei vollem Tank.
        if (takeUrine > 0 && kind == ToiletRegistry.Kind.SINK) {
            MilifiAdvancements.grant(player, MilifiAdvancements.WASCHBECKENPISSER);
        }
    }

    /** Fertig. Gespuelt wird an Toilette und Urinal - ein Waschbecken hat keine Spuelung. */
    private void finish(EntityPlayer player, INeeds needs, BlockPos pos, ToiletRegistry.Kind kind) {
        if (kind != ToiletRegistry.Kind.SINK) {
            player.world.playSound(null, pos, Milchmann77Sounds.TOILET_FLUSH,
                    SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        stop(player, needs, "milifi.needs.finished");
    }

    private void stop(EntityPlayer player, INeeds needs, String message) {
        emptied.remove(player.getUniqueID());
        needs.setActive(null, false);
        sound(player, needs, NeedsSync.SOUND_NONE);
        if (message != null) {
            player.sendStatusMessage(new TextComponentTranslation(message), true);
        }
        if (player instanceof EntityPlayerMP) {
            NeedsSync.sendNow((EntityPlayerMP) player, needs, false);
        }
    }

    // ------------------------------------------------------------------
    // Geraeusche beim Pinkeln und Kacken
    // ------------------------------------------------------------------

    /**
     * Schaltet das Geraeusch um. Ein Paket geht nur raus, wenn sich etwas
     * aendert; die Clients spielen es bis dahin in Schleife.
     *
     * Ist es in der Config abgeschaltet, bleibt es still - auch mitten im
     * Geschaeft: beim naechsten Tick geht dann ein "aus" hinaus, und
     * umgekehrt ein "an", sobald es wieder eingeschaltet ist.
     */
    private void sound(EntityPlayer player, INeeds needs, int sound) {
        if (!NeedsSync.soundEnabled(sound)) {
            sound = NeedsSync.SOUND_NONE;
        }
        if (needs.getSound() == sound) {
            return;
        }
        needs.setSound(sound);
        if (player instanceof EntityPlayerMP) {
            NeedsSync.sendSound((EntityPlayerMP) player, sound);
        }
    }

    /** Wer einen Spieler erst jetzt zu sehen bekommt, soll auch hoeren, was er gerade tut. */
    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof EntityPlayer)
                || !(event.getEntityPlayer() instanceof EntityPlayerMP)) {
            return;
        }
        INeeds needs = NeedsCapability.get((EntityPlayer) event.getTarget());
        if (needs != null && needs.getSound() != NeedsSync.SOUND_NONE) {
            NeedsSync.sendSound((EntityPlayerMP) event.getEntityPlayer(),
                    event.getTarget().getEntityId(), needs.getSound());
        }
    }

    // ------------------------------------------------------------------
    // Aufwischen
    // ------------------------------------------------------------------

    /**
     * Pfuetze mit dem konfigurierten Werkzeug wegwischen.
     *
     * Vorgabe ist minecraft:paper, und heraus kommt getraenktes Papier. Von
     * Hand geht es nicht - der Block ist unzerstoerbar.
     */
    private void wipe(PlayerInteractEvent.RightClickBlock event, EntityPlayer player,
                      World world, BlockPos pos) {

        ItemStack held = event.getItemStack();
        if (!WipeRegistry.isTool(held)) {
            return;   // andere Gegenstaende lassen die Pfuetze in Ruhe
        }

        world.setBlockToAir(pos);
        world.playSound(null, pos, SoundEvents.BLOCK_SLIME_PLACE,
                SoundCategory.BLOCKS, 0.5F, 1.3F);

        if (!player.capabilities.isCreativeMode) {
            held.shrink(1);
            ItemStack result = WipeRegistry.result();
            if (!result.isEmpty()) {
                ItemHandlerHelper.giveItemToPlayer(player, result);
            }
        }

        player.swingArm(event.getHand());
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------

    /** Zaehlt die Notdurft fuer diesen Spieler gerade ueberhaupt? */
    static boolean counts(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return false;
        }
        if (!Milchmann77ConfigHandler.bladderEnabled
                && !Milchmann77ConfigHandler.bowelEnabled) {
            return false;
        }
        if (player instanceof FakePlayer || !(player instanceof EntityPlayerMP)) {
            return false;
        }
        if (Milchmann77ConfigHandler.bladderIgnoreCreative
                && (player.capabilities.isCreativeMode || player.isSpectator())) {
            return false;
        }
        return true;
    }
}
