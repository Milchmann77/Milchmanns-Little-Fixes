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
import moze_intel.projecte.utils.PlayerHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHand;
import moze_intel.projecte.gameObjs.items.tools.DarkSword;

/**
 * Schwert einer Materiestufe - das rote Schwert von ProjectE mit mehr
 * Ladungen: die Sonderfunktion trifft alle Monster (oder alles) im Umkreis,
 * und der wird mit jeder Ladung groesser.
 */
public class ItemMatterSword extends DarkSword implements IMatterTool {

    private static final MatterToolType TYPE = MatterToolType.SWORD;

    private final MatterTier tier;

    public ItemMatterSword(MatterTier tier) {
        super(tier.id() + "_sword", (byte) TYPE.charges(tier), new String[] {
                "pe.redsword.mode1", "pe.redsword.mode2" });
        // wie RedSword
        setNoRepair();
        this.peToolMaterial = "rm_tools";
        this.toolClasses.add("sword");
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
        return MatterCharge.cap(super.getNumCharges(stack));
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

    /** Wie beim roten Schwert: mit Modus, und mit dem Schaden der Stufe. */
    @Override
    public boolean doExtraFunction(ItemStack stack, EntityPlayer player, EnumHand hand) {
        if (player.getCooledAttackStrength(0F) == 1) {
            attackAOE(stack, player, getMode(stack) == 1, TYPE.damage(this.tier), 0, hand);
            PlayerHelper.resetCooldown(player);
            return true;
        }
        return false;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        MatterTooltip.add(getNumCharges(stack), tooltip);
    }
}
