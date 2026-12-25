package net.milchmann77.milifi.item;

import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.client.WaystoneCompassClient;
import net.milchmann77.milifi.compat.waystones.WaystoneTargets;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Waystone-Kompass (deutsch: Wegstein-Kompass): Die Nadel zeigt immer zum allernaechsten
 * Waystone - auch zu Staedten, deren Waystone noch gar nicht erzeugt ist
 * (compat/waystones/WaystoneTargets). Gebaut wie ein Kompass, mit einem Waystone statt Redstone
 * in der Mitte (recipes/waystone_compass.json).
 *
 * Der Server schreibt das Ziel ins NBT (WaystoneTargets.update), der Client dreht danach die
 * Nadel (client/WaystoneCompassClient.NEEDLE, 32 Stufen) und zeigt Name und Entfernung unter
 * dem Fadenkreuz und im Tooltip.
 *
 * Schleichen + Rechtsklick schaltet den Modus um (Alessandros Wunsch vom 17.12.2026): naechster
 * Wegstein - oder naechster, den man noch nicht aktiviert hat (WaystoneTargets.NOT_ACTIVATED). Der
 * Modus steht im NBT des Kompasses; die Meldung kommt in die Aktionsleiste.
 *
 * Das Item kennt Waystones nicht; es gibt es nur, wenn die Mod da ist (MilifiItems.hasWaystoneCompass).
 */
public class ItemWaystoneCompass extends Item {

    /** Nach dem Umschalten so viele Ticks Pause - haelt man die Taste, schaltet er nicht dauernd hin und her. */
    static final int SWITCH_COOLDOWN = 10;

    public ItemWaystoneCompass() {
        setMaxStackSize(1);
        setMaxDamage(0);
        setCreativeTab(CreativeTabs.TOOLS);
    }

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (!world.isRemote && entity instanceof EntityPlayerMP) {
            WaystoneTargets.update(stack, (EntityPlayerMP) entity);
        }
    }

    /** Schleichen + Rechtsklick: Modus wechseln. Ohne Schleichen tut der Kompass nichts. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!player.isSneaking()) {
            return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
        }
        player.getCooldownTracker().setCooldown(this, SWITCH_COOLDOWN);
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            byte mode = WaystoneTargets.toggle(stack, (EntityPlayerMP) player);
            player.sendStatusMessage(new TextComponentTranslation("item.waystone_compass.switched",
                    new TextComponentTranslation(modeKey(mode))), true);
            world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.BLOCK_LEVER_CLICK,
                    SoundCategory.PLAYERS, 0.3F, mode == WaystoneTargets.NOT_ACTIVATED ? 0.6F : 0.5F);
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    /** Sprachschluessel des Modus. */
    public static String modeKey(byte mode) {
        return mode == WaystoneTargets.NOT_ACTIVATED ? "item.waystone_compass.mode.not_activated"
                : "item.waystone_compass.mode.nearest";
    }

    /** Ein neues Ziel im NBT soll den Kompass in der Hand nicht jedes Mal neu heben. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        WaystoneCompassClient.tooltip(stack, tooltip);
    }
}
