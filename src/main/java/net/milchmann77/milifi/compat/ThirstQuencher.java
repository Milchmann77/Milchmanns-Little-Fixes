package net.milchmann77.milifi.compat;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Der Durstloescher (Thirst Quencher) von Tough Expansion - aufgerufen aus
 * dessen Klassen, die core/ThirstQuencherTransformer umschreibt:
 *
 * - Verdopplung: Tough Expansion merkt sich die Wassermenge in einem eigenen
 *   NBT-Wert ("FluidStored"), laesst das Leeren (drain) aber bei Forges
 *   Vorlage FluidHandlerItemStack - und die schreibt in einen anderen Wert.
 *   Leerte ein Tank den Durstloescher, kam das Wasser im Tank an und blieb
 *   trotzdem im Durstloescher. Jetzt nehmen fill und drain beide FluidStored.
 * - Nur gereinigtes Wasser (purified_water von ToughAsNails), solange
 *   "Thirst Quencher: only purified water?" an ist: Tanks, Rohre und ein
 *   Rechtsklick fuellen ihn nur damit, und heraus kommt auch gereinigtes
 *   Wasser. Rechtsklick auf Wasser in der Welt fuellt ihn nicht mehr - nur
 *   ein Block gereinigtes Wasser oder ein Tank damit.
 *
 * Die Kapazitaet (ThirstQuencherWaterCapacity in Tough Expansions Config)
 * reicht der umgeschriebene Code als capacity herein.
 */
public final class ThirstQuencher {

    /** Der NBT-Wert, in dem Tough Expansion die Wassermenge in mB fuehrt. */
    public static final String STORED = "FluidStored";
    /** Forges Wert aus FluidHandlerItemStack - Tough Expansion schrieb ihn bisher mit. */
    private static final String FORGE_FLUID = "Fluid";

    private ThirstQuencher() {
    }

    /** Was im Durstloescher ist - null, wenn leer. */
    @Nullable
    public static FluidStack contents(ItemStack container) {
        int stored = stored(container);
        Fluid fluid = storedFluid();
        return stored <= 0 || fluid == null ? null : new FluidStack(fluid, stored);
    }

    /** Darf das hinein? Gereinigtes Wasser - ohne die Einstellung auch normales. */
    public static boolean accepts(@Nullable FluidStack resource) {
        if (resource == null || resource.getFluid() == null) {
            return false;
        }
        Fluid fluid = resource.getFluid();
        Fluid purified = purified();
        if (purified != null && fluid == purified) {
            return true;
        }
        return !Milchmann77ConfigHandler.thirstQuencherPurifiedOnly && fluid == FluidRegistry.WATER;
    }

    public static int fill(ItemStack container, int capacity, @Nullable FluidStack resource, boolean doFill) {
        if (container.getCount() != 1 || resource == null || resource.amount <= 0 || !accepts(resource)) {
            return 0;
        }
        int stored = stored(container);
        int filled = Math.min(Math.max(0, capacity - stored), resource.amount);
        if (doFill && filled > 0) {
            setStored(container, stored + filled);
        }
        return filled;
    }

    @Nullable
    public static FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
        if (container.getCount() != 1 || maxDrain <= 0) {
            return null;
        }
        FluidStack inside = contents(container);
        if (inside == null) {
            return null;
        }
        int drained = Math.min(inside.amount, maxDrain);
        if (doDrain) {
            setStored(container, inside.amount - drained);
        }
        return new FluidStack(inside, drained);
    }

    @Nullable
    public static FluidStack drainMatching(ItemStack container, @Nullable FluidStack resource, boolean doDrain) {
        if (resource == null || resource.amount <= 0 || !resource.isFluidEqual(contents(container))) {
            return null;
        }
        return drain(container, resource.amount, doDrain);
    }

    /**
     * Rechtsklick ins Leere oder auf einen Block, der selbst nichts damit
     * anfaengt: einen Block gereinigtes Wasser aufnehmen oder aus einem Tank
     * fuellen - beides ueber fill oben, also nur, was hinein darf.
     */
    public static ActionResult<ItemStack> rightClick(Item item, World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (stack.isEmpty() || stack.getItem() != item) {
            return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
        }
        RayTraceResult hit = rayTrace(world, player);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
        }
        BlockPos pos = hit.getBlockPos();
        if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos.offset(hit.sideHit), hit.sideHit, stack)) {
            return new ActionResult<ItemStack>(EnumActionResult.FAIL, stack);
        }
        FluidActionResult picked = FluidUtil.tryPickUpFluid(stack, player, world, pos, hit.sideHit);
        if (picked.isSuccess()) {
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, picked.getResult());
        }
        IFluidHandler tank = FluidUtil.getFluidHandler(world, pos, hit.sideHit);
        if (tank != null) {
            FluidActionResult filled = FluidUtil.tryFillContainer(stack, tank, Integer.MAX_VALUE, player, true);
            if (filled.isSuccess()) {
                return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, filled.getResult());
            }
        }
        return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
    }

    /** Wie Item.rayTrace(world, player, true) - die ist geschuetzt. */
    @Nullable
    private static RayTraceResult rayTrace(World world, EntityPlayer player) {
        float pitch = player.rotationPitch;
        float yaw = player.rotationYaw;
        Vec3d eyes = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        float cosYaw = MathHelper.cos(-yaw * 0.017453292F - (float) Math.PI);
        float sinYaw = MathHelper.sin(-yaw * 0.017453292F - (float) Math.PI);
        float cosPitch = -MathHelper.cos(-pitch * 0.017453292F);
        float sinPitch = MathHelper.sin(-pitch * 0.017453292F);
        double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        Vec3d end = eyes.addVector(sinYaw * cosPitch * reach, sinPitch * reach, cosYaw * cosPitch * reach);
        return world.rayTraceBlocks(eyes, end, true, false, false);
    }

    /** Was im Durstloescher steckt: gereinigtes Wasser, ohne die Einstellung normales. */
    @Nullable
    private static Fluid storedFluid() {
        Fluid purified = purified();
        return Milchmann77ConfigHandler.thirstQuencherPurifiedOnly && purified != null ? purified : FluidRegistry.WATER;
    }

    @Nullable
    private static Fluid purified() {
        return FluidRegistry.getFluid("purified_water");
    }

    static int stored(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? 0 : Math.max(0, tag.getInteger(STORED));
    }

    static void setStored(ItemStack stack, int amount) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setInteger(STORED, Math.max(0, amount));
        tag.removeTag(FORGE_FLUID);
    }
}
