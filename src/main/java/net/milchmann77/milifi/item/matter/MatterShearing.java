package net.milchmann77.milifi.item.matter;

import java.util.ArrayList;
import java.util.List;

import moze_intel.projecte.gameObjs.items.ItemPE;
import moze_intel.projecte.utils.PlayerHelper;
import moze_intel.projecte.utils.WorldHelper;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;

/**
 * Tiere im Umkreis scheren - fuer Schere und Katar, die das beide koennen.
 *
 * Wie bei ProjectE: alles Scherbare im Umkreis, je Tier etwas EMC, doppelte
 * Ausbeute, und mit 1 % Glueck kommt ein Junges dazu. Anders als bei ProjectE:
 *
 *   - Die Reichweite deckelt die Config (MatterCharge.shearRange), 0 heisst
 *     ohne Deckel. Ab einer gewissen Groesse wird nicht mehr Chunk fuer Chunk
 *     nach Tieren gesucht, sondern in der Liste der geladenen Wesen - so haelt
 *     auch die volle Reichweite von Fading den Server nicht auf.
 *   - Das Junge steht neben dem geschorenen Tier. ProjectE setzt es an die
 *     Koordinaten 0, 0, 0.
 *
 * Tiere in ungeladenen Chunks gibt es fuer den Server nicht - die erreicht
 * keine Schere.
 */
final class MatterShearing {

    /** Ab so vielen Chunks im Kasten wird nicht mehr Chunk fuer Chunk gesucht. */
    static final long CHUNK_SEARCH_LIMIT = 4096L;

    private MatterShearing() {
    }

    static void shearAround(ItemStack stack, EntityPlayer player, long emcCost, EnumHand hand, int charge) {
        World world = player.getEntityWorld();
        if (world.isRemote) {
            return;
        }
        int range = MatterCharge.shearRange(charge);
        AxisAlignedBB box = player.getEntityBoundingBox().grow(range, range / 2.0D, range);
        int fortune = EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, stack);
        List<ItemStack> drops = new ArrayList<ItemStack>();
        for (Entity entity : entitiesIn(world, box)) {
            if (!(entity instanceof IShearable) || entity.isDead) {
                continue;
            }
            IShearable target = (IShearable) entity;
            BlockPos at = new BlockPos(entity);
            if (target.isShearable(stack, entity.getEntityWorld(), at)
                    && ItemPE.consumeFuel(player, stack, emcCost, true)) {
                List<ItemStack> wool = target.onSheared(stack, entity.getEntityWorld(), at, fortune);
                for (ItemStack piece : wool) {
                    piece.grow(piece.getCount());
                }
                drops.addAll(wool);
            }
            if (Math.random() < 0.01D) {
                spawnYoung(world, entity);
            }
        }
        WorldHelper.createLootDrop(drops, world, player.posX, player.posY, player.posZ);
        PlayerHelper.swingItem(player, hand);
    }

    /**
     * Die Wesen im Kasten. Ueberspannt er nur einige tausend Chunks, fragt die
     * Welt wie bei ProjectE Chunk fuer Chunk; sonst geht es schneller ueber die
     * Liste der geladenen Wesen.
     */
    static List<Entity> entitiesIn(World world, AxisAlignedBB box) {
        if (chunksIn(box) <= CHUNK_SEARCH_LIMIT) {
            return world.getEntitiesWithinAABB(Entity.class, box);
        }
        List<Entity> found = new ArrayList<Entity>();
        for (Entity entity : new ArrayList<Entity>(world.loadedEntityList)) {
            if (entity.getEntityBoundingBox().intersects(box)) {
                found.add(entity);
            }
        }
        return found;
    }

    /** Wie viele Chunk-Spalten der Kasten beruehrt. */
    static long chunksIn(AxisAlignedBB box) {
        long chunksX = ((long) Math.floor(box.maxX) >> 4) - ((long) Math.floor(box.minX) >> 4) + 1;
        long chunksZ = ((long) Math.floor(box.maxZ) >> 4) - ((long) Math.floor(box.minZ) >> 4) + 1;
        return chunksX * chunksZ;
    }

    /** Ein Junges derselben Art neben dem Tier - bei Schafen in zufaelliger Farbe, wie bei ProjectE. */
    private static void spawnYoung(World world, Entity parent) {
        ResourceLocation type = EntityList.getKey(parent);
        Entity young = type == null ? null : EntityList.createEntityByIDFromName(type, world);
        if (young == null) {
            return;
        }
        young.setLocationAndAngles(parent.posX, parent.posY, parent.posZ, world.rand.nextFloat() * 360.0F, 0.0F);
        if (young instanceof EntityLiving) {
            ((EntityLiving) young).onInitialSpawn(world.getDifficultyForLocation(new BlockPos(parent)), null);
        }
        if (young instanceof EntitySheep) {
            ((EntitySheep) young).setFleeceColor(EnumDyeColor.values()[world.rand.nextInt(16)]);
        }
        if (young instanceof EntityAgeable) {
            ((EntityAgeable) young).setGrowingAge(-24000);
        }
        world.spawnEntity(young);
    }
}
