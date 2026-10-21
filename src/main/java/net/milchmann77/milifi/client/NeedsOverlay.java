package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.milchmann77.milifi.needs.ClientNeeds;
import net.milchmann77.milifi.needs.FoodRegistry;
import net.milchmann77.milifi.needs.ToiletRegistry;
import net.milchmann77.milifi.tileentity.TileEntityPuddle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Die Anzeige ueber der Hotbar.
 *
 * Sie erscheint nur, wenn sie gebraucht wird: mit Essen oder Trinken in der
 * Hand, beim Blick auf eine Toilette, und solange ein Geschaeft laeuft - dann
 * sieht man den Balken sinken. Schaut man eine Pfuetze oder ein Haeufchen an,
 * steht darueber, wer das hinterlassen hat.
 *
 * Hinter dem Stand steht in Klammern, was noch unterwegs ist - gegessen oder
 * getrunken, aber noch nicht angekommen: "Blase 17% (+127%)". Passt beides
 * zusammen nicht mehr hinein, ist die Klammer rot. Beim Schleichen und
 * waehrend eines Geschaefts steht alles in Promille, "Blase 174\u2030 (+1274\u2030)" -
 * dann sieht man den Stand laufen, und schleichen kann man auf der Schuessel
 * ohnehin nicht, ohne aufzustehen.
 *
 * Ob ein Gegenstand Essen oder Trinken ist, wird hier ueber EnumAction
 * entschieden und nicht ueber die Listen aus der Config: die liegen auf dem
 * Server, und EnumAction stimmt bei praktisch jeder Mod. Dazu kommt die
 * eingebaute Liste aus FoodRegistry, die im Code steht und ueberall gilt -
 * IC2s gefuellte Dose wird ohne Ess-Animation gegessen, EnumAction sagt bei
 * ihr NONE.
 */
public class NeedsOverlay {

    private static final int BAR_WIDTH = 80;
    private static final int BAR_HEIGHT = 7;
    private static final int ROW = 13;

    private static final int FRAME = 0xFF101010;
    private static final int BACK = 0xC0303030;

    private static final int URINE_FILL = 0xFFF2D544;   // Uringelb
    private static final int URINE_TEXT = 0xF2D544;
    private static final int FECES_FILL = 0xFF8B5A2B;   // Kackbraun
    private static final int FECES_TEXT = 0xB07A45;     // etwas heller, sonst unlesbar

    /** Die Klammer, wenn Stand und Unterwegs zusammen nicht mehr hineinpassen. */
    private static final int TOO_MUCH = 0xFF5555;       // dasselbe Rot wie \u00a7c

    private static final String PERMILLE = "\u2030";

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        if (!Milchmann77ConfigHandler.needsHudEnabled) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.gameSettings.hideGUI) {
            return;
        }

        EntityPoop poop = lookedAtPoop(mc);

        BlockPos looked = poop == null ? lookedAtBlock(mc) : null;
        boolean puddle = looked != null
                && mc.world.getBlockState(looked).getBlock() == MilifiBlocks.puddle;
        boolean toilet = !puddle && looked != null && ToiletRegistry.isToilet(mc.world, looked);

        boolean consumable = isConsumable(mc.player.getHeldItem(EnumHand.MAIN_HAND))
                || isConsumable(mc.player.getHeldItem(EnumHand.OFF_HAND));

        if (poop == null && !puddle && !toilet && !consumable && !ClientNeeds.busy) {
            return;
        }

        int width = event.getResolution().getScaledWidth();
        int height = event.getResolution().getScaledHeight();

        boolean showBladder = Milchmann77ConfigHandler.bladderEnabled;
        boolean showBowel = Milchmann77ConfigHandler.bowelEnabled;

        int lines = (puddle || poop != null ? 1 : 0)
                + (showBladder ? 1 : 0) + (showBowel ? 1 : 0);
        if (lines == 0) {
            return;
        }

        int x = width / 2 - 91;   // linke Kante der Hotbar
        // Von oben nach unten zeichnen: die unterste Zeile sitzt auf der
        // eingestellten Hoehe, alles weitere stapelt sich darueber.
        int y = height - Math.max(20, Milchmann77ConfigHandler.needsHudOffsetY)
                - (lines - 1) * ROW;

        if (poop != null) {
            drawOwner(mc, x, y, poop.getOwnerName(),
                    "milifi.needs.poop.owner", "milifi.needs.poop.unknown", FECES_TEXT);
            y += ROW;
        } else if (puddle) {
            drawOwner(mc, x, y, puddleOwner(mc, looked),
                    "milifi.needs.puddle.owner", "milifi.needs.puddle.unknown", URINE_TEXT);
            y += ROW;
        }
        if (showBladder) {
            drawBar(mc, x, y,
                    I18n.format("milifi.needs.hud.bladder"),
                    ClientNeeds.urine, ClientNeeds.pendingUrine, ClientNeeds.urineMax,
                    URINE_FILL, URINE_TEXT);
            y += ROW;
        }
        if (showBowel) {
            drawBar(mc, x, y,
                    I18n.format("milifi.needs.hud.bowel"),
                    ClientNeeds.feces, ClientNeeds.pendingFeces, ClientNeeds.fecesMax,
                    FECES_FILL, FECES_TEXT);
        }
    }

    // ------------------------------------------------------------------

    private void drawBar(Minecraft mc, int x, int y, String label,
                         int amount, int pending, int max, int fill, int textColour) {

        int clamped = Math.max(0, Math.min(amount, max));
        int filled = max <= 0 ? 0 : clamped * BAR_WIDTH / max;

        Gui.drawRect(x - 1, y - 1, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, FRAME);
        Gui.drawRect(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, BACK);
        if (filled > 0) {
            Gui.drawRect(x, y, x + filled, y + BAR_HEIGHT, fill);
        }

        // Schleichen und ein laufendes Geschaeft zeigen es genauer: Promille
        // statt Prozent.
        boolean fine = mc.player.isSneaking() || ClientNeeds.busy;
        int scale = fine ? 1000 : 100;
        String unit = fine ? PERMILLE : "%";

        String text = label + " " + share(clamped, max, scale) + unit;
        int textX = x + BAR_WIDTH + 5;
        int textY = y + (BAR_HEIGHT - 8) / 2;
        mc.fontRenderer.drawStringWithShadow(text, textX, textY, textColour);

        if (pending > 0) {
            // Rot, sobald Stand und Unterwegs zusammen ueber die Grenze gehen -
            // dann sollte man bald eine Toilette suchen.
            String more = " (+" + share(pending, max, scale) + unit + ")";
            boolean tooMuch = (long) clamped + pending > max;
            mc.fontRenderer.drawStringWithShadow(more, textX + mc.fontRenderer.getStringWidth(text),
                    textY, tooMuch ? TOO_MUCH : textColour);
        }
    }

    /** Anteil an der Obergrenze, in Prozent (scale 100) oder Promille (scale 1000). */
    private static long share(int amount, int max, int scale) {
        return max <= 0 ? 0 : (long) amount * scale / max;
    }

    private void drawOwner(Minecraft mc, int x, int y, String owner,
                           String keyOwner, String keyUnknown, int colour) {
        String text = owner == null || owner.isEmpty()
                ? I18n.format(keyUnknown)
                : I18n.format(keyOwner, owner);
        mc.fontRenderer.drawStringWithShadow(text, x, y, colour);
    }

    private static String puddleOwner(Minecraft mc, BlockPos pos) {
        TileEntity te = mc.world.getTileEntity(pos);
        return te instanceof TileEntityPuddle ? ((TileEntityPuddle) te).getOwnerName() : "";
    }

    // ------------------------------------------------------------------

    @Nullable
    private static BlockPos lookedAtBlock(Minecraft mc) {
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return null;
        }
        return hit.getBlockPos();
    }

    @Nullable
    private static EntityPoop lookedAtPoop(Minecraft mc) {
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.ENTITY) {
            return null;
        }
        Entity entity = hit.entityHit;
        return entity instanceof EntityPoop ? (EntityPoop) entity : null;
    }

    private static boolean isConsumable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        EnumAction action = stack.getItemUseAction();
        return action == EnumAction.EAT || action == EnumAction.DRINK
                || FoodRegistry.isBuiltIn(stack);
    }
}
