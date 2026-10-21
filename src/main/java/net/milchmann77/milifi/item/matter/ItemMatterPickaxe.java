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
import moze_intel.projecte.gameObjs.items.tools.DarkPick;

/**
 * Spitzhacke einer Materiestufe - die rote Spitzhacke von ProjectE mit mehr
 * Ladungen: vier Abbaumodi, Erzadern per Rechtsklick, Dunkle und Rote Materie
 * im Handumdrehen.
 */
public class ItemMatterPickaxe extends DarkPick implements IMatterTool {

    private static final MatterToolType TYPE = MatterToolType.PICKAXE;

    private final MatterTier tier;

    public ItemMatterPickaxe(MatterTier tier) {
        super(tier.id() + "_pickaxe", (byte) TYPE.charges(tier), new String[] {
                "pe.redpick.mode1", "pe.redpick.mode2",
                "pe.redpick.mode3", "pe.redpick.mode4" });
        // wie RedPick
        setNoRepair();
        this.peToolMaterial = "rm_tools";
        this.toolClasses.add("pickaxe");
        this.harvestMaterials.add(Material.IRON);
        this.harvestMaterials.add(Material.ANVIL);
        this.harvestMaterials.add(Material.ROCK);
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
        return MatterToolFactory.speed(this.tier, state, super.getDestroySpeed(stack, state), true);
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack stack) {
        return MatterToolFactory.withDamage(super.getAttributeModifiers(slot, stack), slot,
                ATTACK_DAMAGE_MODIFIER, TYPE.damage(this.tier));
    }

    /** Materiebloecke von ProjectE ernten, siehe MatterToolFactory.breakMatterBlock. */
    @Override
    public boolean onBlockStartBreak(ItemStack stack, net.minecraft.util.math.BlockPos pos,
                                     net.minecraft.entity.player.EntityPlayer player) {
        return MatterToolFactory.breakMatterBlock(pos, player) || super.onBlockStartBreak(stack, pos, player);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        MatterTooltip.add(getNumCharges(stack), tooltip);
    }
}
