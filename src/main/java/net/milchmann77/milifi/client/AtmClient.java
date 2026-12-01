package net.milchmann77.milifi.client;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import net.milchmann77.milifi.atm.AtmData;
import net.milchmann77.milifi.atm.ContainerAtm;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Wohin die Pakete des Geldautomaten auf dem Client gehen: ins offene Fenster, wenn es das richtige ist. */
@SideOnly(Side.CLIENT)
public final class AtmClient {

    private AtmClient() {
    }

    private static ContainerAtm open(int windowId) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && mc.player.openContainer instanceof ContainerAtm
                && mc.player.openContainer.windowId == windowId) {
            return (ContainerAtm) mc.player.openContainer;
        }
        return null;
    }

    public static void state(int windowId, String owner, String coinTarget, List<String> euros, String feCurrency,
                             BigDecimal feRate, Map<String, BigDecimal> balances, List<AtmData.Entry> history) {
        ContainerAtm atm = open(windowId);
        if (atm != null) {
            atm.applyState(owner, coinTarget, euros, feCurrency, feRate, balances, history);
        }
    }

    public static void status(int windowId, boolean ok, String key, String[] args) {
        ContainerAtm atm = open(windowId);
        if (atm != null) {
            atm.applyStatus(ok, key, args);
        }
    }

    /** Eine Ueberweisung kam an: eine Zeile im Chat, in der Sprache des Spielers. */
    public static void notice(AtmData.Entry entry) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            mc.player.sendMessage(new TextComponentString(AtmText.notice(entry)));
        }
    }
}
