package net.milchmann77.milifi.client.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Hinweis nach dem Speichern: Diese Einstellungen wirken erst nach einem Neustart von Minecraft. */
@SideOnly(Side.CLIENT)
public class GuiConfigRestart extends GuiScreen {

    private final GuiScreen parent;
    private final List<String> labels = new ArrayList<String>();

    GuiConfigRestart(GuiScreen parent, List<ConfigEntry> entries) {
        this.parent = parent;
        for (ConfigEntry e : entries) {
            labels.add(ConfigTexts.label(e));
        }
    }

    @Override
    public void initGui() {
        buttonList.clear();
        addButton(new GuiButton(0, width / 2 - 60, height - 34, 120, 20, ConfigTexts.gui("ok")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int textW = Math.min(width - 40, 320);
        List<String> lines = new ArrayList<String>();
        lines.addAll(fontRenderer.listFormattedStringToWidth(ConfigTexts.gui("restart_text"), textW));
        lines.add("");
        for (String label : labels) {
            lines.addAll(fontRenderer.listFormattedStringToWidth(TextFormatting.YELLOW + "- " + label, textW));
        }
        int blockH = 14 + lines.size() * 10;
        int y = Math.max(10, (height - 44 - blockH) / 2);
        drawCenteredString(fontRenderer, TextFormatting.BOLD + ConfigTexts.gui("restart_title"), width / 2, y, ConfigDraw.ACCENT);
        y += 16;
        for (String line : lines) {
            drawCenteredString(fontRenderer, line, width / 2, y, ConfigDraw.TEXT);
            y += 10;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        mc.displayGuiScreen(parent);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            mc.displayGuiScreen(parent);
        }
    }
}
