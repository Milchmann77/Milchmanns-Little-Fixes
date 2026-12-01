package net.milchmann77.milifi.item;

import java.util.List;

import javax.annotation.Nullable;

import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Geigerzaehler: zeigt wie ein Kompass zum naechsten radioaktiven Erz und
 * knackt, je naeher es ist, desto lauter und schneller.
 *
 * Das Item selbst tut nichts - Suche, Nadel und Geraeusch laufen auf dem Client,
 * solange man es in der Hand haelt (client/GeigerClient). Welche Erze zaehlen,
 * steht in util/RadioactiveOres.
 *
 * Dazu findet er strahlende Gegenstaende (util/RadioactiveItems): am Boden und
 * in Bloecken wie Kisten, Maschinen und Reaktoren. Sie funkeln gruen wie
 * Redstone-Erz, und er knackt auch bei ihnen. Was in den Bloecken liegt, weiss
 * nur der Server - er schaut fuer jeden nach, der einen Geigerzaehler haelt
 * (util/GeigerTracker).
 *
 * Mit Baubles laesst er sich auch als Bauble tragen, in jedem Platz
 * (TRINKET): Dann knackt er und laesst Strahlendes funkeln wie in der Hand,
 * nur die Nadel sieht man nicht (isActive). Ohne Baubles nimmt FML die
 * Schnittstelle wieder heraus (@Optional.Interface).
 */
@Optional.Interface(iface = "baubles.api.IBauble", modid = "baubles")
public class ItemGeigerCounter extends Item implements IBauble {

    public ItemGeigerCounter() {
        setMaxStackSize(1);
        setMaxDamage(0);
        setCreativeTab(CreativeTabs.TOOLS);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("item.geiger_counter.tooltip.use",
                Math.max(4, Milchmann77ConfigHandler.geigerRange)));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.geiger_counter.tooltip.sound"));
        if (Milchmann77ConfigHandler.geigerItems) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.geiger_counter.tooltip.items"));
        }
        if (Milchmann77ConfigHandler.geigerOreSparks) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.geiger_counter.tooltip.ores"));
        }
        if (Loader.isModLoaded("baubles")) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.geiger_counter.tooltip.bauble"));
        }
    }

    /** Als Bauble in jedem Platz. */
    @Override
    @Optional.Method(modid = "baubles")
    public BaubleType getBaubleType(ItemStack stack) {
        return BaubleType.TRINKET;
    }

    /**
     * Arbeitet der Geigerzaehler fuer ihn - in der Hand oder als Bauble
     * getragen? Dann sucht, knackt und funkelt er (GeigerClient, GeigerTracker).
     */
    public static boolean isActive(Entity entity) {
        if (isHeld(entity)) {
            return true;
        }
        return entity instanceof EntityPlayer && Loader.isModLoaded("baubles")
                && GeigerBauble.worn((EntityPlayer) entity);
    }

    /** Haelt er einen Geigerzaehler, in der einen oder anderen Hand? Nur dann zeigt die Nadel. */
    public static boolean isHeld(Entity entity) {
        if (!(entity instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        return living.getHeldItemMainhand().getItem() instanceof ItemGeigerCounter
                || living.getHeldItemOffhand().getItem() instanceof ItemGeigerCounter;
    }
}
