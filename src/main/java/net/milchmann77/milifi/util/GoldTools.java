package net.milchmann77.milifi.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import javax.annotation.Nullable;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Gold als Werkstoff genau zwischen Eisen und Diamant, G = (E + D) / 2 - fuer alle Mods:
 *
 * - Gemeint ist jedes Item mit "gold" im Registry-Namen und einer Haltbarkeit: Werkzeuge, Waffen, Ruestung, Boegen,
 *   Scheren, Schilde, Meissel ...
 * - Eisen und Diamant sind die Items derselben Mod, die genauso heissen, nur mit "iron" und "diamond" statt "golden"
 *   oder "gold": minecraft:golden_sword -> iron_sword, diamond_sword; thermalfoundation:tool.hammer_gold ->
 *   tool.hammer_iron, tool.hammer_diamond. Beide brauchen eine Haltbarkeit, Ruestung denselben Platz am Koerper.
 * - Haltbarkeit: der Mittelwert, gerundet (Schwert, Spitzhacke ...: 250 und 1561 -> 906).
 * - Abbaustufe: die von Eisen, fuer jede Werkzeugart, die das Gold-Item hat. Erst ueber Forge (Item.setHarvestLevel);
 *   rechnet ein Item selbst (CoFH: Thermals Hammer, Bagger, Sichel), ueber dessen setHarvestLevel(int) oder sein Feld
 *   harvestLevel.
 * - Werte am Koerper - Schaden, Angriffstempo, Ruestung, Haerte und was Eisen und Diamant sonst beide haben: je Platz
 *   der Mittelwert. Die gibt ein Item nur ueber getAttributeModifiers heraus; deshalb laufen sie ueber
 *   attributeModifiers unten (core/GoldToolsTransformer, in ItemStack.getAttributeModifiers).
 * - Was bleibt: Abbaugeschwindigkeit und Verzauberbarkeit von Gold, dazu besondere Werte einzelner Mods (Pfeilschaden
 *   eines Bogens, Glueck einer Angel ...), die nicht ueber diese Wege laufen.
 * - Ohne Eisen und Diamant derselben Mod: Nutzt das Item Minecrafts Goldmaterial (ToolMaterial.GOLD oder
 *   ArmorMaterial.GOLD), gelten Minecrafts Werkzeuge bzw. Ruestung derselben Art als Mass - die Haltbarkeit im selben
 *   Verhaeltnis, die anderen Werte um denselben Abstand, die Abbaustufe die von Eisen. Sonst bleibt es, wie es ist,
 *   und steht im Log.
 *
 * Laeuft in postInit: milifi laedt nach allen anderen Mods (after:*), dann gibt es alle Items.
 */
public final class GoldTools {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static final EntityEquipmentSlot[] SLOTS = EntityEquipmentSlot.values();

    /** Abstand der Werte am Koerper je Gold-Item und Platz (EntityEquipmentSlot.ordinal) - leer bis postInit. */
    private static volatile Map<Item, Change[][]> changes = Collections.emptyMap();

    private GoldTools() {
    }

    public static void register() {
        if (!Milchmann77ConfigHandler.goldTools) {
            return;
        }
        apply(survey(ForgeRegistries.ITEMS, GoldTools::registered));
    }

    @Nullable
    private static Item registered(ResourceLocation name) {
        return ForgeRegistries.ITEMS.containsKey(name) ? ForgeRegistries.ITEMS.getValue(name) : null;
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Beim Spielen

    /**
     * Aus ItemStack.getAttributeModifiers (core/GoldToolsTransformer) statt item.getAttributeModifiers(slot, stack):
     * fuer Gold-Items die Werte zwischen Eisen und Diamant. Das Item liefert seine Werte wie immer; verschoben wird
     * eine Kopie - manche Mods geben jedes Mal dieselbe Map heraus. Stehen die Werte im Stack selbst (NBT
     * "AttributeModifiers"), fragt Minecraft das Item gar nicht - dann gelten diese.
     */
    public static Multimap<String, AttributeModifier> attributeModifiers(Item item, EntityEquipmentSlot slot,
            ItemStack stack) {
        Multimap<String, AttributeModifier> modifiers = item.getAttributeModifiers(slot, stack);
        Map<Item, Change[][]> table = changes;
        if (table.isEmpty() || modifiers == null || slot == null) {
            return modifiers;
        }
        Change[][] bySlot = table.get(item);
        Change[] list = bySlot == null ? null : bySlot[slot.ordinal()];
        return list == null ? modifiers : shift(modifiers, list);
    }

    /** Eine Kopie, jeder betroffene Wert um seinen Abstand verschoben; fehlt einer, kommt er dazu. */
    static Multimap<String, AttributeModifier> shift(Multimap<String, AttributeModifier> modifiers, Change[] list) {
        Multimap<String, AttributeModifier> result = HashMultimap.create();
        boolean[] done = new boolean[list.length];
        for (Map.Entry<String, AttributeModifier> entry : modifiers.entries()) {
            AttributeModifier modifier = entry.getValue();
            for (int i = 0; i < list.length && modifier != null; i++) {
                if (!done[i] && list[i].attribute.equals(entry.getKey())
                        && list[i].operation == modifier.getOperation()) {
                    modifier = new AttributeModifier(modifier.getID(), modifier.getName(),
                            modifier.getAmount() + list[i].delta, modifier.getOperation()).setSaved(modifier.isSaved());
                    done[i] = true;
                    break;
                }
            }
            result.put(entry.getKey(), modifier);
        }
        for (int i = 0; i < list.length; i++) {
            if (!done[i] && list[i].add) {
                result.put(list[i].attribute, new AttributeModifier(list[i].id, list[i].name, list[i].delta,
                        list[i].operation));
            }
        }
        return result;
    }

    /**
     * Ein Abstand: Attribut, Rechenart (0, 1, 2) und um wie viel. add = das Gold-Item hat den Wert gar nicht, Eisen
     * und Diamant schon - dann kommt er neu dazu, mit id und Namen des Eisen-Items (derselbe Platz, also keine
     * Doppelung).
     */
    static final class Change {
        final String attribute;
        final int operation;
        final double delta;
        final boolean add;
        final UUID id;
        final String name;

        Change(String attribute, int operation, double delta, boolean add, UUID id, String name) {
            this.attribute = attribute;
            this.operation = operation;
            this.delta = delta;
            this.add = add;
            this.id = id;
            this.name = name;
        }
    }

    // ----------------------------------------------------------------------------------------------------------------
    // In postInit: suchen ...

    /** Was mit einem Gold-Item geschieht - noch nichts davon angewandt. */
    static final class Plan {
        final Item item;
        final ResourceLocation name;
        /** Woran es sich misst, fuers Log. */
        final String measure;
        int oldMax;
        int newMax;
        /** Werkzeugart -> {Stufe bisher, Stufe neu}. */
        final Map<String, int[]> harvest = new LinkedHashMap<String, int[]>();
        final Change[][] changes = new Change[SLOTS.length][];
        /** Die Werte am Koerper vorher und nachher, fuers Log. */
        final List<String> notes = new ArrayList<String>();

        Plan(Item item, ResourceLocation name, String measure) {
            this.item = item;
            this.name = name;
            this.measure = measure;
        }

        boolean hasChanges() {
            for (Change[] list : changes) {
                if (list != null) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Alle Gold-Items: die mit Mass (plans) und die ohne (unmatched). */
    static final class Survey {
        final List<Plan> plans = new ArrayList<Plan>();
        final List<ResourceLocation> unmatched = new ArrayList<ResourceLocation>();
    }

    static Survey survey(Iterable<Item> items, Function<ResourceLocation, Item> lookup) {
        Survey survey = new Survey();
        for (Item item : items) {
            ResourceLocation name = item.getRegistryName();
            if (name == null || !name.getResourcePath().contains("gold")) {
                continue;
            }
            ItemStack stack = stackOf(item);
            int max = durability(item, stack);
            if (max <= 0) {
                continue;
            }
            try {
                Plan plan = plan(item, name, stack, max, lookup);
                if (plan == null) {
                    survey.unmatched.add(name);
                } else {
                    survey.plans.add(plan);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Gold: {} liess sich nicht einordnen ({}) - bleibt, wie es ist.", name, String.valueOf(e));
            }
        }
        return survey;
    }

    @Nullable
    static Plan plan(Item gold, ResourceLocation name, ItemStack stack, int max,
            Function<ResourceLocation, Item> lookup) {
        Item[] pair = siblings(gold, name, lookup);
        if (pair != null) {
            ItemStack iron = stackOf(pair[0]);
            ItemStack diamond = stackOf(pair[1]);
            Plan plan = new Plan(gold, name, pair[0].getRegistryName() + " und " + pair[1].getRegistryName());
            plan.oldMax = max;
            plan.newMax = (int) Math.round((durability(pair[0], iron) + durability(pair[1], diamond)) / 2.0D);
            for (String toolClass : toolClasses(gold, stack)) {
                harvest(plan, stack, toolClass, harvestLevel(pair[0], iron, toolClass));
            }
            modifiers(plan, stack, gold, stack, pair[0], iron, pair[1], diamond);
            return plan;
        }
        Item[] vanilla = vanilla(gold);
        if (vanilla == null) {
            return null;
        }
        ItemStack base = stackOf(vanilla[0]);
        ItemStack iron = stackOf(vanilla[1]);
        ItemStack diamond = stackOf(vanilla[2]);
        Plan plan = new Plan(gold, name, "Minecrafts " + vanilla[1].getRegistryName().getResourcePath() + " und "
                + vanilla[2].getRegistryName().getResourcePath());
        plan.oldMax = max;
        double mean = (durability(vanilla[1], iron) + durability(vanilla[2], diamond)) / 2.0D;
        plan.newMax = (int) Math.round(max * mean / durability(vanilla[0], base));
        if (!(gold instanceof ItemArmor)) {
            for (String toolClass : toolClasses(gold, stack)) {
                harvest(plan, stack, toolClass, Item.ToolMaterial.IRON.getHarvestLevel());
            }
        }
        modifiers(plan, stack, vanilla[0], base, vanilla[1], iron, vanilla[2], diamond);
        return plan;
    }

    /**
     * Eisen und Diamant derselben Mod: zuerst mit "golden" ersetzt, dann mit "gold". Beide muessen eine Haltbarkeit
     * haben, Ruestung muss auf denselben Platz gehoeren - sonst null.
     */
    @Nullable
    static Item[] siblings(Item gold, ResourceLocation name, Function<ResourceLocation, Item> lookup) {
        String path = name.getResourcePath();
        for (String word : new String[] {"golden", "gold"}) {
            if (!path.contains(word)) {
                continue;
            }
            Item iron = lookup.apply(new ResourceLocation(name.getResourceDomain(), path.replace(word, "iron")));
            Item diamond = lookup.apply(new ResourceLocation(name.getResourceDomain(), path.replace(word, "diamond")));
            if (fits(gold, iron) && fits(gold, diamond)) {
                return new Item[] {iron, diamond};
            }
        }
        return null;
    }

    private static boolean fits(Item gold, @Nullable Item other) {
        if (other == null || other == gold || durability(other, stackOf(other)) <= 0) {
            return false;
        }
        if (gold instanceof ItemArmor) {
            return other instanceof ItemArmor && ((ItemArmor) other).armorType == ((ItemArmor) gold).armorType;
        }
        return true;
    }

    /**
     * Ohne Eisen und Diamant derselben Mod: Minecrafts Gold-, Eisen- und Diamant-Gegenstand derselben Art, wenn das
     * Item Minecrafts Goldmaterial nutzt - sonst null. Andere Werkzeuge als Axt, Schaufel, Hacke messen sich an der
     * Spitzhacke.
     */
    @Nullable
    static Item[] vanilla(Item gold) {
        if (gold instanceof ItemArmor) {
            ItemArmor armor = (ItemArmor) gold;
            if (armor.getArmorMaterial() != ItemArmor.ArmorMaterial.GOLD) {
                return null;
            }
            if (armor.armorType == EntityEquipmentSlot.HEAD) {
                return new Item[] {Items.GOLDEN_HELMET, Items.IRON_HELMET, Items.DIAMOND_HELMET};
            } else if (armor.armorType == EntityEquipmentSlot.CHEST) {
                return new Item[] {Items.GOLDEN_CHESTPLATE, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE};
            } else if (armor.armorType == EntityEquipmentSlot.LEGS) {
                return new Item[] {Items.GOLDEN_LEGGINGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS};
            } else if (armor.armorType == EntityEquipmentSlot.FEET) {
                return new Item[] {Items.GOLDEN_BOOTS, Items.IRON_BOOTS, Items.DIAMOND_BOOTS};
            }
            return null;
        }
        if (gold instanceof ItemSword) {
            return isGold(((ItemSword) gold).getToolMaterialName())
                    ? new Item[] {Items.GOLDEN_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD} : null;
        }
        if (gold instanceof ItemHoe) {
            return isGold(((ItemHoe) gold).getMaterialName())
                    ? new Item[] {Items.GOLDEN_HOE, Items.IRON_HOE, Items.DIAMOND_HOE} : null;
        }
        if (gold instanceof ItemTool && isGold(((ItemTool) gold).getToolMaterialName())) {
            if (gold instanceof ItemAxe) {
                return new Item[] {Items.GOLDEN_AXE, Items.IRON_AXE, Items.DIAMOND_AXE};
            } else if (gold instanceof ItemSpade) {
                return new Item[] {Items.GOLDEN_SHOVEL, Items.IRON_SHOVEL, Items.DIAMOND_SHOVEL};
            }
            return new Item[] {Items.GOLDEN_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE};
        }
        return null;
    }

    private static boolean isGold(@Nullable String material) {
        return Item.ToolMaterial.GOLD.name().equals(material);
    }

    /** Die Abbaustufe fuer diese Werkzeugart soll level sein (nur, wenn es eine gibt und sie anders ist). */
    private static void harvest(Plan plan, ItemStack stack, String toolClass, int level) {
        int now = harvestLevel(plan.item, stack, toolClass);
        if (level >= 0 && now != level) {
            plan.harvest.put(toolClass, new int[] {now, level});
        }
    }

    /**
     * Die Werte am Koerper, je Platz: Fuer jedes Attribut mit Rechenart, das Eisen und Diamant beide haben, das Ziel
     * (E + D) / 2 und der Abstand zum Massstab base - bei Gegenstuecken derselben Mod ist das das Gold-Item selbst,
     * sonst Minecrafts Gold-Gegenstand. Fehlt der Wert dem Gold-Item: bei eigenen Gegenstuecken kommt er dazu, mit
     * Minecrafts Mass nicht (dann ist unklar, was er waere); ebenso, wenn er Minecrafts Gold-Gegenstand fehlt.
     */
    private static void modifiers(Plan plan, ItemStack stack, Item base, ItemStack baseStack, Item iron,
            ItemStack ironStack, Item diamond, ItemStack diamondStack) {
        boolean own = base == plan.item;
        for (EntityEquipmentSlot slot : SLOTS) {
            Multimap<String, AttributeModifier> gold = modifiersOf(plan.item, slot, stack);
            Multimap<String, AttributeModifier> ironMap = modifiersOf(iron, slot, ironStack);
            Map<Key, Double> mine = sums(gold);
            Map<Key, Double> measure = own ? mine : sums(modifiersOf(base, slot, baseStack));
            Map<Key, Double> e = sums(ironMap);
            Map<Key, Double> d = sums(modifiersOf(diamond, slot, diamondStack));
            List<Change> list = new ArrayList<Change>();
            for (Map.Entry<Key, Double> entry : e.entrySet()) {
                Key key = entry.getKey();
                Double other = d.get(key);
                if (other == null) {
                    continue;
                }
                double target = (entry.getValue() + other) / 2.0D;
                Double have = measure.get(key);
                if (have == null && !own) {
                    continue;
                }
                double delta = target - (have == null ? 0.0D : have);
                if (Math.abs(delta) < 1.0E-9D) {
                    continue;
                }
                AttributeModifier template = first(gold, key);
                boolean add = template == null;
                if (add) {
                    if (!own) {
                        continue;
                    }
                    template = first(ironMap, key);
                }
                list.add(new Change(key.attribute, key.operation, delta, add, template.getID(), template.getName()));
                Double before = mine.get(key);
                double from = before == null ? 0.0D : before;
                plan.notes.add(shortName(key.attribute) + " " + number(from) + " -> " + number(from + delta)
                        + (slot == EntityEquipmentSlot.MAINHAND ? "" : " (" + slot.getName() + ")"));
            }
            if (!list.isEmpty()) {
                plan.changes[slot.ordinal()] = list.toArray(new Change[list.size()]);
            }
        }
    }

    /** Attribut und Rechenart - danach werden Werte verglichen. */
    static final class Key {
        final String attribute;
        final int operation;

        Key(String attribute, int operation) {
            this.attribute = attribute;
            this.operation = operation;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key && ((Key) o).operation == operation && ((Key) o).attribute.equals(attribute);
        }

        @Override
        public int hashCode() {
            return attribute.hashCode() * 31 + operation;
        }
    }

    private static Map<Key, Double> sums(Multimap<String, AttributeModifier> modifiers) {
        Map<Key, Double> sums = new LinkedHashMap<Key, Double>();
        for (Map.Entry<String, AttributeModifier> entry : modifiers.entries()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            Key key = new Key(entry.getKey(), entry.getValue().getOperation());
            Double sum = sums.get(key);
            sums.put(key, (sum == null ? 0.0D : sum) + entry.getValue().getAmount());
        }
        return sums;
    }

    @Nullable
    private static AttributeModifier first(Multimap<String, AttributeModifier> modifiers, Key key) {
        for (AttributeModifier modifier : modifiers.get(key.attribute)) {
            if (modifier != null && modifier.getOperation() == key.operation) {
                return modifier;
            }
        }
        return null;
    }

    // ----------------------------------------------------------------------------------------------------------------
    // ... und anwenden

    static void apply(Survey survey) {
        Map<Item, Change[][]> table = new IdentityHashMap<Item, Change[][]>();
        int changed = 0;
        for (Plan plan : survey.plans) {
            List<String> parts = new ArrayList<String>();
            if (plan.newMax > 0 && plan.newMax != plan.oldMax) {
                int field = plan.item.getMaxDamage();
                plan.item.setMaxDamage(plan.newMax);
                int now = durability(plan.item, stackOf(plan.item));
                if (now == plan.newMax) {
                    parts.add("Haltbarkeit " + plan.oldMax + " -> " + plan.newMax);
                } else {
                    plan.item.setMaxDamage(field);
                    LOG.warn("Gold: {} rechnet seine Haltbarkeit selbst - bleibt bei {}.", plan.name, now);
                }
            }
            for (Map.Entry<String, int[]> entry : plan.harvest.entrySet()) {
                int[] levels = entry.getValue();
                if (setHarvestLevel(plan.item, entry.getKey(), levels[1])) {
                    parts.add("Abbaustufe " + entry.getKey() + " " + levels[0] + " -> " + levels[1]);
                } else {
                    LOG.warn("Gold: {} - die Abbaustufe fuer {} liess sich nicht aendern, bleibt {}.", plan.name,
                            entry.getKey(), levels[0]);
                }
            }
            if (plan.hasChanges()) {
                table.put(plan.item, plan.changes);
                parts.addAll(plan.notes);
            }
            if (!parts.isEmpty()) {
                changed++;
                LOG.info("Gold: {} zwischen {} - {}", plan.name, plan.measure, String.join(", ", parts));
            }
        }
        changes = table.isEmpty() ? Collections.<Item, Change[][]>emptyMap() : table;
        LOG.info("Gold: {} Gegenstaende zwischen Eisen und Diamant gesetzt - Abbaugeschwindigkeit und "
                + "Verzauberbarkeit bleiben die von Gold.", changed);
        if (!survey.unmatched.isEmpty()) {
            List<String> names = new ArrayList<String>();
            for (ResourceLocation name : survey.unmatched) {
                names.add(name.toString());
            }
            LOG.info("Gold: ohne Gegenstuecke aus Eisen und Diamant, bleiben, wie sie sind: {}",
                    String.join(", ", names));
        }
        if (!table.isEmpty() && !hooked(table)) {
            LOG.warn("Gold: ItemStack.getAttributeModifiers ist nicht angepasst (core/GoldToolsTransformer) - "
                    + "Schaden, Angriffstempo und Ruestung bleiben die von Gold.");
        }
    }

    /** Kommen die Werte auch ueber ItemStack.getAttributeModifiers an? Sonst fehlt der Einschub dort. */
    static boolean hooked(Map<Item, Change[][]> table) {
        for (Map.Entry<Item, Change[][]> entry : table.entrySet()) {
            for (EntityEquipmentSlot slot : SLOTS) {
                Change[] list = entry.getValue()[slot.ordinal()];
                if (list == null) {
                    continue;
                }
                ItemStack stack = stackOf(entry.getKey());
                Key key = new Key(list[0].attribute, list[0].operation);
                Double direct = sums(modifiersOf(entry.getKey(), slot, stack)).get(key);
                Double seen = sums(stack.getAttributeModifiers(slot)).get(key);
                double expected = (direct == null ? 0.0D : direct) + list[0].delta;
                return seen != null && Math.abs(seen - expected) < 1.0E-6D;
            }
        }
        return true;
    }

    /**
     * Die Abbaustufe setzen und nachsehen, ob das Item sie auch meldet: erst Forge (Item.setHarvestLevel), dann eine
     * eigene Methode setHarvestLevel(int) (CoFH), dann ein eigenes Feld harvestLevel.
     */
    static boolean setHarvestLevel(Item item, String toolClass, int level) {
        ItemStack stack = stackOf(item);
        item.setHarvestLevel(toolClass, level);
        if (harvestLevel(item, stack, toolClass) == level) {
            return true;
        }
        try {
            Method method = item.getClass().getMethod("setHarvestLevel", int.class);
            method.invoke(item, level);
            if (harvestLevel(item, stack, toolClass) == level) {
                return true;
            }
        } catch (NoSuchMethodException e) {
            // keine eigene Methode - weiter mit dem Feld
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("Gold: setHarvestLevel(int) von {} schlug fehl: {}", item.getRegistryName(), e);
        }
        for (Class<?> type = item.getClass(); type != null && type != Item.class; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("harvestLevel");
                if (field.getType() != int.class || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                field.setInt(item, level);
                return harvestLevel(item, stack, toolClass) == level;
            } catch (NoSuchFieldException e) {
                // weiter in der Oberklasse
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Abfragen, die bei fremden Items auch scheitern duerfen

    private static ItemStack stackOf(Item item) {
        try {
            return new ItemStack(item);
        } catch (RuntimeException | LinkageError e) {
            return ItemStack.EMPTY;
        }
    }

    /** Die Haltbarkeit, 0 = keine (auch fuer Items mit Unterarten, die sich stapeln). */
    static int durability(Item item, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        try {
            if (item.getHasSubtypes() && item.getItemStackLimit(stack) > 1) {
                return 0;
            }
            return item.getMaxDamage(stack);
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static Set<String> toolClasses(Item item, ItemStack stack) {
        try {
            Set<String> classes = item.getToolClasses(stack);
            return classes == null ? Collections.<String>emptySet() : new LinkedHashSet<String>(classes);
        } catch (RuntimeException | LinkageError e) {
            return Collections.emptySet();
        }
    }

    static int harvestLevel(Item item, ItemStack stack, String toolClass) {
        try {
            return item.getHarvestLevel(stack, toolClass, null, null);
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    private static Multimap<String, AttributeModifier> modifiersOf(Item item, EntityEquipmentSlot slot,
            ItemStack stack) {
        try {
            Multimap<String, AttributeModifier> modifiers = item.getAttributeModifiers(slot, stack);
            return modifiers == null ? ImmutableMultimap.<String, AttributeModifier>of() : modifiers;
        } catch (RuntimeException | LinkageError e) {
            return ImmutableMultimap.of();
        }
    }

    private static String shortName(String attribute) {
        return attribute.startsWith("generic.") ? attribute.substring("generic.".length()) : attribute;
    }

    private static String number(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        text = text.contains(".") ? text.replaceAll("0+$", "") : text;
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }
}
