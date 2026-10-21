package net.milchmann77.milifi.item.matter;

import java.util.List;

import javax.annotation.Nullable;

import com.google.common.collect.Multimap;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import moze_intel.projecte.gameObjs.items.tools.RedKatar;

/**
 * Katar einer Materiestufe - der rote Katar von ProjectE mit mehr Ladungen.
 *
 * Der rote Katar hat keinen Konstruktor, dem man die Ladungen mitgeben
 * koennte; deshalb kommt die Zahl hier aus getNumCharges.
 */
public class ItemMatterKatar extends RedKatar implements IMatterTool {

    private static final MatterToolType TYPE = MatterToolType.KATAR;

    private final MatterTier tier;

    public ItemMatterKatar(MatterTier tier) {
        super();
        this.tier = tier;
        MatterToolFactory.setup(this, tier, TYPE);
    }

    @Override
    public MatterTier getTier() {
        return this.tier;
    }

    @Override
    public MatterToolType getToolType() {
        return TYPE;
    }

    @Override
    public String getUnlocalizedName() {
        return MatterToolFactory.translationKey(this.tier, TYPE);
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        return getUnlocalizedName();
    }

    // ------------------------------------------------------------------
    // Ladung
    // ------------------------------------------------------------------

    @Override
    public int getNumCharges(ItemStack stack) {
        return MatterCharge.cap(TYPE.charges(this.tier));
    }

    @Override
    public int getCharge(ItemStack stack) {
        return MatterCharge.clamp(super.getCharge(stack), getNumCharges(stack));
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return MatterCharge.durability(getCharge(stack), getNumCharges(stack));
    }

    // ------------------------------------------------------------------
    // Tempo und Schaden
    // ------------------------------------------------------------------

    @Override
    public float getDestroySpeed(ItemStack stack, IBlockState state) {
        return MatterToolFactory.speed(this.tier, state, super.getDestroySpeed(stack, state), false);
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack stack) {
        return MatterToolFactory.withDamage(super.getAttributeModifiers(slot, stack), slot,
                ATTACK_DAMAGE_MODIFIER, TYPE.damage(this.tier) + getCharge(stack));
    }

    /**
     * Tiere scheren wie ProjectE, aber mit gedeckelter Reichweite - ProjectE
     * verdoppelt sie je Ladung, siehe MatterCharge.SHEAR_CHARGE_LIMIT.
     */
    @Override
    protected void shearEntityAOE(final ItemStack stack, final net.minecraft.entity.player.EntityPlayer player,
                                  final long emcCost, final net.minecraft.util.EnumHand hand) {
        MatterCharge.withLimit(MatterCharge.SHEAR_CHARGE_LIMIT, new Runnable() {
            @Override
            public void run() {
                shearAround(stack, player, emcCost, hand);
            }
        });
    }

    private void shearAround(ItemStack stack, net.minecraft.entity.player.EntityPlayer player,
                             long emcCost, net.minecraft.util.EnumHand hand) {
        super.shearEntityAOE(stack, player, emcCost, hand);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        MatterTooltip.add(getNumCharges(stack), tooltip);
    }
}
