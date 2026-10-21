package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.ThirstBridge;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/**
 * Werkzeug zum Einrichten: /harndrang
 *
 * Der wichtigste Unterbefehl ist "block". Damit findet man heraus, wie die
 * Toilette der Deko-Mod wirklich heisst und ob der Behaelter darunter fuer
 * Forge ein Tank ist. Ohne das waere die Config Rateraten.
 *
 * Die Ausgabe ist absichtlich ohne Umlaute geschrieben: das Projekt setzt
 * keine Kodierung fuer den Compiler, deshalb bleiben Zeichenketten hier bei
 * reinem ASCII.
 */
public class CommandHarndrang extends CommandBase {

    private static final double REACH = 12.0D;

    @Override
    public String getName() {
        return "harndrang";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("notdurft", "needs");
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/harndrang <block|stand|drink|food|set|reload>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender,
                                          String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args,
                    "block", "stand", "drink", "food", "set", "reload");
        }
        if (args.length == 2 && "set".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "urin", "kot");
        }
        if (args.length == 2 && "stand".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 4 && "set".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        return new ArrayList<String>();
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args)
            throws CommandException {

        String sub = args.length > 0 ? args[0].toLowerCase() : "";

        if ("block".equals(sub)) {
            block(sender);
        } else if ("drink".equals(sub) || "food".equals(sub)) {
            inHand(sender);
        } else if ("stand".equals(sub)) {
            stand(server, sender, args);
        } else if ("set".equals(sub)) {
            set(server, sender, args);
        } else if ("reload".equals(sub)) {
            reload(sender);
        } else {
            reply(sender, TextFormatting.GRAY, getUsage(sender));
            reply(sender, TextFormatting.GRAY, "block  - Block im Visier untersuchen");
            reply(sender, TextFormatting.GRAY, "drink  - Item in der Hand bewerten");
            reply(sender, TextFormatting.GRAY, "stand  - eigener Stand");
            reply(sender, TextFormatting.GRAY, "set    - Stand setzen (OP)");
            reply(sender, TextFormatting.GRAY, "reload - Listen neu einlesen (OP)");
        }
    }

    // ------------------------------------------------------------------
    // block
    // ------------------------------------------------------------------

    private void block(ICommandSender sender) throws CommandException {
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        World world = player.world;

        BlockPos pos = lookingAt(player);
        if (pos == null) {
            reply(sender, TextFormatting.RED, "Kein Block im Visier.");
            return;
        }

        net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
        ResourceLocation id = state.getBlock().getRegistryName();

        reply(sender, TextFormatting.GOLD, "--- " + pos.getX() + " " + pos.getY()
                + " " + pos.getZ() + " ---");
        reply(sender, TextFormatting.WHITE, "Block: " + (id == null ? "?" : id.toString()));
        reply(sender, TextFormatting.WHITE, "Metadata: "
                + state.getBlock().getMetaFromState(state));

        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            reply(sender, TextFormatting.GRAY, "TileEntity: keine");
        } else {
            reply(sender, TextFormatting.WHITE, "TileEntity: "
                    + te.getClass().getSimpleName());
            NBTTagCompound tag = new NBTTagCompound();
            try {
                te.writeToNBT(tag);
                reply(sender, TextFormatting.GRAY, "NBT: " + shorten(tag.toString()));
            } catch (Throwable t) {
                reply(sender, TextFormatting.RED, "NBT: nicht lesbar (" + t + ")");
            }
        }

        boolean isTank = SewageTanks.handlerAt(world, pos) != null;
        reply(sender, isTank ? TextFormatting.GREEN : TextFormatting.GRAY,
                "Tank-Anschluss hier: " + (isTank ? "ja" : "nein"));

        ToiletRegistry.Kind kind = ToiletRegistry.kindOf(world, pos);
        boolean toilet = kind != ToiletRegistry.Kind.NONE;
        reply(sender, toilet ? TextFormatting.GREEN : TextFormatting.YELLOW,
                "Als Toilette erkannt: " + (kind == ToiletRegistry.Kind.BOTH
                        ? "ja (Blase und Darm)"
                        : kind == ToiletRegistry.Kind.URINE_ONLY
                                ? "ja (Urinal, nur Blase)"
                                : kind == ToiletRegistry.Kind.SINK
                                        ? "ja (Waschbecken, wie ein Urinal)" : "nein"));

        if (toilet) {
            boolean below = SewageTanks.hasTank(world, pos);
            reply(sender, below ? TextFormatting.GREEN : TextFormatting.YELLOW,
                    "Tank darunter (" + Milchmann77ConfigHandler.bladderTankSearchDepth
                            + " Bloecke tief): " + (below ? "ja" : "nein"));
        }
    }

    @Nullable
    private static BlockPos lookingAt(EntityPlayerMP player) {
        // Entity.rayTrace gibt es nur auf dem Client, deshalb hier von Hand.
        Vec3d eyes = player.getPositionEyes(1.0F);
        Vec3d look = player.getLook(1.0F);
        Vec3d end = eyes.addVector(look.x * REACH, look.y * REACH, look.z * REACH);

        RayTraceResult hit = player.world.rayTraceBlocks(eyes, end, false, false, true);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return null;
        }
        return hit.getBlockPos();
    }

    private static String shorten(String text) {
        return text.length() > 512 ? text.substring(0, 512) + " ..." : text;
    }

    // ------------------------------------------------------------------
    // Was in der Hand liegt
    // ------------------------------------------------------------------

    private void inHand(ICommandSender sender) throws CommandException {
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        ItemStack stack = player.getHeldItemMainhand();

        if (stack.isEmpty()) {
            reply(sender, TextFormatting.RED, "Nichts in der Hand.");
            return;
        }

        ResourceLocation id = stack.getItem().getRegistryName();
        reply(sender, TextFormatting.WHITE, "Item: " + (id == null ? "?" : id.toString())
                + ":" + stack.getMetadata());
        if (stack.getTagCompound() != null) {
            reply(sender, TextFormatting.GRAY, "NBT: "
                    + shorten(stack.getTagCompound().toString()));
        }

        int drink = DrinkRegistry.amountFor(stack);
        int food = FoodRegistry.amountFor(stack);

        reply(sender, drink > 0 ? TextFormatting.GREEN : TextFormatting.GRAY,
                "Als Getraenk: " + (drink > 0 ? drink + " mB in die Blase" : "zaehlt nicht"));
        reply(sender, food > 0 ? TextFormatting.GREEN : TextFormatting.GRAY,
                "Als Nahrung: " + (food > 0 ? food + " mB in den Darm" : "zaehlt nicht"));
    }

    // ------------------------------------------------------------------
    // stand / set / reload
    // ------------------------------------------------------------------

    private void stand(MinecraftServer server, ICommandSender sender, String[] args)
            throws CommandException {

        if (args.length > 1 && !sender.canUseCommand(2, getName())) {
            throw new CommandException("commands.generic.permission");
        }

        EntityPlayer target = args.length > 1
                ? getPlayer(server, sender, args[1])
                : getCommandSenderAsPlayer(sender);

        INeeds needs = NeedsCapability.get(target);
        if (needs == null) {
            reply(sender, TextFormatting.RED, "Kein Konto vorhanden.");
            return;
        }

        reply(sender, TextFormatting.GOLD, target.getName() + ":");
        line(sender, TextFormatting.YELLOW, "Blase", needs.getUrine(),
                Milchmann77ConfigHandler.bladderCapacity, needs.getPendingUrine());
        line(sender, TextFormatting.GOLD, "Darm ", needs.getFeces(),
                Milchmann77ConfigHandler.bowelCapacity, needs.getPendingFeces());

        double base = Milchmann77ConfigHandler.needsDigestPerMinute;
        double share = Milchmann77ConfigHandler.needsDigestPercentPerMinute;
        String digest = "Verdauung: " + base + " mB/min";
        if (share > 0.0D) {
            digest += " + " + share + " % vom Vorrat";
            if (needs.getPendingUrine() > 0 || needs.getPendingFeces() > 0) {
                digest += " (gerade Blase " + Math.round(rate(base, share, needs.getPendingUrine()))
                        + ", Darm " + Math.round(rate(base, share, needs.getPendingFeces()))
                        + " mB/min)";
            }
        }
        reply(sender, TextFormatting.GRAY, digest);

        // Der Waechter zaehlt, was ohne Item in der Hand passiert - etwa der
        // Quantenhelm oder der Thirst Quencher. Hier steht, was er gerade sieht.
        if (Milchmann77ConfigHandler.needsWatchStats) {
            Integer thirst = ThirstBridge.get(target);
            reply(sender, TextFormatting.GRAY, "Waechter: Hunger "
                    + target.getFoodStats().getFoodLevel() + "/20, Durst "
                    + (thirst == null ? "keine Mod gefunden" : thirst + "/20"));
        } else {
            reply(sender, TextFormatting.GRAY, "Waechter: aus");
        }

        BlockPos active = needs.getActivePos();
        if (active != null) {
            // Waehrenddessen ruht die Verdauung; auf der Toilette geht der
            // Vorrat direkt ab, sobald Blase und Darm leer sind.
            String where = !needs.isActiveUrinal() ? "auf der Toilette"
                    : ToiletRegistry.kindOf(target.world, active) == ToiletRegistry.Kind.SINK
                            ? "am Waschbecken" : "am Urinal";
            reply(sender, TextFormatting.GREEN, (needs.isActiveUrinal() ? "Steht" : "Sitzt")
                    + " gerade " + where
                    + " bei " + active.getX() + " " + active.getY() + " " + active.getZ()
                    + " - Verdauung ruht");
        }
    }

    /** Tempo einer Seite in mB pro Minute, so wie es gerade gilt. */
    private static double rate(double base, double sharePercent, int pending) {
        return base + pending * sharePercent / 100.0D;
    }

    /**
     * Eine Zeile "Blase: 120 / 1000 mB (12%) + 380 mB unterwegs".
     *
     * "unterwegs" ist der noch nicht verdaute Vorrat. Ohne diese Zahl wuerde
     * man beim Einrichten glauben, ein Getraenk sei nicht angekommen.
     */
    private void line(ICommandSender sender, TextFormatting colour, String label,
                      int amount, int capacityRaw, int pending) {
        int capacity = Math.max(1, capacityRaw);
        reply(sender, colour, label + ": " + amount + " / " + capacity + " mB ("
                + (amount * 100 / capacity) + "%)"
                + (pending > 0 ? " + " + pending + " mB unterwegs" : ""));
    }

    private void set(MinecraftServer server, ICommandSender sender, String[] args)
            throws CommandException {

        if (!sender.canUseCommand(2, getName())) {
            throw new CommandException("commands.generic.permission");
        }
        if (args.length < 3) {
            throw new CommandException("/harndrang set <urin|kot> <mB> [spieler]");
        }

        String which = args[1].toLowerCase();
        boolean bowel;
        if ("kot".equals(which) || "darm".equals(which) || "feces".equals(which)) {
            bowel = true;
        } else if ("urin".equals(which) || "blase".equals(which) || "urine".equals(which)) {
            bowel = false;
        } else {
            throw new CommandException("/harndrang set <urin|kot> <mB> [spieler]");
        }

        int value = parseInt(args[2], 0);
        EntityPlayer target = args.length > 3
                ? getPlayer(server, sender, args[3])
                : getCommandSenderAsPlayer(sender);

        INeeds needs = NeedsCapability.get(target);
        if (needs == null) {
            reply(sender, TextFormatting.RED, "Kein Konto vorhanden.");
            return;
        }

        // Der Vorrat geht mit: sonst fuellt sich der gesetzte Wert gleich
        // wieder von selbst und man sucht den Fehler an der falschen Stelle.
        if (bowel) {
            needs.setFeces(value);
            needs.addPendingFeces(-needs.getPendingFeces());
        } else {
            needs.setUrine(value);
            needs.addPendingUrine(-needs.getPendingUrine());
        }
        reply(sender, TextFormatting.GREEN, target.getName() + ": "
                + (bowel ? "Darm" : "Blase") + " jetzt "
                + (bowel ? needs.getFeces() : needs.getUrine())
                + " mB, Vorrat geleert");
    }

    private void reload(ICommandSender sender) throws CommandException {
        if (!sender.canUseCommand(2, getName())) {
            throw new CommandException("commands.generic.permission");
        }
        DrinkRegistry.reload();
        FoodRegistry.reload();
        ToiletRegistry.reload();
        WipeRegistry.reload();

        reply(sender, TextFormatting.GREEN, "Neu eingelesen.");
        reply(sender, TextFormatting.WHITE, "Eigene Getraenke: " + DrinkRegistry.ownCount()
                + ", eingebaut: " + DrinkRegistry.builtInCount());
        reply(sender, TextFormatting.WHITE, "Aus ToughAsNails: "
                + DrinkRegistry.toughAsNailsCount()
                + (DrinkRegistry.isToughAsNailsFileFound()
                        ? "" : " (drink_stats.json nicht gefunden)"));
        reply(sender, TextFormatting.WHITE, "Eigene Nahrung: " + FoodRegistry.ownCount()
                + ", eingebaut: " + FoodRegistry.builtInCount()
                + " (alles andere ueber ItemFood)");
        reply(sender, TextFormatting.WHITE, "Waechter fuer Hunger und Durst: "
                + (Milchmann77ConfigHandler.needsWatchStats
                        ? "an, Durst-Capability: " + ThirstBridge.describe() : "aus"));
        reply(sender, TextFormatting.WHITE, "Toiletten: " + ToiletRegistry.toiletCount()
                + ", Urinale: " + ToiletRegistry.urinalCount()
                + ", Waschbecken: " + ToiletRegistry.sinkCount());
        reply(sender, TextFormatting.WHITE, "Aufgewischt mit: " + WipeRegistry.describeTool()
                + " -> " + WipeRegistry.describeResult());

        boolean fluid = SewageTanks.fluidAvailable();
        reply(sender, fluid ? TextFormatting.GREEN : TextFormatting.RED,
                "Fluessigkeit \"" + Milchmann77ConfigHandler.needsFluid + "\": "
                        + (fluid ? "vorhanden" : "NICHT registriert - es landet nichts im Tank"));
    }

    // ------------------------------------------------------------------

    private static void reply(ICommandSender sender, TextFormatting colour, String text) {
        sender.sendMessage(new TextComponentString(colour + text));
    }
}
