package net.milchmann77.milifi.client;

import net.milchmann77.milifi.item.matter.IMatterItem;
import net.milchmann77.milifi.item.matter.MatterTier;
import net.minecraft.client.renderer.color.IItemColor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Faerbt die Graustufen-Vorlagen der Materie-Werkzeuge und -Ruestungen ein.
 *
 * Die Modelle haben drei Ebenen, und die Nummer der Ebene ist zugleich ihr
 * Farbindex:
 *
 *   0  Griff bzw. Rand und Beschlaege - Farbe der vorigen Materie, so wie
 *      im Rezept
 *   1  Kopf bzw. Platten - Farbe der eigenen Materie
 *   2  Kontur und Glanzlichter - bleiben wie gezeichnet
 *
 * Die getragene Ruestung faerbt dieser Handler nicht; dafuer gibt es fertige
 * Bilder je Stufe (textures/models/armor).
 */
@SideOnly(Side.CLIENT)
public class MatterToolColors implements IItemColor {

    @Override
    public int colorMultiplier(ItemStack stack, int tintIndex) {
        if (!(stack.getItem() instanceof IMatterItem)) {
            return 0xFFFFFF;
        }
        MatterTier tier = ((IMatterItem) stack.getItem()).getTier();
        switch (tintIndex) {
            case 0:
                return tier.handleColor();
            case 1:
                return tier.color();
            default:
                return 0xFFFFFF;
        }
    }
}
