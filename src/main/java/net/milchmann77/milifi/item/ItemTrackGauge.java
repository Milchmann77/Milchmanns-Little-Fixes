package net.milchmann77.milifi.item;

import java.util.List;
import java.util.Random;

import javax.annotation.Nullable;

import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.client.GaugeNumbers;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Gleisbogenmessgeraet fuer Immersive Railroading: In der Hand misst es das Gleis, auf das
 * man schaut, und zeigt den kleinsten Radius des Gleisbogens und eine empfohlene
 * Hoechstgeschwindigkeit (client/TrackGaugeHud, Geometrie in compat/ir/TrackGeometry, Rechnung
 * in util/CurveRadius).
 *
 * Empfohlen ist v = Wurzel(a * r) mit der Querbeschleunigung a aus der Konfiguration
 * (trackGaugeLateralAcceleration, 0,85 m/s^2 wie bei Bahnen ohne Ueberhoehung erlaubt) - Gleise
 * von Immersive Railroading liegen immer waagerecht, die ganze Fliehkraft wirkt seitlich.
 *
 * Solange es aktiv ist, faerbt es ausserdem alle Gleise ringsum nach der erlaubten Geschwindigkeit
 * (client/TrackSpeedOverlay, gerechnet in compat/ir/TrackSpeedMap und util/SpeedRuns).
 *
 * Mit Baubles laesst es sich auch als Bauble tragen, in jedem Platz (TRINKET): Dann misst es
 * genauso wie in der Hand (isActive). Ohne Baubles nimmt FML die Schnittstelle wieder heraus
 * (@Optional.Interface).
 *
 * Kilometrierung (seit 17.12.2026): Rechtsklick auf ein Gleis setzt dort den Nullpunkt (auf die Gleismitte,
 * compat/ir/TrackChainage.snap), Schleichen und Rechtsklick beendet sie. Gemerkt im Item (KM: Dimension, Punkt,
 * Nummer) - der Server schreibt, der Client zeigt (client/TrackChainageOverlay). Jedes Messgeraet hat seine eigene.
 *
 * Das Item selbst kennt Immersive Railroading nicht; es gibt es nur, wenn die Mod da ist
 * (MilifiItems.hasTrackGauge).
 */
@Optional.Interface(iface = "baubles.api.IBauble", modid = "baubles")
public class ItemTrackGauge extends Item implements IBauble {

    /** NBT der Kilometrierung. */
    static final String KM = "milifiKm";
    /** So lange (Ticks) nach Start oder Ende nichts Neues - gehaltene Maustaste wiederholt den Klick alle 4 Ticks. */
    static final int COOLDOWN = 10;
    private static final Random RANDOM = new Random();

    /** Der Nullpunkt einer Kilometrierung. */
    public static final class Origin {
        public final int dim;
        public final double x, y, z;
        /** Neu bei jedem Start - an ihr haengt, was der Client sich dazu merkt. */
        public final long id;

        Origin(int dim, double x, double y, double z, long id) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.id = id;
        }
    }

    public ItemTrackGauge() {
        setMaxStackSize(1);
        setMaxDamage(0);
        setCreativeTab(CreativeTabs.TOOLS);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.use", Milchmann77ConfigHandler.trackGaugeRange));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.math"));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.speed",
                GaugeNumbers.decimal(Milchmann77ConfigHandler.trackGaugeLateralAcceleration, 2)));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.drafts"));
        if (Milchmann77ConfigHandler.irGradeInfo) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.train"));
        }
        if (Milchmann77ConfigHandler.trackGaugeOverlay) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.overlay"));
        }
        if (Loader.isModLoaded("baubles")) {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.bauble"));
        }
        tooltip.add(TextFormatting.GRAY + I18n.format("item.track_gauge.tooltip.chainage"));
        Origin o = origin(stack);
        if (o != null) {
            tooltip.add(TextFormatting.AQUA + I18n.format("item.track_gauge.tooltip.chainage_on",
                    Long.toString((long) Math.floor(o.x)), Long.toString((long) Math.floor(o.y)),
                    Long.toString((long) Math.floor(o.z))));
        }
    }

    // ------------------------------------------------------------------ Kilometrierung

    /**
     * Rechtsklick auf einen Block, bevor der Block selbst drankommt: auf einem Gleis (oder bis 3 Bloecke daneben) die
     * Kilometrierung beginnen; mit Schleichen beenden. Sonst geht der Klick an den Block (PASS).
     */
    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX,
            float hitY, float hitZ, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (player.isSneaking()) {
            return stop(player, world, stack) ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
        }
        double[] at = net.milchmann77.milifi.compat.ir.TrackChainage.snap(cam72cam.mod.world.World.get(world),
                pos.getX() + hitX, pos.getY() + hitY, pos.getZ() + hitZ);
        if (at == null) {
            return EnumActionResult.PASS;
        }
        if (player.getCooldownTracker().hasCooldown(this)) {
            return EnumActionResult.SUCCESS;
        }
        player.getCooldownTracker().setCooldown(this, COOLDOWN);
        if (!world.isRemote) {
            NBTTagCompound km = new NBTTagCompound();
            km.setInteger("Dim", world.provider.getDimension());
            km.setDouble("X", at[0]);
            km.setDouble("Y", at[1]);
            km.setDouble("Z", at[2]);
            km.setLong("Id", RANDOM.nextLong());
            NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            tag.setTag(KM, km);
            stack.setTagCompound(tag);
            player.sendStatusMessage(new TextComponentTranslation("milifi.chainage.start"), true);
        }
        return EnumActionResult.SUCCESS;
    }

    /** Schleichen und Rechtsklick in die Luft: Kilometrierung beenden. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (player.isSneaking() && stop(player, world, stack)) {
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }
        return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
    }

    /** Beendet die Kilometrierung dieses Messgeraets; false, wenn es keine hatte. */
    private static boolean stop(EntityPlayer player, World world, ItemStack stack) {
        if (origin(stack) == null) {
            return false;
        }
        if (player.getCooldownTracker().hasCooldown(stack.getItem())) {
            return true;
        }
        player.getCooldownTracker().setCooldown(stack.getItem(), COOLDOWN);
        if (!world.isRemote) {
            stack.getTagCompound().removeTag(KM);
            if (stack.getTagCompound().hasNoTags()) {
                stack.setTagCompound(null);
            }
            player.sendStatusMessage(new TextComponentTranslation("milifi.chainage.stop"), true);
        }
        return true;
    }

    /** Die Kilometrierung dieses Messgeraets, oder null. */
    @Nullable
    public static Origin origin(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemTrackGauge) || !stack.hasTagCompound()
                || !stack.getTagCompound().hasKey(KM, 10)) {
            return null;
        }
        NBTTagCompound km = stack.getTagCompound().getCompoundTag(KM);
        return new Origin(km.getInteger("Dim"), km.getDouble("X"), km.getDouble("Y"), km.getDouble("Z"),
                km.getLong("Id"));
    }

    /** Die Kilometrierung, die er gerade zeigt: Haupthand, andere Hand, dann als Bauble getragen; oder null. */
    @Nullable
    public static Origin origin(EntityPlayer player) {
        Origin o = origin(player.getHeldItemMainhand());
        if (o == null) {
            o = origin(player.getHeldItemOffhand());
        }
        if (o == null && Loader.isModLoaded("baubles")) {
            o = origin(WornBauble.find(player, ItemTrackGauge.class));
        }
        return o;
    }

    /** Als Bauble in jedem Platz. */
    @Override
    @Optional.Method(modid = "baubles")
    public BaubleType getBaubleType(ItemStack stack) {
        return BaubleType.TRINKET;
    }

    /** Misst es fuer ihn - in einer der beiden Haende oder als Bauble getragen? */
    public static boolean isActive(EntityPlayer player) {
        return isHeld(player) || Loader.isModLoaded("baubles") && WornBauble.worn(player, ItemTrackGauge.class);
    }

    /** Haelt er es in einer der beiden Haende? */
    public static boolean isHeld(EntityPlayer player) {
        return held(player.getHeldItemMainhand()) || held(player.getHeldItemOffhand());
    }

    private static boolean held(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemTrackGauge;
    }
}
