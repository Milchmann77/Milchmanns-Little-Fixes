package net.milchmann77.milifi.init;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AnvilRepairEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * Die Fortschritte, die kein Ausloeser von Minecraft 1.12 erkennt.
 *
 * Vanilla kennt weder "im Amboss repariert" noch "an der Werkbank
 * hergestellt", einen Helm aufsetzen auch nicht, und ins Waschbecken pinkeln
 * schon gar nicht. Diese Kriterien
 * stehen in den JSON-Dateien unter assets/milifi/advancements deshalb als
 * "minecraft:impossible" und werden von hier aus vergeben. Alles andere -
 * etwa das Abnutzen der Schneeschaufel - erledigen die Ausloeser von
 * Minecraft selbst.
 */
public class MilifiAdvancements {

    /** Ins Waschbecken gepinkelt - das Osterei, vergeben im NeedsHandler. */
    public static final ResourceLocation WASCHBECKENPISSER = id("waschbeckenpisser");

    /** Ein Plastik-Werkzeug im Amboss repariert. */
    public static final ResourceLocation PLASTIK = id("plastik");

    /** Eine Schneeschaufel hergestellt (und, ueber Minecraft, bis zum Ende benutzt). */
    public static final ResourceLocation WINTERDIENST = id("winterdienst");

    /** Den Aluminiumhelm von Thermal Foundation aufgesetzt. */
    public static final ResourceLocation ALUHUT = id("aluhut_schwurbler");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Milchmann77Constants.MODID, path);
    }

    /** Vergibt alle noch offenen Kriterien eines Fortschritts. */
    public static void grant(EntityPlayer player, ResourceLocation id) {
        grant(player, id, null);
    }

    /**
     * Vergibt ein Kriterium, oder alle offenen, wenn criterion null ist. Fehlt
     * die Datei oder ist sie kaputt, passiert nichts - dann eben ohne.
     */
    public static void grant(EntityPlayer player, ResourceLocation id, String criterion) {
        if (!(player instanceof EntityPlayerMP) || player.getServer() == null) {
            return;
        }
        Advancement advancement = player.getServer().getAdvancementManager().getAdvancement(id);
        if (advancement == null) {
            return;
        }
        PlayerAdvancements advancements = ((EntityPlayerMP) player).getAdvancements();
        AdvancementProgress progress = advancements.getProgress(advancement);
        if (progress.isDone()) {
            return;
        }
        if (criterion != null) {
            advancements.grantCriterion(advancement, criterion);
            return;
        }
        for (String open : progress.getRemaningCriteria()) {
            advancements.grantCriterion(advancement, open);
        }
    }

    // ------------------------------------------------------------------

    /** Winterdienstmeister, erster Teil: die Schneeschaufel selbst herstellen. */
    @SubscribeEvent
    public void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.player == null || event.player.world.isRemote) {
            return;
        }
        if (!event.crafting.isEmpty() && event.crafting.getItem() == MilifiItems.snowShovel) {
            grant(event.player, WINTERDIENST, "crafted_snow_shovel");
        }
    }

    /**
     * HDPE: ein Plastik-Werkzeug im Amboss repariert. Zaehlt nur, wenn das
     * Ergebnis wirklich weniger abgenutzt ist als das Werkzeug links -
     * Umbenennen allein ist keine Reparatur. HDPE hat kein Reparaturmaterial,
     * es geht also ueber zwei gleiche Werkzeuge.
     */
    @SubscribeEvent
    public void onAnvilRepair(AnvilRepairEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (player == null || player.world.isRemote) {
            return;
        }
        ItemStack left = event.getLeft();
        ItemStack output = event.getOutput();
        if (left.isEmpty() || output.isEmpty() || !isPlastic(output.getItem())
                || left.getItem() != output.getItem()) {
            return;
        }
        if (output.getItemDamage() < left.getItemDamage()) {
            grant(player, PLASTIK, "repaired_plastic_tool");
        }
    }

    /**
     * Aluhut-Schwurbler: den Aluminiumhelm von Thermal Foundation aufgesetzt.
     * Minecraft meldet jeden Wechsel der Ausruestung - auch beim Einloggen mit
     * dem Helm schon auf dem Kopf.
     */
    @SubscribeEvent
    public void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EntityEquipmentSlot.HEAD || !(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        if (isAluminiumHelmet(event.getTo())) {
            grant((EntityPlayer) event.getEntityLiving(), ALUHUT, "aluhut");
        }
    }

    /** thermalfoundation:armor.helmet_aluminum - Thermal schreibt es amerikanisch, gezaehlt wird beides. */
    private static boolean isAluminiumHelmet(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation name = stack.getItem().getRegistryName();
        return name != null && "thermalfoundation".equals(name.getResourceDomain())
                && ("armor.helmet_aluminum".equals(name.getResourcePath())
                || "armor.helmet_aluminium".equals(name.getResourcePath()));
    }

    private static boolean isPlastic(Item item) {
        return item == MilifiItems.plasticSpade || item == MilifiItems.plasticPickaxe
                || item == MilifiItems.plasticAxe || item == MilifiItems.plasticSword
                || item == MilifiItems.plasticHoe;
    }
}
