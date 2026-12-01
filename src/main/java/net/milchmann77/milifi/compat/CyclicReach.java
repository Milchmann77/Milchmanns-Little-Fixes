package net.milchmann77.milifi.compat;

import java.util.UUID;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Die Verzauberung Reichweite von Cyclic (cyclicmagic:enchantment.reach, auf
 * dem Brustpanzer oder den Elytren): je Stufe reicht man weiter - an Bloecke
 * wie an Wesen.
 *
 * Cyclic selbst kennt keine Stufen: Mit der Verzauberung setzt es die
 * Reichweite fest auf 16 Bloecke, gleich welche Stufe (ohne: 5). Apotheosis
 * laesst sie aber bis Stufe XVIII zu. Darum:
 *
 * - Cyclics eigener Handler (EnchantReach.onEntityUpdate) wird abgemeldet.
 * - Jeden Tick, auf beiden Seiten, ein Modifikator auf die Reichweite
 *   (REACH_DISTANCE): Stufe x Bloecke je Stufe (Config, 1 Block). Fuer Bloecke
 *   reicht das schon - Client und Server fragen dort die Reichweite.
 * - Wer von Cyclic noch die 16 als Grundwert hat (Merker "reachon"), bekommt
 *   einmal die 5 zurueck.
 * - Wesen: Minecraft zeigt sie im Fadenkreuz nur bis 3 Bloecke an (Kreativ 6),
 *   und der Server nimmt Schlaege und Klicks nur bis 6 Bloecke an (3 ohne
 *   Sicht) - fest im Code. Dort schlaegt der ReachTransformer dasselbe drauf
 *   (ReachClient.entityReach, useEntityRangeSq).
 *
 * Kisten und Maschinen gehen trotzdem nur bis 8 Bloecke auf: Die pruefen das
 * jede fuer sich (isUsableByPlayer) und schliessen sonst gleich wieder.
 */
public final class CyclicReach {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final ResourceLocation ID = new ResourceLocation("cyclicmagic", "enchantment.reach");

    /** Der Modifikator von milifi auf REACH_DISTANCE. */
    static final UUID MODIFIER = UUID.fromString("6d696c69-6669-5265-6963-687765697465");

    /** Damit merkt sich Cyclic, dass es die Reichweite verstellt hat. */
    static final String CYCLIC_FLAG = "reachon";
    /** Die Reichweite ohne alles - auf diesen Wert setzt auch Cyclic zurueck. */
    static final double DEFAULT_REACH = 5.0D;

    @Nullable
    private static Enchantment reach;

    private CyclicReach() {
    }

    /** In postInit: Cyclic hat seine Handler in init angemeldet - jetzt den fuer die Reichweite tauschen. */
    public static void init() {
        double perLevel = Milchmann77ConfigHandler.cyclicReachPerLevel;
        Enchantment found = ForgeRegistries.ENCHANTMENTS.getValue(ID);
        if (perLevel <= 0.0D || found == null) {
            return;   // aus, oder ohne Cyclic
        }
        reach = found;
        MinecraftForge.EVENT_BUS.unregister(found);
        MinecraftForge.EVENT_BUS.register(CyclicReach.class);
        LOG.info("Reichweite (Cyclic): je Stufe {} Bloecke weiter, fuer Bloecke und Wesen - statt fest 16.", perLevel);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        Enchantment enchantment = reach;
        if (event.phase != TickEvent.Phase.START || enchantment == null) {
            return;
        }
        EntityPlayer player = event.player;
        IAttributeInstance attr = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
        if (attr == null) {
            return;
        }
        undoCyclic(player, attr);
        ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        int level = chest.isEmpty() ? 0 : EnchantmentHelper.getEnchantmentLevel(enchantment, chest);
        set(attr, level * Milchmann77ConfigHandler.cyclicReachPerLevel);
    }

    /** Die feste 16 von Cyclic einmal zuruecknehmen. */
    static void undoCyclic(EntityPlayer player, IAttributeInstance attr) {
        NBTTagCompound data = player.getEntityData();
        if (data.getBoolean(CYCLIC_FLAG)) {
            attr.setBaseValue(DEFAULT_REACH);
            data.setBoolean(CYCLIC_FLAG, false);
        }
    }

    /** Setzt den Modifikator auf extra Bloecke - 0: weg. */
    static void set(IAttributeInstance attr, double extra) {
        AttributeModifier current = attr.getModifier(MODIFIER);
        if (current != null && extra > 0.0D && current.getAmount() == extra) {
            return;
        }
        if (current != null) {
            attr.removeModifier(MODIFIER);
        }
        if (extra > 0.0D) {
            attr.applyModifier(new AttributeModifier(MODIFIER, "milifi reach enchantment", extra, 0).setSaved(false));
        }
    }

    /** So viele Bloecke gibt die Verzauberung gerade dazu - 0 ohne. */
    public static double extra(@Nullable EntityPlayer player) {
        if (player == null) {
            return 0.0D;
        }
        IAttributeInstance attr = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
        AttributeModifier modifier = attr == null ? null : attr.getModifier(MODIFIER);
        return modifier == null ? 0.0D : Math.max(0.0D, modifier.getAmount());
    }

    /**
     * NetHandlerPlayServer.processUseEntity, statt 36.0 (6 Bloecke mit Sicht) und
     * 9.0 (3 Bloecke ohne): das Quadrat der Entfernung, bis zu der ein Schlag oder
     * Klick auf ein Wesen gilt.
     */
    public static double useEntityRangeSq(double vanillaSq, NetHandlerPlayServer handler) {
        double extra = handler == null ? 0.0D : extra(handler.player);
        if (extra <= 0.0D) {
            return vanillaSq;
        }
        double range = Math.sqrt(vanillaSq) + extra;
        return range * range;
    }
}
