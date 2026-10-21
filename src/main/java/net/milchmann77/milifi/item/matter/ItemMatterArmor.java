package net.milchmann77.milifi.item.matter;

import java.util.List;

import javax.annotation.Nullable;

import moze_intel.projecte.gameObjs.items.armor.RMArmor;
import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Ein Teil der Materie-Ruestung. Erbt von der Ruestung aus Roter Materie in
 * ProjectE; nur die Obergrenzen des Schutzes wachsen mit der Stufe, siehe
 * MatterArmor.
 */
public class ItemMatterArmor extends RMArmor implements IMatterItem {

    private final MatterTier tier;
    private final MatterArmorPiece piece;

    public ItemMatterArmor(MatterTier tier, MatterArmorPiece piece) {
        super(piece.slot());
        this.tier = tier;
        this.piece = piece;
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, tier.id() + "_" + piece.id()));
        setCreativeTab(MatterTab.TAB);
    }

    @Override
    public MatterTier getTier() {
        return this.tier;
    }

    public MatterArmorPiece getPiece() {
        return this.piece;
    }

    @Override
    public String getModelName() {
        return "matter_" + this.piece.id();
    }

    /** ProjectE haengt beim Setzen "pe_" davor, deshalb direkt zurueckgeben. */
    @Override
    public String getUnlocalizedName() {
        return "item." + this.tier.id() + "_" + this.piece.id();
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        return getUnlocalizedName();
    }

    /**
     * Was ProjectE fuer Rote Materie rechnet - welcher Schaden wie verteilt
     * wird, entscheidet weiter ProjectE -, nur mit hoeherer Obergrenze.
     */
    @Override
    public ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source,
                                         double damage, int slot) {
        ArmorProperties red = super.getProperties(player, armor, source, damage, slot);
        red.AbsorbMax = MatterArmor.raise(red.AbsorbMax, this.tier);
        return red;
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return MatterArmor.texture(this.tier, this.armorType == EntityEquipmentSlot.LEGS);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        int slot = this.armorType.getIndex();
        MatterTooltip.addAbsorb(getProperties(null, stack, DamageSource.GENERIC, 0.0D, slot).AbsorbMax, tooltip);
        if (this.armorType == EntityEquipmentSlot.HEAD) {
            MatterTooltip.addFall(getProperties(null, stack, DamageSource.FALL, 0.0D, slot).AbsorbMax, tooltip);
        }
    }
}
