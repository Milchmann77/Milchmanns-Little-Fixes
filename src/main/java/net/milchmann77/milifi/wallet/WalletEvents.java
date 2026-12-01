package net.milchmann77.milifi.wallet;

import java.util.UUID;

import net.milchmann77.milifi.item.ItemWallet;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatList;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * Wer eine fremde Geldboerse aufhebt: Der Besitzer erfaehrt, wer sie hat, der
 * Finder, wem sie gehoert. Je Finder nur einmal - laesst derselbe sie fallen
 * und hebt sie wieder auf, kommt keine neue Nachricht; erst ein anderer Finder
 * loest wieder eine aus. Hat der Besitzer sie wieder (aufgehoben oder
 * geoeffnet), faengt es von vorn an.
 *
 * Ist der Besitzer gerade nicht online, wartet die Nachricht im Postfach der
 * Welt (WalletMailbox) bis zum naechsten Einloggen.
 *
 * Muenzen: Hat der Spieler eine eigene Geldboerse mit eingeschaltetem
 * Schalter "Muenzen direkt einsammeln" dabei, landen aufgehobene Muenzen
 * gleich darin statt im Inventar (onItemPickup) - mit allem, was Vanilla beim
 * Aufheben sonst tut: Animation und Geraeusch fuer alle, Statistik,
 * ItemPickupEvent. Was er an Muenzen aufhebt oder wirft (Q, aus dem Inventar
 * ziehen, "Auswerfen" der Geldboerse), bekommt sein Client fuer die Anzeige
 * ueber der XP-Leiste (WalletNetwork.sendMoney, client/WalletHud).
 */
public class WalletEvents {

    @SubscribeEvent
    public void onPickup(PlayerEvent.ItemPickupEvent event) {
        EntityPlayer player = event.player;
        ItemStack picked = event.getStack();
        if (player == null || player.world.isRemote) {
            return;
        }
        long value = value(picked);
        if (value > 0L && player instanceof EntityPlayerMP) {
            WalletNetwork.sendMoney((EntityPlayerMP) player, value, true);
        }
        if (!(picked.getItem() instanceof ItemWallet)) {
            return;
        }
        UUID id = WalletData.id(picked);
        if (id == null) {
            return;   // noch nie geoeffnet, gehoert niemandem
        }
        // Der Stapel im Event ist eine Kopie - gemerkt wird am Stapel im Inventar.
        ItemStack wallet = find(player, id);
        if (wallet.isEmpty() || WalletData.pickedUp(wallet.getTagCompound(), player.getUniqueID()) != WalletData.Pickup.FOUND) {
            return;
        }
        UUID owner = WalletData.owner(wallet);
        String ownerName = WalletData.ownerName(wallet);
        player.sendMessage(message("milifi.wallet.found.finder", ownerName));

        MinecraftServer server = player.getServer();
        EntityPlayerMP online = server == null ? null : server.getPlayerList().getPlayerByUUID(owner);
        if (online != null) {
            online.sendMessage(message("milifi.wallet.found.owner", player.getName()));
        } else {
            WalletMailbox.get(player.world).add(owner, player.getName());
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        EntityPlayer player = event.player;
        if (player == null || player.world.isRemote) {
            return;
        }
        for (String finder : WalletMailbox.get(player.world).take(player.getUniqueID())) {
            player.sendMessage(message("milifi.wallet.found.offline", finder));
        }
    }

    /**
     * Muenzen beim Aufheben gleich in die Geldboerse - nur in eine eigene mit
     * eingeschaltetem Schalter. Die Abholsperre hat Vanilla schon geprueft,
     * den Besitzer des Gegenstands prueft es erst danach - hier wie Vanilla.
     * HIGH: vor Rucksaecken und Co., die Muenzen sonst selbst einstecken - wer
     * den Schalter anmacht, will sie in der Geldboerse.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onItemPickup(EntityItemPickupEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        EntityItem entity = event.getItem();
        if (player == null || entity == null || player.world.isRemote || entity.isDead) {
            return;
        }
        ItemStack stack = entity.getItem();
        WalletCoin coin = WalletCoin.of(stack);
        if (coin == null) {
            return;
        }
        String owner = entity.getOwner();
        if (owner != null && entity.lifespan - entity.getAge() > 200 && !owner.equals(player.getName())) {
            return;
        }
        ItemStack wallet = WalletData.ownWallet(player.inventory, player.getUniqueID(), true);
        if (wallet.isEmpty()) {
            return;
        }
        int n = stack.getCount();
        long[] counts = WalletData.coins(wallet);
        if (n <= 0 || !WalletActions.add(counts, coin, n)) {
            return;
        }
        WalletData.setCoins(wallet, counts);
        event.setCanceled(true);
        ItemStack picked = stack.copy();
        player.onItemPickup(entity, n);
        entity.setDead();
        player.addStat(StatList.getObjectsPickedUpStats(stack.getItem()), n);
        FMLCommonHandler.instance().firePlayerItemPickupEvent(player, entity, picked);
    }

    /** Muenzen geworfen (Q, aus dem Fenster gezogen, "Auswerfen"): rot ueber der XP-Leiste. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onToss(ItemTossEvent event) {
        EntityPlayer player = event.getPlayer();
        EntityItem entity = event.getEntityItem();
        if (!(player instanceof EntityPlayerMP) || entity == null || player.world.isRemote) {
            return;
        }
        long value = value(entity.getItem());
        if (value > 0L) {
            WalletNetwork.sendMoney((EntityPlayerMP) player, value, false);
        }
    }

    /** Was ein Stapel Muenzen wert ist, in Cent - 0 fuer alles andere. */
    static long value(ItemStack stack) {
        WalletCoin coin = WalletCoin.of(stack);
        return coin == null ? 0L : WalletPayout.times(stack.getCount(), coin.cents());
    }

    private static ItemStack find(EntityPlayer player, UUID id) {
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            if (stack.getItem() instanceof ItemWallet && id.equals(WalletData.id(stack))) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static TextComponentTranslation message(String key, String name) {
        TextComponentTranslation text = new TextComponentTranslation(key, name);
        text.getStyle().setColor(TextFormatting.YELLOW);
        return text;
    }
}
