package net.milchmann77.milifi.item;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Wasserstab: macht aus fliessendem Wasser Wasserquellen.
 *
 * Rechtsklick auf Wasser verwandelt das fliessende Wasser, das mit der
 * getroffenen Stelle zusammenhaengt, in Quellbloecke - jeder kostet einen Eimer
 * aus dem Vorrat. Wie weit das reicht, steht in der Config. Gespeichert werden
 * bis zu 1000 Eimer; abnutzen tut sich der Stab nie.
 *
 * Nachgefuellt wird er aus einem Reservoir von Thermal Expansion, das man bei
 * sich traegt. Ist ausserdem ein Amulett der Gezeiten (ProjectE) im Inventar,
 * ist er immer voll. Wie viele Eimer drin sind, steht ueber der Hotbar in
 * Wasserblau (client/WaterWandHud).
 */
public class ItemWaterWand extends Item {

    /** 1000 Eimer. */
    public static final long CAPACITY_MB = 1000L * 1000L;

    /** Ein Quellblock kostet einen Eimer. */
    public static final int MB_PER_SOURCE = 1000;

    /** Unter diesem Namen steht der Vorrat im Gegenstand, in mB. */
    public static final String WATER_TAG = "WaterMb";

    /** So oft wird aus Reservoiren nachgetankt. */
    static final int REFILL_TICKS = 10;

    /** So viel nimmt er je Mal hoechstens aus den Reservoiren. */
    static final int REFILL_PER_STEP = 64000;

    static final ResourceLocation EVERTIDE = new ResourceLocation("projecte", "item.pe_evertide_amulet");
    static final ResourceLocation RESERVOIR = new ResourceLocation("thermalexpansion", "reservoir");

    public ItemWaterWand() {
        setMaxStackSize(1);
        setMaxDamage(0);
        setCreativeTab(CreativeTabs.TOOLS);
    }

    // ------------------------------------------------------------------
    // Vorrat
    // ------------------------------------------------------------------

    public static long water(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? 0L : Math.max(0L, Math.min(CAPACITY_MB, tag.getLong(WATER_TAG)));
    }

    public static void setWater(ItemStack stack, long mb) {
        long value = Math.max(0L, Math.min(CAPACITY_MB, mb));
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
        }
        if (stack.getTagCompound().getLong(WATER_TAG) != value) {
            stack.getTagCompound().setLong(WATER_TAG, value);
        }
    }

    /** Ein Amulett der Gezeiten im Inventar? Dann ist der Stab immer voll. */
    public static boolean hasEvertide(EntityPlayer player) {
        for (ItemStack stack : player.inventory.mainInventory) {
            if (isEvertide(stack)) {
                return true;
            }
        }
        for (ItemStack stack : player.inventory.offHandInventory) {
            if (isEvertide(stack)) {
                return true;
            }
        }
        return false;
    }

    static boolean isEvertide(ItemStack stack) {
        return !stack.isEmpty() && EVERTIDE.equals(stack.getItem().getRegistryName());
    }

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isRemote || !(entity instanceof EntityPlayer) || world.getTotalWorldTime() % REFILL_TICKS != 0) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (hasEvertide(player)) {
            setWater(stack, CAPACITY_MB);
            return;
        }
        long room = CAPACITY_MB - water(stack);
        if (room <= 0) {
            return;
        }
        // Aus den Reservoiren von Thermal Expansion nachtanken.
        for (int i = 0; i < player.inventory.getSizeInventory() && room > 0; i++) {
            ItemStack other = player.inventory.getStackInSlot(i);
            if (other.isEmpty() || !RESERVOIR.equals(other.getItem().getRegistryName())) {
                continue;
            }
            IFluidHandlerItem handler = FluidUtil.getFluidHandler(other);
            if (handler == null) {
                continue;
            }
            int want = (int) Math.min(room, REFILL_PER_STEP);
            FluidStack drained = handler.drain(new FluidStack(FluidRegistry.WATER, want), true);
            if (drained != null && drained.amount > 0) {
                room -= drained.amount;
                setWater(stack, water(stack) + drained.amount);
                player.inventory.setInventorySlotContents(i, handler.getContainer());
            }
        }
    }

    // ------------------------------------------------------------------
    // Fliessendes Wasser zu Quellen
    // ------------------------------------------------------------------

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        BlockPos start = target(world, player);
        if (start == null) {
            return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
        }
        if (world.isRemote) {
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }
        boolean endless = hasEvertide(player) || player.capabilities.isCreativeMode;
        long budget = endless ? Long.MAX_VALUE : water(stack) / MB_PER_SOURCE;
        if (budget <= 0) {
            player.sendStatusMessage(new TextComponentTranslation("item.water_wand.empty"), true);
            return new ActionResult<ItemStack>(EnumActionResult.FAIL, stack);
        }
        int made = fill(world, player, start, (int) Math.min(budget, Integer.MAX_VALUE));
        if (made > 0) {
            if (!endless) {
                setWater(stack, water(stack) - (long) made * MB_PER_SOURCE);
            }
            world.playSound(null, start, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
        player.sendStatusMessage(new TextComponentTranslation("item.water_wand.done", made), true);
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    /**
     * Welches Wasser der Spieler meint. Minecraft trifft beim Zielen nur
     * Quellbloecke, fliessendes Wasser durchschaut es - dann zaehlt das Wasser
     * vor der Flaeche, die getroffen wurde.
     */
    @Nullable
    private BlockPos target(World world, EntityPlayer player) {
        RayTraceResult hit = rayTrace(world, player, true);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        if (isWater(world.getBlockState(pos))) {
            return pos;
        }
        BlockPos front = pos.offset(hit.sideHit);
        return isWater(world.getBlockState(front)) ? front : null;
    }

    /**
     * Macht das zusammenhaengende fliessende Wasser ab start zu Quellen -
     * hoechstens budget Stueck, im Umkreis aus der Config, und nur, wo der
     * Spieler etwas veraendern darf (Spawnschutz, Abenteuermodus, Schutzmods).
     *
     * @return wie viele Quellen entstanden sind
     */
    static int fill(World world, EntityPlayer player, BlockPos start, int budget) {
        int radius = Math.max(1, Milchmann77ConfigHandler.waterWandRadius);
        int limit = Math.max(1, Milchmann77ConfigHandler.waterWandMaxSources);
        Deque<BlockPos> open = new ArrayDeque<BlockPos>();
        Set<BlockPos> seen = new HashSet<BlockPos>();
        open.add(start);
        seen.add(start);
        int made = 0;
        int visited = 0;
        while (!open.isEmpty() && made < budget && made < limit && visited < limit * 8) {
            BlockPos pos = open.poll();
            visited++;
            IBlockState state = world.getBlockState(pos);
            if (!isWater(state)) {
                continue;
            }
            if (state.getValue(BlockLiquid.LEVEL).intValue() != 0 && mayChange(world, player, pos, state)) {
                world.setBlockState(pos, Blocks.WATER.getDefaultState(), 3);
                made++;
            }
            for (EnumFacing side : EnumFacing.values()) {
                BlockPos next = pos.offset(side);
                if (Math.abs(next.getX() - start.getX()) > radius || Math.abs(next.getY() - start.getY()) > radius
                        || Math.abs(next.getZ() - start.getZ()) > radius || !world.isBlockLoaded(next)
                        || !seen.add(next)) {
                    continue;
                }
                if (isWater(world.getBlockState(next))) {
                    open.add(next);
                }
            }
        }
        return made;
    }

    static boolean isWater(IBlockState state) {
        return (state.getBlock() == Blocks.WATER || state.getBlock() == Blocks.FLOWING_WATER)
                && state.getMaterial() == Material.WATER;
    }

    /** Darf der Spieler hier etwas veraendern? Schutzmods hoeren auf das Break-Event. */
    static boolean mayChange(World world, EntityPlayer player, BlockPos pos, IBlockState state) {
        if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, EnumFacing.UP, player.getHeldItemMainhand())) {
            return false;
        }
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(world, pos, state, player);
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    // ------------------------------------------------------------------
    // Anzeige
    // ------------------------------------------------------------------

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.EPIC;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.BLUE + I18n.format("item.water_wand.stored",
                buckets(water(stack)), buckets(CAPACITY_MB)));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.water_wand.tooltip.use"));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.water_wand.tooltip.refill"));
    }

    /** Eimer mit Tausenderpunkt, wie im Deutschen: 1.000. */
    public static String buckets(long mb) {
        return String.format(Locale.GERMANY, "%,d", mb / MB_PER_SOURCE);
    }
}
