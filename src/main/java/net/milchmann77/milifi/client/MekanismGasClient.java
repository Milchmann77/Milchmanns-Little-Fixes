package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Wie die Gase von Mekanism in den Fenstern von milifi aussehen: mit Mekanisms
 * eigener Textur und Farbe, und unter Mekanisms Namen ("Wasserstoff",
 * "Deuterium" ...). Eigene Klasse, damit nur sie Mekanism braucht - nur
 * aufrufen, wenn Mekanism geladen ist.
 */
@SideOnly(Side.CLIENT)
public final class MekanismGasClient {

    private MekanismGasClient() {
    }

    /** Das Gas von unten in das Rechteck, so hoch wie amount / capacity. */
    public static void draw(int x, int y, int width, int height, @Nullable String name, int amount, int capacity) {
        Gas gas = name == null ? null : GasRegistry.getGas(name);
        if (gas == null) {
            return;
        }
        int tint = gas.getTint() & 0xFFFFFF;
        MachineGuiDraw.sprite(x, y, width, height, gas.getSprite(), tint == 0 ? 0xFFFFFF : tint, amount, capacity);
    }

    /** Der Name des Gases in der Spielsprache - null, wenn Mekanism es nicht kennt. */
    @Nullable
    public static String localized(@Nullable String name) {
        Gas gas = name == null ? null : GasRegistry.getGas(name);
        return gas == null ? null : gas.getLocalizedName();
    }
}
