package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milifi;
import net.milchmann77.milifi.util.SanityBridge;
import net.milchmann77.milifi.util.SanityCourseHandler;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

/**
 * Klarheitskapsel - hebt die Sanity einer fremden Sanity-Mod schrittweise an.
 *
 * Bewusst KEIN ItemFood: das Item wird per Rechtsklick eingenommen, ohne
 * Esseanimation, ohne Hungerbalken und ohne dass ein voller Hungerbalken die
 * Einnahme blockiert.
 *
 * Die Wirkung selbst liegt im SanityCourseHandler, damit sie auch nach dem
 * Ausloggen oder einem Tod weiterlaeuft.
 */
public class ItemClarityCapsule extends Item {

    public ItemClarityCapsule() {
        setCreativeTab(CreativeTabs.BREWING);
        setMaxStackSize(16);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.UNCOMMON;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);

        if (world.isRemote) {
            // Der Client weiss nicht, ob die Einnahme klappt - er meldet Erfolg
            // und laesst den Server die Wahrheit nachliefern.
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }

        // Ohne Sanity-Mod waere die Kapsel verschwendet: nicht verbrauchen.
        if (SanityBridge.get(player) == null) {
            player.sendStatusMessage(new TextComponentTranslation("item.clarity_capsule.nosanity"), true);
            return new ActionResult<ItemStack>(EnumActionResult.FAIL, stack);
        }

        int points = Math.max(1, Milchmann77ConfigHandler.sanityPillTotal);
        int pending = SanityCourseHandler.startOrExtend(player, points);

        if (!player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }

        world.playSound(null, player.posX, player.posY, player.posZ,
                SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.5F, 1.6F);

        player.sendStatusMessage(new TextComponentTranslation(
                "item.clarity_capsule.taken", Integer.valueOf(pending)), true);

        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public void addInformation(ItemStack stack, World world, List<String> list, ITooltipFlag flag) {
        String key = getUnlocalizedName();
        list.add("\u00a7b\u00a7o" + Milifi.localize(key + ".tooltip.line1"));

        int total = Math.max(1, Milchmann77ConfigHandler.sanityPillTotal);
        int step = Math.max(1, Milchmann77ConfigHandler.sanityPillStep);
        int interval = Math.max(1, Milchmann77ConfigHandler.sanityPillInterval);

        // String.format nimmt die Sprachumgebung des Spielers - im Deutschen
        // steht damit ein Komma statt eines Punkts.
        String seconds = String.format("%.1f", Float.valueOf(interval / 20.0F));

        list.add("\u00a78\u00a7o+" + step + " " + Milifi.localize(key + ".tooltip.sanity")
                + " / " + seconds + " s  \u2013  "
                + Milifi.localize(key + ".tooltip.total") + " +" + total);
    }
}
