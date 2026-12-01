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
import net.minecraft.block.material.Material;
import moze_intel.projecte.gameObjs.items.tools.DarkShears;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHand;

/**
 * Schere einer Materiestufe - die rote Schere von ProjectE mit mehr Ladungen:
 * Rechtsklick schert alle Tiere im Umkreis (Reichweite siehe shearEntityAOE),
 * Laub und Wolle kommen beim
 * Abbauen als sie selbst heraus.
 */
public class ItemMatterShears extends DarkShears implements IMatterTool {

    private static final MatterToolType TYPE = MatterToolType.SHEARS;

    private final MatterTier tier;

    public ItemMatterShears(MatterTier tier) {
        super(tier.id() + "_shears", (byte) TYPE.charges(tier), new String[] {});
        // wie RedShears
        setNoRepair();
        this.peToolMaterial = "rm_tools";
        this.toolClasses.add("shears");
        this.harvestMaterials.add(Material.WEB);
        this.harvestMaterials.add(Material.CIRCUITS);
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
                ATTACK_DAMAGE_MODIFIER, TYPE.damage(this.tier));
    }

    /** Tiere im Umkreis scheren - wie ProjectE, Reichweite und Suche siehe MatterShearing. */
    @Override
    protected void shearEntityAOE(ItemStack stack, EntityPlayer player, long emcCost, EnumHand hand) {
        MatterShearing.shearAround(stack, player, emcCost, hand, getCharge(stack));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        MatterTooltip.add(getNumCharges(stack), tooltip);
    }
}
