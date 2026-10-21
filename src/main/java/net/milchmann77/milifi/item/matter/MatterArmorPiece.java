package net.milchmann77.milifi.item.matter;

import net.minecraft.inventory.EntityEquipmentSlot;

/** Die vier Teile einer Materie-Ruestung. */
public enum MatterArmorPiece {

    HELMET("helmet", EntityEquipmentSlot.HEAD),
    CHESTPLATE("chestplate", EntityEquipmentSlot.CHEST),
    LEGGINGS("leggings", EntityEquipmentSlot.LEGS),
    BOOTS("boots", EntityEquipmentSlot.FEET);

    private final String id;
    private final EntityEquipmentSlot slot;

    MatterArmorPiece(String id, EntityEquipmentSlot slot) {
        this.id = id;
        this.slot = slot;
    }

    /** Kleingeschrieben, Teil der Registry-Namen und der Modellnamen. */
    public String id() {
        return this.id;
    }

    public EntityEquipmentSlot slot() {
        return this.slot;
    }
}
