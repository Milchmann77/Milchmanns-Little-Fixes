package net.milchmann77.milifi.element;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Strahlung nach dem Prinzip von IC2: Wer ein radioaktives Element im Inventar
 * hat, bekommt die Strahlenkrankheit von IC2 - Schaden in kurzen Abstaenden,
 * solange der Effekt laeuft. Ein vollstaendiger Hazmat-Anzug von IC2 schuetzt.
 *
 * Wie stark, haengt am Element (Element.Radiation, nach der Halbwertszeit) und
 * an der Menge: ein Block ist neunmal so radioaktiv wie Barren und Staub - er
 * macht neunmal so viel Schaden je Treffer. Erze strahlen nie - wer Uran abbaut,
 * soll nicht gleich daran sterben.
 *
 * Das gilt fuer alles, was im OreDict als radioaktives Element steht, auch aus
 * anderen Mods - und fuer Behaelter mit Radon. Desh strahlt wie sein
 * Einsteinium (ElementCompound). Ohne IC2 gibt es statt der
 * Strahlenkrankheit Wither, und nichts schuetzt.
 */
public final class ElementRadiation {

    /** Wie oft das Inventar durchgesehen wird. Die Effekte dauern ohnehin Sekunden. */
    static final int INTERVAL_TICKS = 20;

    /** Ein Block ist neunmal so radioaktiv wie ein Barren. */
    static final int BLOCK_FACTOR = 9;

    /** Eine Dosis: so lange, so stark (Verstaerker des IC2-Effekts). */
    public static final class Dose {
        public static final Dose NONE = new Dose(0, 0);

        public final int seconds;
        public final int amplifier;

        Dose(int seconds, int amplifier) {
            this.seconds = seconds;
            this.amplifier = amplifier;
        }

        /** Eine Dosis von aussen - etwa wie IC2 sie fuer seine Sachen angibt: Sekunden und Verstaerker. */
        public static Dose of(int seconds, int amplifier) {
            return seconds <= 0 ? NONE : new Dose(seconds, Math.max(0, amplifier));
        }

        /**
         * Wie stark sie ist, nach der Dauer - die Stufen der Elemente
         * (Element.Radiation): bis 10 s schwach, bis 60 s mittel, bis 150 s
         * stark, darueber extrem. So lassen sich auch die Sachen von IC2
         * einordnen. Davon haengt ab, wie weit etwas strahlt (RadiationNearby).
         */
        public Element.Radiation level() {
            if (seconds <= 0) {
                return Element.Radiation.NONE;
            }
            if (seconds <= Element.Radiation.WEAK.seconds) {
                return Element.Radiation.WEAK;
            }
            if (seconds <= Element.Radiation.MEDIUM.seconds) {
                return Element.Radiation.MEDIUM;
            }
            if (seconds <= Element.Radiation.STRONG.seconds) {
                return Element.Radiation.STRONG;
            }
            return Element.Radiation.EXTREME;
        }

        /** Schaden je Treffer des IC2-Effekts: Verstaerker / 100 + 0,5 (ganzzahlig geteilt). */
        public float damage() {
            return amplifier / 100 + 0.5F;
        }

        public boolean any() {
            return seconds > 0;
        }

        /** Die staerkere von beiden: mehr Schaden, bei gleichem der laengere. */
        public Dose max(Dose other) {
            if (other.damage() != damage()) {
                return other.damage() > damage() ? other : this;
            }
            return other.seconds > seconds ? other : this;
        }
    }

    /**
     * Je Gegenstand (Item und Metadaten): was er an Strahlung hat. Server und
     * Client fragen gleichzeitig (Einzelspieler: zwei Threads).
     */
    private static final Map<Long, Dose> CACHE = new ConcurrentHashMap<Long, Dose>();

    private ElementRadiation() {
    }

    /** Die Dosis eines Elements: als Barren, Staub oder Fluessigkeit - oder als Block. */
    public static Dose dose(Element e, boolean block) {
        if (e == null || !e.radioactive()) {
            return Dose.NONE;
        }
        int amplifier = e.radiation.amplifier;
        if (block) {
            // Neunfacher Schaden: aus d = a / 100 + 0,5 wird 9 * d.
            float damage = BLOCK_FACTOR * (amplifier / 100 + 0.5F);
            amplifier = Math.round((damage - 0.5F) * 100);
        }
        return new Dose(e.radiation.seconds, amplifier);
    }

    /** Was ein Stapel abgibt - egal wie viele es sind, wie bei IC2. */
    public static Dose doseOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return Dose.NONE;
        }
        Dose dose = itemDose(stack);
        // Erst fragen, ob es ueberhaupt ein Behaelter ist - getFluidContained kopiert den Stapel.
        if (!stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return dose;
        }
        FluidStack fluid = FluidUtil.getFluidContained(stack);
        if (fluid != null && fluid.getFluid() != null) {
            dose = dose.max(dose(ElementOreDict.fluid(fluid.getFluid().getName()), false));
        }
        return dose;
    }

    private static Dose itemDose(ItemStack stack) {
        long key = ((long) Item.getIdFromItem(stack.getItem()) << 16) | (stack.getMetadata() & 0xFFFF);
        Dose dose = CACHE.get(key);
        if (dose == null) {
            dose = lookup(stack);
            CACHE.put(key, dose);
        }
        return dose;
    }

    private static Dose lookup(ItemStack stack) {
        Dose dose = Dose.NONE;
        if (stack.getItem() instanceof IElementItem) {
            IElementItem item = (IElementItem) stack.getItem();
            ElementForm form = item.form(stack);
            if (form != ElementForm.ORE) {
                dose = dose(item.element(stack), form == ElementForm.BLOCK);
            }
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            ElementOreDict.Match match = ElementOreDict.parse(OreDictionary.getOreName(id));
            if (match != null && !match.isOre()) {
                dose = dose.max(dose(match.element, match.isStorageBlock()));
            }
        }
        for (ElementCompound.Match match : ElementCompound.of(stack)) {
            if (!match.isOre() && match.compound.radiates != null) {
                dose = dose.max(dose(match.compound.radiates, match.isStorageBlock()));
            }
        }
        return dose;
    }

    /** Die staerkste Dosis im ganzen Inventar, Ruestung und Zweithand eingeschlossen. */
    public static Dose inventoryDose(EntityPlayer player) {
        Dose dose = Dose.NONE;
        for (ItemStack stack : player.inventory.mainInventory) {
            dose = dose.max(doseOf(stack));
        }
        for (ItemStack stack : player.inventory.armorInventory) {
            dose = dose.max(doseOf(stack));
        }
        for (ItemStack stack : player.inventory.offHandInventory) {
            dose = dose.max(doseOf(stack));
        }
        return dose;
    }

    /** Vergisst, was ueber die Gegenstaende bekannt ist - nach dem Laden der Elemente. */
    static void clearCache() {
        CACHE.clear();
        ElementCompound.clearCache();
        net.milchmann77.milifi.util.RadiationBlocks.reset();
        net.milchmann77.milifi.util.RadioactiveElements.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.world.isRemote
                || !Milchmann77ConfigHandler.elementRadiation
                || event.player.ticksExisted % INTERVAL_TICKS != 0
                || event.player.isCreative() || event.player.isSpectator()) {
            return;
        }
        Dose dose = inventoryDose(event.player);
        if (dose.any()) {
            irradiate(event.player, dose);
        }
    }

    /** Bestrahlt - ausser ein Hazmat-Anzug schuetzt. */
    public static boolean irradiate(EntityLivingBase entity, Dose dose) {
        RadiationEffect effect = RadiationEffect.get();
        if (effect.isProtected(entity)) {
            return false;
        }
        effect.apply(entity, dose.seconds * 20, dose.amplifier);
        return true;
    }
}
