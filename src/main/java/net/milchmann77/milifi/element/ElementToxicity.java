package net.milchmann77.milifi.element;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Giftige Elemente: Wer sie bei sich hat, wird vergiftet - ausser ein
 * vollstaendiger Hazmat-Anzug schuetzt (wie bei der Strahlung).
 *
 * Giftig ist, was als Element selbst nach GHS (CLP-Verordnung, Anhang VI,
 * sonst die uebliche Einstufung der Hersteller) den Totenkopf traegt - und Blei,
 * das als fortpflanzungsgefaehrdendes Dauergift (Repr. 1A) bekannt ist:
 *
 *   Lebensgefahr (H300/H330, Vergiftung II)   Beryllium, Fluor, Phosphor
 *                                             (weisser - die Bezugsform des
 *                                             Elements), Cadmium, Brom,
 *                                             Quecksilber, Thallium, Uran
 *   Giftig (H301/H331 oder Repr. 1A, I)       Chlor, Arsen, Selen, Blei
 *
 * Uran ist dazu radioaktiv; die anderen radioaktiven Elemente schaden ueber
 * ihre Strahlung. Erze vergiften nie - wie sie auch nicht strahlen.
 *
 * Die Dauer waechst wie bei der Strahlung in der Naehe: je Sekunde mit dem
 * Gift im Inventar eine Sekunde Vergiftung mehr, nach 15 Sekunden also 15
 * Sekunden; ohne sinkt sie um eine Sekunde je Sekunde. Der Zaehler steht in
 * den Daten des Spielers und bleibt ueber das Abmelden.
 *
 * Gilt fuer alles, was im OreDict als Element steht (Barren, Staub, Block,
 * Nugget, Platte ... aus jeder Mod), fuer milifis eigene Elemente und fuer
 * Behaelter mit Brom, Quecksilber, Fluor oder Chlor.
 */
public final class ElementToxicity {

    /** Wie giftig. */
    public enum Level {
        NONE(-1),
        /** Giftig: Vergiftung I. */
        TOXIC(0),
        /** Lebensgefahr: Vergiftung II. */
        FATAL(1);

        /** Verstaerker der Vergiftung, -1: keine. */
        public final int amplifier;

        Level(int amplifier) {
            this.amplifier = amplifier;
        }

        public Level max(Level other) {
            return other.ordinal() > ordinal() ? other : this;
        }
    }

    /** Einmal je Sekunde. */
    static final int INTERVAL_TICKS = 20;

    /** Die Sekunden mit Gift, in getEntityData() des Spielers. */
    static final String TAG = "milifiToxicSeconds";

    /** Laenger als eine Stunde waechst es nicht. */
    static final int MAX_SECONDS = 3600;

    private static final Map<Element, Level> LEVELS = new EnumMap<Element, Level>(Element.class);

    static {
        for (Element e : new Element[] {Element.BERYLLIUM, Element.FLUORINE, Element.PHOSPHORUS, Element.CADMIUM,
                Element.BROMINE, Element.MERCURY, Element.THALLIUM, Element.URANIUM}) {
            LEVELS.put(e, Level.FATAL);
        }
        for (Element e : new Element[] {Element.CHLORINE, Element.ARSENIC, Element.SELENIUM, Element.LEAD}) {
            LEVELS.put(e, Level.TOXIC);
        }
    }

    /** Je Gegenstand (Item und Metadaten): wie giftig er ist. */
    private static final Map<Long, Level> CACHE = new ConcurrentHashMap<Long, Level>();

    private ElementToxicity() {
    }

    /** Wie giftig ein Element ist. */
    public static Level of(Element e) {
        Level level = e == null ? null : LEVELS.get(e);
        return level == null ? Level.NONE : level;
    }

    /** Wie giftig ein Stapel ist - egal wie viele es sind. Erze nie. */
    public static Level of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Level.NONE;
        }
        long key = ((long) Item.getIdFromItem(stack.getItem()) << 16) | (stack.getMetadata() & 0xFFFF);
        Level level = CACHE.get(key);
        if (level == null) {
            level = lookup(stack);
            CACHE.put(key, level);
        }
        // Was in einem Behaelter ist, aendert sich - darum jedes Mal neu.
        if (stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            FluidStack fluid = FluidUtil.getFluidContained(stack);
            if (fluid != null && fluid.getFluid() != null && fluid.amount > 0) {
                level = level.max(of(ElementOreDict.fluid(fluid.getFluid().getName())));
            }
        }
        return level;
    }

    private static Level lookup(ItemStack stack) {
        Level level = Level.NONE;
        if (stack.getItem() instanceof IElementItem) {
            IElementItem item = (IElementItem) stack.getItem();
            if (item.form(stack) != ElementForm.ORE) {
                level = of(item.element(stack));
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
            if (match != null && !match.isOre()) {
                level = level.max(of(match.element));
            }
        }
        return level;
    }

    /** Das Giftigste im ganzen Inventar, Ruestung und Zweithand eingeschlossen. */
    public static Level inventory(EntityPlayer player) {
        Level level = Level.NONE;
        for (ItemStack stack : player.inventory.mainInventory) {
            level = level.max(of(stack));
        }
        for (ItemStack stack : player.inventory.armorInventory) {
            level = level.max(of(stack));
        }
        for (ItemStack stack : player.inventory.offHandInventory) {
            level = level.max(of(stack));
        }
        return level;
    }

    /** Vergisst, was ueber die Gegenstaende bekannt ist - nach dem Laden der Elemente. */
    static void clearCache() {
        CACHE.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase != TickEvent.Phase.END || player.world.isRemote || !Milchmann77ConfigHandler.toxicElements
                || player.ticksExisted % INTERVAL_TICKS != 0) {
            return;
        }
        try {
            tick(player);
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Giftige Elemente", e);
        }
    }

    /** Ein Takt: mit Gift und ohne Schutz eine Sekunde mehr, sonst eine weniger. */
    static void tick(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        int before = Math.max(0, Math.min(data.getInteger(TAG), MAX_SECONDS));
        Level level = Level.NONE;
        if (!player.isCreative() && !player.isSpectator()) {
            level = inventory(player);
        }
        int now;
        if (level != Level.NONE && !RadiationEffect.get().isProtected(player)) {
            now = Math.min(before + 1, MAX_SECONDS);
            player.addPotionEffect(new PotionEffect(MobEffects.POISON, now * 20, level.amplifier));
        } else {
            now = Math.max(0, before - 1);
        }
        if (now > 0) {
            data.setInteger(TAG, now);
        } else if (data.hasKey(TAG)) {
            data.removeTag(TAG);
        }
    }
}
