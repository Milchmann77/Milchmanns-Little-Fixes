package net.milchmann77.milifi.compat.te;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.mojang.authlib.GameProfile;

import cofh.thermalexpansion.util.managers.machine.EnchanterManager;
import cofh.thermalexpansion.util.managers.machine.EnchanterManager.EnchanterRecipe;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.AnvilXp;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Zwei gleiche verzauberte Buecher im Arcane Ensorcellator ergeben das Buch der
 * naechsten Stufe - wie im Amboss: Effizienz I + Effizienz I = Effizienz II.
 *
 * Was herauskommt und wie viele Level es kostet, rechnet ein Amboss aus, der
 * nur dafuer aufgestellt wird (ContainerRepair mit einem eigenen FakePlayer) -
 * mit allem, was Apotheosis, Anvil Patch und andere am Amboss aendern: dieselbe
 * hoechste Stufe, dieselbe Strafe fuer schon oft bearbeitete Buecher
 * (RepairCost), dasselbe Ergebnis. Nur "Zu teuer!" gibt es hier nicht.
 *
 * Die Level werden wie beim Amboss zu Punkten (von Level 0 an gerechnet) und
 * die Punkte zu fluessiger Erfahrung: 20 mB je Punkt. Energie wie bei Thermal
 * Expansion selbst: 8 RF je mB, mindestens 4.000 RF.
 *
 *   Effizienz I + I                         2 Level     16 Punkte      320 mB
 *   Effizienz IV + IV                       5 Level     55 Punkte    1.100 mB
 *   Schaerfe IV + IV, beide schon zweimal
 *   im Amboss gewesen (RepairCost 3)  5 + 3 + 3 = 11 Level  187 Punkte    3.740 mB
 *
 * Der EnchanterTransformer haengt das an EnchanterManager.getRecipe (wenn
 * Thermal selbst kein Rezept kennt) und laesst verzauberte Buecher in beide
 * Eingaben - auch mit gesperrtem Arkana-Platz.
 */
public final class EnchanterBooks {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Hoechste Energie je Rezept - Thermal rechnet energy * energyMod in int. */
    static final int MAX_ENERGY = 10000000;
    static final int MIN_ENERGY = 4000;
    static final int RF_PER_MB = 8;

    private static final GameProfile PROFILE = new GameProfile(
            UUID.fromString("6d696c69-6669-416e-7669-6c4275636865"), "[milifi Amboss]");

    /** Ergebnis eines Ambosses: Buch und Kosten in Leveln. */
    static final class Combined {
        final ItemStack output;
        final int levels;

        Combined(ItemStack output, int levels) {
            this.output = output;
            this.levels = levels;
        }
    }

    private static final Combined NONE = new Combined(ItemStack.EMPTY, 0);

    /** Schon gerechnete Paare - getRecipe wird oft gefragt. */
    private static final Map<String, Combined> CACHE = new LinkedHashMap<String, Combined>(64, 0.75F, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Combined> eldest) {
            return size() > 128;
        }
    };

    private static Constructor<EnchanterRecipe> recipeConstructor;
    private static boolean simulationBroken;

    private EnchanterBooks() {
    }

    public static boolean enabled() {
        return Milchmann77ConfigHandler.ensorcellatorBooks;
    }

    /** Ein verzaubertes Buch mit mindestens einer Verzauberung. */
    public static boolean isBook(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() == Items.ENCHANTED_BOOK
                && !EnchantmentHelper.getEnchantments(stack).isEmpty();
    }

    /** Statt "return EnchanterManager.isItemValid(stack)" - am Ende angehaengt. */
    public static boolean validOrBook(boolean valid, ItemStack stack) {
        return valid || enabled() && isBook(stack);
    }

    /** Statt "return EnchanterManager.isItemArcana(stack)" am gesperrten Arkana-Platz. */
    public static boolean arcanaOrBook(ItemStack stack) {
        return EnchanterManager.isItemArcana(stack) || enabled() && isBook(stack);
    }

    /**
     * Waehrend addBookRecipes: kein ausgerechnetes Rezept - Thermals addRecipe fragt
     * vorher getRecipe, ob es das Paar schon gibt, und bekaeme sonst immer ja.
     */
    private static volatile boolean registering;

    /** Am Ende von EnchanterManager.getRecipe: das Rezept von Thermal - oder zwei gleiche Buecher. */
    public static EnchanterRecipe recipe(EnchanterRecipe found, ItemStack primary, ItemStack secondary) {
        if (found != null || registering || !enabled() || !isBook(primary) || !isBook(secondary)) {
            return found;
        }
        Map<Enchantment, Integer> a = EnchantmentHelper.getEnchantments(primary);
        if (!a.equals(EnchantmentHelper.getEnchantments(secondary))) {
            return null;
        }
        Combined c = combine(primary, secondary);
        if (c == null) {
            return null;
        }
        long mb = AnvilXp.pointsForLevels(c.levels) * AnvilXp.MB_PER_POINT;
        if (mb <= 0 || mb > Integer.MAX_VALUE) {
            return null;
        }
        int energy = (int) Math.min(MAX_ENERGY, Math.max(MIN_ENERGY, mb * RF_PER_MB));
        return newRecipe(one(primary), one(secondary), c.output.copy(), (int) mb, energy);
    }

    static ItemStack one(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.setCount(1);
        return copy;
    }

    /** Was der Amboss aus den beiden Buechern macht - null, wenn keine Stufe hoeher wird. */
    static Combined combine(ItemStack left, ItemStack right) {
        String key = key(left) + "|" + key(right);
        synchronized (CACHE) {
            Combined known = CACHE.get(key);
            if (known != null) {
                return known == NONE ? null : known;
            }
        }
        Combined c = null;
        boolean server = FMLCommonHandler.instance().getEffectiveSide() == Side.SERVER;
        WorldServer world = server ? DimensionManager.getWorld(0) : null;
        if (world != null && !simulationBroken) {
            try {
                EntityPlayer player = FakePlayerFactory.get(world, PROFILE);
                c = simulate(player, world, left, right);
            } catch (RuntimeException | LinkageError e) {
                simulationBroken = true;
                LOG.warn("Arcane Ensorcellator: Amboss liess sich nicht nachstellen - rechne Buecher wie Minecraft.", e);
                c = formula(left, right);
            }
        } else {
            c = formula(left, right);
        }
        c = better(left, c);
        if (world != null) {
            // nur, was auf dem Server mit dem echten Amboss gerechnet wurde
            synchronized (CACHE) {
                CACHE.put(key, c == null ? NONE : c);
            }
        }
        return c;
    }

    static String key(ItemStack stack) {
        return stack.getItem().getRegistryName() + "@" + stack.getMetadata() + String.valueOf(stack.getTagCompound());
    }

    /** Ein Amboss, der nur fuer diese Rechnung steht: links das eine Buch, rechts das andere. */
    static Combined simulate(EntityPlayer player, World world, ItemStack left, ItemStack right) {
        boolean creative = player.capabilities.isCreativeMode;
        player.capabilities.isCreativeMode = true;   // kein "Zu teuer!"
        try {
            // Steht am Weltspawn - dort ist alles geladen, falls eine Mod am Amboss nachschaut.
            BlockPos pos = world == null ? BlockPos.ORIGIN : world.getSpawnPoint();
            ContainerRepair anvil = new ContainerRepair(player.inventory, world, pos, player);
            // Der Name bleibt, wie er ist - im echten Amboss steht er schon im Feld.
            anvil.updateItemName(left.getDisplayName());
            anvil.getSlot(0).putStack(one(left));
            anvil.getSlot(1).putStack(one(right));
            ItemStack out = anvil.getSlot(2).getStack();
            if (out.isEmpty() || anvil.maximumCost <= 0) {
                return null;
            }
            return new Combined(out.copy(), anvil.maximumCost);
        } finally {
            player.capabilities.isCreativeMode = creative;
        }
    }

    /** Ohne Server (oder wenn der Amboss nicht geht): Minecrafts eigene Rechnung fuer zwei Buecher. */
    static Combined formula(ItemStack left, ItemStack right) {
        Map<Enchantment, Integer> a = EnchantmentHelper.getEnchantments(left);
        Map<Enchantment, Integer> b = EnchantmentHelper.getEnchantments(right);
        Map<Enchantment, Integer> out = new LinkedHashMap<Enchantment, Integer>(a);
        int cost = left.getRepairCost() + right.getRepairCost();
        for (Map.Entry<Enchantment, Integer> e : b.entrySet()) {
            Enchantment ench = e.getKey();
            if (ench == null) {
                continue;
            }
            int la = a.containsKey(ench) ? a.get(ench) : 0;
            int lb = e.getValue();
            int level = la == lb ? lb + 1 : Math.max(la, lb);
            level = Math.min(level, maxLevel(ench));
            out.put(ench, level);
            cost += Math.max(1, rarity(ench) / 2) * level;
        }
        ItemStack book = one(left);
        EnchantmentHelper.setEnchantments(out, book);
        book.setRepairCost(Math.max(left.getRepairCost(), right.getRepairCost()) * 2 + 1);
        return new Combined(book, cost);
    }

    private static volatile Method apotheosisMaxLevel;
    private static volatile boolean apotheosisLooked;

    /**
     * Die hoechste Stufe, die der Amboss erlaubt. Apotheosis aendert sie nicht an der
     * Verzauberung selbst, sondern nur im Amboss (EnchHooks.getMaxLevel statt
     * Enchantment.getMaxLevel) - Reparatur VI, Reichweite XVIII. Darum hier dieselbe Frage.
     */
    static int maxLevel(Enchantment ench) {
        if (!apotheosisLooked) {
            try {
                apotheosisMaxLevel = Class.forName("shadows.ench.asm.EnchHooks").getMethod("getMaxLevel", Enchantment.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                apotheosisMaxLevel = null;   // ohne Apotheosis
            }
            apotheosisLooked = true;
        }
        Method hook = apotheosisMaxLevel;
        if (hook != null) {
            try {
                return ((Number) hook.invoke(null, ench)).intValue();
            } catch (ReflectiveOperationException | RuntimeException e) {
                // dann wie Minecraft
            }
        }
        return ench.getMaxLevel();
    }

    /**
     * Fuer jede Verzauberung und jede Stufe unter der hoechsten ein festes Rezept bei
     * Thermal: zwei frische Buecher (noch nie im Amboss, sonst nichts daran) ergeben die
     * naechste Stufe. Dann zeigt sie JEI auf der Seite des Arcane Ensorcellator - auch
     * nach dem Neuladen, denn Thermal baut die Seite aus genau dieser Liste neu. Gibt es
     * eine Verzauberung nur auf Stufe I, gibt es fuer sie kein Rezept. Buecher, die schon
     * im Amboss waren oder mehrere Verzauberungen tragen, rechnet weiter recipe() aus.
     * In postInit - dann gibt es alle Verzauberungen, und JEI liest die Liste erst danach.
     */
    public static int addBookRecipes() {
        if (!enabled()) {
            return 0;
        }
        int added = 0;
        int enchantments = 0;
        registering = true;
        try {
            for (Enchantment ench : ForgeRegistries.ENCHANTMENTS) {
                int n = addBookRecipes(ench);
                if (n > 0) {
                    added += n;
                    enchantments++;
                }
            }
        } finally {
            registering = false;
        }
        LOG.info("Arcane Ensorcellator: {} Rezepte fuer zwei gleiche Buecher angelegt ({} Verzauberungen) - auch in JEI.",
                added, enchantments);
        return added;
    }

    /** Die Rezepte einer Verzauberung: Stufe I + I bis zur vorletzten Stufe. */
    private static int addBookRecipes(Enchantment ench) {
        if (ench == null || !ench.isAllowedOnBooks()) {
            return 0;
        }
        int added = 0;
        int max = maxLevel(ench);
        for (int level = Math.max(1, ench.getMinLevel()); level < max; level++) {
            ItemStack book = ItemEnchantedBook.getEnchantedItemStack(new EnchantmentData(ench, level));
            Combined c = better(book, formula(book, book));
            if (c == null) {
                continue;
            }
            long mb = AnvilXp.pointsForLevels(c.levels) * AnvilXp.MB_PER_POINT;
            if (mb <= 0 || mb > Integer.MAX_VALUE) {
                continue;
            }
            int energy = (int) Math.min(MAX_ENERGY, Math.max(MIN_ENERGY, mb * RF_PER_MB));
            try {
                EnchanterRecipe recipe = EnchanterManager.addRecipe(energy, book, book.copy(), c.output, (int) mb,
                        EnchanterManager.Type.STANDARD);
                if (recipe == null) {
                    continue;
                }
                if (!keepOutput(recipe)) {
                    // Sonst machte Thermal beim naechsten Laden einer Welt Stufe I daraus.
                    EnchanterManager.removeRecipe(book, book);
                    return added;
                }
                added++;
            } catch (RuntimeException e) {
                LOG.warn("Arcane Ensorcellator: Rezept fuer {} {} nicht angelegt.", ench.getRegistryName(), level, e);
            }
        }
        return added;
    }

    private static Field enchantNameField;

    /**
     * Thermal merkt sich bei einem Rezept, dessen Ergebnis ein Buch mit genau einer
     * Verzauberung ist, deren Namen (enchantName) - und baut das Buch beim Neuladen
     * (EnchanterManager.refresh, bei jeder Welt) als Stufe I neu. Fuer seine eigenen
     * Rezepte stimmt das; hier kaeme aus Effizienz I + I dann wieder Effizienz I
     * heraus. Ohne den Namen bleibt das Buch, wie es ist.
     */
    static boolean keepOutput(EnchanterRecipe recipe) {
        try {
            if (enchantNameField == null) {
                Field f = EnchanterRecipe.class.getDeclaredField("enchantName");
                f.setAccessible(true);
                enchantNameField = f;
            }
            enchantNameField.set(recipe, "");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Arcane Ensorcellator: Thermal wuerde die Buecher beim Laden auf Stufe I zuruecksetzen - "
                    + "feste Rezepte (und damit JEI) fuer zwei gleiche Buecher abgeschaltet; die Maschine "
                    + "rechnet sie weiter aus.", e);
            return false;
        }
    }

    static int rarity(Enchantment ench) {
        switch (ench.getRarity()) {
            case COMMON:
                return 1;
            case UNCOMMON:
                return 2;
            case RARE:
                return 4;
            case VERY_RARE:
                return 8;
            default:
                return 0;
        }
    }

    /** Nur, wenn wirklich eine Verzauberung hoeher geworden ist - sonst kein Rezept. */
    static Combined better(ItemStack left, Combined c) {
        if (c == null || c.output.isEmpty() || c.output.getItem() != Items.ENCHANTED_BOOK || c.levels <= 0) {
            return null;
        }
        Map<Enchantment, Integer> before = EnchantmentHelper.getEnchantments(left);
        Map<Enchantment, Integer> after = EnchantmentHelper.getEnchantments(c.output);
        boolean higher = false;
        for (Map.Entry<Enchantment, Integer> e : before.entrySet()) {
            Integer now = after.get(e.getKey());
            if (now == null || now < e.getValue()) {
                return null;   // etwas verloren - nicht ueber den Ensorcellator
            }
            if (now > e.getValue()) {
                higher = true;
            }
        }
        return higher ? c : null;
    }

    @SuppressWarnings("unchecked")
    static EnchanterRecipe newRecipe(ItemStack primary, ItemStack secondary, ItemStack output, int experience, int energy) {
        try {
            if (recipeConstructor == null) {
                Constructor<?> ctor = EnchanterRecipe.class.getDeclaredConstructor(ItemStack.class, ItemStack.class,
                        ItemStack.class, int.class, int.class, EnchanterManager.Type.class);
                ctor.setAccessible(true);
                recipeConstructor = (Constructor<EnchanterRecipe>) ctor;
            }
            return recipeConstructor.newInstance(primary, secondary, output, experience, energy,
                    EnchanterManager.Type.STANDARD);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Arcane Ensorcellator: Rezept fuer zwei Buecher liess sich nicht anlegen.", e);
            return null;
        }
    }

    /** Fuer Tests: was im Speicher steht, vergessen. */
    static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    /** Fuer Tests und das Log: wie ein Buch aussieht. */
    static String describe(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return EnchantmentHelper.getEnchantments(stack) + " RepairCost=" + (tag == null ? 0 : tag.getInteger("RepairCost"));
    }
}
