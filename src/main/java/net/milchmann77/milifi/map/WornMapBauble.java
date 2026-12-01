package net.milchmann77.milifi.map;

import baubles.api.BaubleType;
import baubles.api.BaublesApi;
import baubles.api.IBauble;
import baubles.api.cap.BaublesCapabilities;
import baubles.api.cap.IBaublesItemHandler;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * Gefuellte Karten lassen sich als Bauble tragen, in jedem Platz (TRINKET).
 *
 * Die Karte von Minecraft kennt Baubles nicht - sie bekommt die Faehigkeit
 * dazu als Capability angehaengt, so wie Baubles es selbst fuer seine Items
 * tut. Getragen erkundet sie weiter (WornMaps) und ist klein im Bild zu sehen
 * (client/WornMapHud).
 *
 * Nur registrieren, wenn Baubles geladen ist: Diese Klasse braucht dessen Klassen.
 */
public final class WornMapBauble implements ICapabilityProvider, IBauble {

    private static final ResourceLocation KEY = new ResourceLocation("milifi", "worn_map");

    private WornMapBauble() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<ItemStack> event) {
        // Kommt fuer jeden neuen Stapel jedes Items - also kurz halten.
        if (!(event.getObject().getItem() instanceof ItemMap) || BaublesCapabilities.CAPABILITY_ITEM_BAUBLE == null) {
            return;
        }
        for (ICapabilityProvider provider : event.getCapabilities().values()) {
            if (provider.hasCapability(BaublesCapabilities.CAPABILITY_ITEM_BAUBLE, null)) {
                return;
            }
        }
        event.addCapability(KEY, new WornMapBauble());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        EntityPlayer player = event.player;
        IBaublesItemHandler baubles = handler(player);
        if (baubles == null) {
            return;
        }
        for (int i = 0; i < baubles.getSlots(); i++) {
            ItemStack stack = baubles.getStackInSlot(i);
            if (stack.getItem() instanceof ItemMap) {
                WornMaps.removed(stack, player);
            }
        }
    }

    /** Die erste getragene Karte, sonst ein leerer Stapel. */
    public static ItemStack findWorn(EntityPlayer player) {
        IBaublesItemHandler baubles = handler(player);
        if (baubles != null) {
            for (int i = 0; i < baubles.getSlots(); i++) {
                ItemStack stack = baubles.getStackInSlot(i);
                if (!stack.isEmpty() && stack.getItem() instanceof ItemMap) {
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static IBaublesItemHandler handler(EntityPlayer player) {
        try {
            return BaublesApi.getBaublesHandler(player);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Capability
    // ------------------------------------------------------------------

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == BaublesCapabilities.CAPABILITY_ITEM_BAUBLE;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        return capability == BaublesCapabilities.CAPABILITY_ITEM_BAUBLE
                ? BaublesCapabilities.CAPABILITY_ITEM_BAUBLE.<T>cast(this) : null;
    }

    // ------------------------------------------------------------------
    // Bauble
    // ------------------------------------------------------------------

    @Override
    public BaubleType getBaubleType(ItemStack stack) {
        return BaubleType.TRINKET;
    }

    @Override
    public boolean canEquip(ItemStack stack, EntityLivingBase wearer) {
        return Milchmann77ConfigHandler.wornMapBauble;
    }

    @Override
    public void onWornTick(ItemStack stack, EntityLivingBase wearer) {
        if (wearer instanceof EntityPlayerMP && !wearer.world.isRemote) {
            WornMaps.tick(stack, (EntityPlayerMP) wearer);
        }
    }

    @Override
    public void onUnequipped(ItemStack stack, EntityLivingBase wearer) {
        if (wearer instanceof EntityPlayer) {
            WornMaps.removed(stack, (EntityPlayer) wearer);
        }
    }
}
