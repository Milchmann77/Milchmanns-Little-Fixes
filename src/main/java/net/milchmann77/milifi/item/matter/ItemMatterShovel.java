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
import moze_intel.projecte.gameObjs.items.tools.DarkShovel;

/**
 * Schaufel einer Materiestufe - die rote Schaufel von ProjectE mit mehr
 * Ladungen: Rechtsklick graebt eine Flaeche ab, auf Kies eine ganze Ader.
 */
public class ItemMatterShovel extends DarkShovel implements IMatterTool {

    private static final MatterToolType TYPE = MatterToolType.SHOVEL;

    private final MatterTier tier;

    public ItemMatterShovel(MatterTier tier) {
        super(tier.id() + "_shovel", (byte) TYPE.charges(tier), new String[] {});
        // wie RedShovel
        setNoRepair();
        this.peToolMaterial = "rm_tools";
        this.toolClasses.add("shovel");
        this.harvestMaterials.add(Material.GRASS);
        this.harvestMaterials.add(Material.GROUND);
        this.harvestMaterials.add(Material.SAND);
        this.harvestMaterials.add(Material.SNOW);
        this.harvestMaterials.add(Material.CLAY);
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

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        MatterTooltip.add(getNumCharges(stack), tooltip);
    }
}
