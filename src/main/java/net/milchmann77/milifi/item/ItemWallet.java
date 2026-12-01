package net.milchmann77.milifi.item;

import java.util.List;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.client.WalletText;
import net.milchmann77.milifi.init.MilifiGuis;
import net.milchmann77.milifi.wallet.WalletData;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Geldboerse: Rechtsklick oeffnet sie. Darin liegen nur Muenzen, jede auf
 * ihrem Platz und in beliebiger Zahl (wallet/ContainerWallet).
 *
 * Wer sie als Erster oeffnet, dem gehoert sie; sein Name steht im Tooltip.
 * Andere duerfen hineinschauen, aber nichts herausnehmen oder hineinlegen.
 * Hebt jemand eine fremde Geldboerse auf, erfahren es beide (wallet/WalletEvents).
 *
 * Registriert wird sie nur mit Thermal Foundation - von dort kommen 19 der 20
 * Muenzen.
 */
public class ItemWallet extends Item {

    public ItemWallet() {
        setCreativeTab(CreativeTabs.MISC);
        setMaxStackSize(1);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!world.isRemote) {
            WalletData.open(stack, player.getUniqueID(), player.getName());
            world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER,
                    SoundCategory.PLAYERS, 0.6F, 1.3F);
            player.openGui(Milchmann77Constants.MODID, MilifiGuis.WALLET, world, hand == EnumHand.OFF_HAND ? 1 : 0, 0, 0);
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    /** Aendert sich nur der Inhalt, soll die Hand nicht jedes Mal neu ausholen. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World world, List<String> list, ITooltipFlag flag) {
        String owner = WalletData.ownerName(stack);
        if (owner.isEmpty()) {
            list.add("\u00a77\u00a7o" + I18n.format("item.wallet.tooltip.noowner"));
        } else {
            list.add("\u00a77" + I18n.format("item.wallet.tooltip.owner", owner));
        }
        list.add("\u00a77" + I18n.format("item.wallet.tooltip.total",
                WalletText.amount(WalletData.total(WalletData.coins(stack)))));
    }
}
