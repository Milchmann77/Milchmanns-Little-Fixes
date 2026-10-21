package thaumcraft.api.items;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

/**
 * NUR ZUM UEBERSETZEN - kommt nicht ins Jar (siehe build.gradle, jar-Block).
 *
 * Die Ruestung aus Roter Materie in ProjectE traegt diese Schnittstelle aus
 * Thaumcraft. Ohne sie weigert sich der Uebersetzer, ItemMatterArmor zu
 * bauen, das von ihr erbt. Zur Laufzeit nimmt Forge sie RMArmor ohnehin
 * wieder weg: ProjectE fragt nach der Mod "Thaumcraft", Thaumcraft 6 heisst
 * aber "thaumcraft".
 *
 * Die Methode steht genau so da wie im echten Thaumcraft - falls im
 * Entwicklungs-Client doch einmal Thaumcraft mitlaeuft, passen beide
 * zusammen.
 */
public interface IGoggles {

    boolean showIngamePopups(ItemStack itemstack, EntityLivingBase player);
}
