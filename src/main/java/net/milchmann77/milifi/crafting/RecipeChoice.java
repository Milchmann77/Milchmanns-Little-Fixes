package net.milchmann77.milifi.crafting;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * Passen mehrere Crafting-Rezepte auf dieselben Zutaten (ein Kaktus allein:
 * Kaktussamen von Inspirations oder etwas anderes), nimmt Minecraft immer das
 * zuerst angemeldete. Mit dem Knopf unter dem Ergebnisfeld
 * (client/RecipeChoiceButton) waehlt jeder Spieler ein anderes - und milifi
 * merkt sich die Wahl je Spieler dauerhaft: Liegen dieselben Zutaten wieder im
 * Feld, kommt wieder sein Rezept, bis er weiterschaltet.
 *
 * Wie: CraftingManager.findMatchingRecipe sucht das erste passende Rezept; vor
 * jedem return dort steht ein Aufruf von adjust (core/CraftingManagerTransformer).
 * Gehoert das Craftingfeld einem Spieler, der fuer dieses erste Rezept ein
 * anderes gewaehlt hat, das ebenfalls passt, kommt das heraus. So rechnet
 * alles mit dem gewaehlten Rezept: das Ergebnisfeld, jedes weitere Item,
 * Shift-Klick und was im Feld zurueckbleibt (Eimer ...).
 *
 * Universal Tweaks' Crafting-Cache ersetzt findMatchingRecipe ganz (Mixin
 * @Overwrite - das laeuft nach den Transformern von milifi, der Haken dort ist
 * dann weg) und sucht in UTCraftingCache.findMatchingRecipe. Dort steht der
 * Haken deshalb auch (adjustAny). Der Cache gibt nicht immer das erste passende
 * Rezept zurueck, sondern zuerst das zuletzt gefundene, wenn es auch hier passt
 * - egal von welchem Feld. Fuer Felder eines Spielers sucht milifi deshalb
 * selbst das erste (firstMatching), einmal je Inhalt.
 *
 * Gemerkt wird je Spieler "erstes Rezept -> gewaehlte" (neueste zuerst) im
 * Spieler-NBT unter PlayerPersisted - das bleibt auch nach dem Tod.
 *
 * Fenster, die sich das Rezept selbst merken (ein Feld lastRecipe: FastWorkbench,
 * Tinkers' Crafting Station), fragen erst wieder, wenn es nicht mehr passt -
 * beim Weiterschalten setzt milifi dort das neue Rezept gleich mit.
 *
 * Wem ein Feld gehoert: beim Oeffnen eines Fensters mit Ergebnisfeld
 * (SlotCrafting), das 2x2-Feld beim Einloggen und nach dem Wiederbeleben, sonst
 * spaetestens nach einer halben Sekunde. Felder ohne Spieler (Autocrafter)
 * bleiben, wie sie waren.
 */
public final class RecipeChoice {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Unter diesem Schluessel im PlayerPersisted-NBT. */
    static final String NBT_KEY = "milifiRecipeChoices";
    /** So viele erste Rezepte merkt sich milifi je Spieler hoechstens. */
    static final int MAX_FIRSTS = 1000;
    /** ... und je erstem Rezept so viele gewaehlte (fuer verschiedene Zutaten). */
    static final int MAX_CHOSEN = 8;

    /** Wem ein Craftingfeld gehoert (nur Server). Schwach: geschlossene Fenster verschwinden von selbst. */
    private static final Map<InventoryCrafting, UUID> OWNERS =
            Collections.synchronizedMap(new WeakHashMap<InventoryCrafting, UUID>());

    /** Die Wahl der eingeloggten Spieler: erstes Rezept -> gewaehlte, neueste zuerst. */
    private static final Map<UUID, Map<ResourceLocation, List<ResourceLocation>>> CHOICES =
            new ConcurrentHashMap<UUID, Map<ResourceLocation, List<ResourceLocation>>>();

    /** Je Fensterklasse ihr Feld lastRecipe, falls sie eins hat. */
    private static final Map<Class<?>, Optional<Field>> LAST_RECIPE = new ConcurrentHashMap<Class<?>, Optional<Field>>();

    /** Je Craftingfeld eines Spielers das erste passende Rezept - und zu welchem Inhalt (fingerprint). */
    private static final Map<InventoryCrafting, First> FIRSTS =
            Collections.synchronizedMap(new WeakHashMap<InventoryCrafting, First>());

    private static Field craftMatrixField;
    private static boolean craftMatrixMissing;

    private RecipeChoice() {
    }

    // ------------------------------------------------------------------
    // Der Haken in CraftingManager.findMatchingRecipe
    // ------------------------------------------------------------------

    /**
     * Aus CraftingManager.findMatchingRecipe (core/CraftingManagerTransformer):
     * found ist das erste passende Rezept. Hat der Besitzer des Feldes fuer
     * dieses Rezept ein anderes gewaehlt, das auch passt, kommt das zurueck.
     */
    @Nullable
    public static IRecipe adjust(@Nullable IRecipe found, InventoryCrafting inv, World world) {
        if (found == null || inv == null || !Milchmann77ConfigHandler.craftingRecipeChoice) {
            return found;
        }
        UUID owner = OWNERS.get(inv);
        if (owner == null) {
            return found;
        }
        Map<ResourceLocation, List<ResourceLocation>> choices = CHOICES.get(owner);
        ResourceLocation first = found.getRegistryName();
        List<ResourceLocation> chosen = choices == null || first == null ? null : choices.get(first);
        if (chosen == null) {
            return found;
        }
        IRecipe recipe = chosen(chosen, found, inv, world);
        return recipe != null ? recipe : found;
    }

    /**
     * Aus UTCraftingCache.findMatchingRecipe (Universal Tweaks, siehe oben):
     * found ist irgendein passendes Rezept, nicht unbedingt das erste. Felder
     * eines Spielers bekommen seine Wahl oder sonst das erste passende Rezept -
     * immer dasselbe, wie ohne den Cache. Alle anderen bleiben beim Cache.
     */
    @Nullable
    public static IRecipe adjustAny(@Nullable IRecipe found, InventoryCrafting inv, World world) {
        if (found == null || inv == null || !Milchmann77ConfigHandler.craftingRecipeChoice) {
            return found;
        }
        UUID owner = OWNERS.get(inv);
        if (owner == null) {
            return found;
        }
        IRecipe first = firstMatching(found, inv, world);
        Map<ResourceLocation, List<ResourceLocation>> choices = CHOICES.get(owner);
        ResourceLocation key = first.getRegistryName();
        List<ResourceLocation> chosen = choices == null || key == null ? null : choices.get(key);
        IRecipe recipe = chosen == null ? null : chosen(chosen, first, inv, world);
        return recipe != null ? recipe : first;
    }

    /** Das erste gewaehlte Rezept, das auf das Feld passt (nicht first selbst) - oder null. */
    @Nullable
    private static IRecipe chosen(List<ResourceLocation> chosen, IRecipe first, InventoryCrafting inv, World world) {
        for (ResourceLocation id : chosen) {
            IRecipe recipe = CraftingManager.getRecipe(id);
            if (recipe != null && recipe != first && matches(recipe, inv, world)) {
                return recipe;
            }
        }
        return null;
    }

    /**
     * Das erste passende Rezept in Minecrafts Reihenfolge; found passt schon,
     * also kommt nur ein frueheres in Frage. Gemerkt je Feld und Inhalt: Beim
     * Herausnehmen (auch Shift-Klick) und fuer die Reste wird nicht neu gesucht.
     */
    static IRecipe firstMatching(IRecipe found, InventoryCrafting inv, World world) {
        long print = fingerprint(inv);
        First known = FIRSTS.get(inv);
        if (known != null && known.print == print && matches(known.recipe, inv, world)) {
            return known.recipe;
        }
        IRecipe first = found;
        for (IRecipe recipe : CraftingManager.REGISTRY) {
            if (recipe == found) {
                break;
            }
            if (matches(recipe, inv, world)) {
                first = recipe;
                break;
            }
        }
        FIRSTS.put(inv, new First(print, first));
        return first;
    }

    /** Was im Feld liegt, als Zahl - ohne die Mengen: die aendern an den passenden Rezepten nichts. */
    public static long fingerprint(InventoryCrafting inv) {
        long hash = 17;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            hash = hash * 31 + i;
            if (!stack.isEmpty()) {
                hash = hash * 31 + Item.getIdFromItem(stack.getItem());
                hash = hash * 31 + stack.getMetadata();
                hash = hash * 31 + (stack.getTagCompound() == null ? 0 : stack.getTagCompound().hashCode());
            }
        }
        return hash;
    }

    /** Das erste passende Rezept zu einem Inhalt des Feldes. */
    private static final class First {
        final long print;
        final IRecipe recipe;

        First(long print, IRecipe recipe) {
            this.print = print;
            this.recipe = recipe;
        }
    }

    // ------------------------------------------------------------------
    // Rezepte
    // ------------------------------------------------------------------

    /** Alle Rezepte, die auf das Feld passen - in der Reihenfolge, in der Minecraft sucht. */
    public static List<IRecipe> allMatching(InventoryCrafting inv, World world) {
        List<IRecipe> found = new ArrayList<IRecipe>(4);
        for (IRecipe recipe : CraftingManager.REGISTRY) {
            if (matches(recipe, inv, world)) {
                found.add(recipe);
            }
        }
        return found;
    }

    /** Passt das Rezept? Wirft ein Rezept dabei, zaehlt es nicht (Minecraft haette es oft gar nicht gefragt). */
    static boolean matches(IRecipe recipe, InventoryCrafting inv, World world) {
        try {
            return recipe.matches(inv, world);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Was das Rezept aus dem Feld macht - leer, wenn es dabei wirft. */
    public static ItemStack result(IRecipe recipe, InventoryCrafting inv) {
        try {
            ItemStack stack = recipe.getCraftingResult(inv);
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    /** Das Ergebnisfeld eines Fensters (das erste SlotCrafting) - null, wenn es keins hat. */
    @Nullable
    public static Slot resultSlot(@Nullable Container container) {
        if (container == null) {
            return null;
        }
        for (Slot slot : container.inventorySlots) {
            if (slot instanceof SlotCrafting) {
                return slot;
            }
        }
        return null;
    }

    /** Das Craftingfeld hinter einem Ergebnisfeld. */
    @Nullable
    public static InventoryCrafting craftMatrix(@Nullable Slot slot) {
        if (!(slot instanceof SlotCrafting) || craftMatrixMissing) {
            return null;
        }
        try {
            if (craftMatrixField == null) {
                craftMatrixField = ReflectionHelper.findField(SlotCrafting.class, "craftMatrix", "field_75239_a");
            }
            Object matrix = craftMatrixField.get(slot);
            return matrix instanceof InventoryCrafting ? (InventoryCrafting) matrix : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            craftMatrixMissing = true;
            LOG.warn("Rezeptwahl: Das Craftingfeld hinter dem Ergebnisfeld laesst sich nicht finden - der Knopf bleibt aus.", e);
            return null;
        }
    }

    /** Das Feld lastRecipe eines Fensters, das sich sein Rezept merkt - sonst null. */
    @Nullable
    static Field lastRecipeField(Container container) {
        return LAST_RECIPE.computeIfAbsent(container.getClass(), RecipeChoice::findLastRecipe).orElse(null);
    }

    private static Optional<Field> findLastRecipe(Class<?> type) {
        for (Class<?> c = type; c != null && c != Container.class && c != Object.class; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField("lastRecipe");
                if (IRecipe.class.isAssignableFrom(field.getType()) && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return Optional.of(field);
                }
            } catch (NoSuchFieldException e) {
                // dann weiter oben
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    @Nullable
    private static IRecipe lastRecipe(Container container) {
        Field field = lastRecipeField(container);
        try {
            Object value = field == null ? null : field.get(container);
            return value instanceof IRecipe ? (IRecipe) value : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static void setLastRecipe(Container container, @Nullable IRecipe recipe) {
        Field field = lastRecipeField(container);
        if (field != null) {
            try {
                field.set(container, recipe);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // dann rechnet das Fenster eben erst beim naechsten Mal neu
            }
        }
    }

    // ------------------------------------------------------------------
    // Weiterschalten (vom Knopf)
    // ------------------------------------------------------------------

    /** Vom Knopf im offenen Fenster: um step (1 oder -1) weiterschalten und es dem Spieler merken. */
    static void cycle(EntityPlayerMP player, int windowId, int step) {
        Container container = player.openContainer;
        if (!Milchmann77ConfigHandler.craftingRecipeChoice || container == null || container.windowId != windowId) {
            return;
        }
        Slot slot = resultSlot(container);
        InventoryCrafting inv = craftMatrix(slot);
        if (inv == null) {
            return;
        }
        OWNERS.put(inv, player.getUniqueID());
        List<IRecipe> all = allMatching(inv, player.world);
        if (all.size() < 2) {
            return;
        }
        IRecipe first = all.get(0);
        int index = all.indexOf(shown(container, slot, inv, all, player.world));
        IRecipe next = all.get(Math.floorMod(Math.max(index, 0) + step, all.size()));
        remember(player, first, next, all);
        setLastRecipe(container, next);
        container.onCraftMatrixChanged(inv);
        container.detectAndSendChanges();
    }

    /** Welches Rezept das Ergebnisfeld gerade zeigt. */
    private static IRecipe shown(Container container, Slot slot, InventoryCrafting inv, List<IRecipe> all, World world) {
        IRecipe current = lastRecipe(container);
        if (current == null || !all.contains(current)) {
            current = adjust(all.get(0), inv, world);
        }
        ItemStack stack = slot.getStack();
        if (!stack.isEmpty() && !ItemStack.areItemStacksEqual(result(current, inv), stack)) {
            List<ItemStack> outputs = new ArrayList<ItemStack>(all.size());
            for (IRecipe recipe : all) {
                outputs.add(result(recipe, inv));
            }
            int index = indexOf(outputs, stack);
            if (index >= 0) {
                return all.get(index);
            }
        }
        return current;
    }

    /**
     * Welches dieser Ergebnisse im Ergebnisfeld liegt: erst genau gleich, sonst
     * gleiches Item in gleicher Menge (NBT kann auf Client und Server leicht
     * abweichen). -1, wenn keins.
     */
    public static int indexOf(List<ItemStack> outputs, ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < outputs.size(); i++) {
            if (ItemStack.areItemStacksEqual(outputs.get(i), stack)) {
                return i;
            }
        }
        for (int i = 0; i < outputs.size(); i++) {
            ItemStack out = outputs.get(i);
            if (ItemStack.areItemsEqual(out, stack) && out.getCount() == stack.getCount()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Merkt sich: Bei diesen Zutaten (erstes Rezept first, passend all) will der
     * Spieler chosen. Ist chosen das erste, gilt wieder Minecrafts Reihenfolge.
     * Gewaehltes fuer andere Zutaten mit demselben ersten Rezept bleibt.
     */
    static void remember(EntityPlayer player, IRecipe first, IRecipe chosen, List<IRecipe> all) {
        ResourceLocation key = first.getRegistryName();
        ResourceLocation pick = chosen.getRegistryName();
        if (key == null || pick == null) {
            return;
        }
        Set<ResourceLocation> alternatives = new HashSet<ResourceLocation>();
        for (IRecipe recipe : all) {
            if (recipe.getRegistryName() != null) {
                alternatives.add(recipe.getRegistryName());
            }
        }
        Map<ResourceLocation, List<ResourceLocation>> choices = choices(player);
        synchronized (choices) {
            update(choices, key, chosen == first ? null : pick, alternatives);
            save(persisted(player), choices);
        }
    }

    /**
     * Die Wahl fuer das erste Rezept key: pick (null: wieder Minecrafts
     * Reihenfolge) vorne, davor Gewaehltes fuer dieselben Zutaten
     * (alternatives) raus, Gewaehltes fuer andere Zutaten bleibt dahinter. Der
     * Eintrag rueckt ans Ende (neuester); ueber MAX_FIRSTS fallen die aeltesten.
     */
    static void update(Map<ResourceLocation, List<ResourceLocation>> choices, ResourceLocation key,
                       @Nullable ResourceLocation pick, Set<ResourceLocation> alternatives) {
        List<ResourceLocation> old = choices.remove(key);
        List<ResourceLocation> list = new ArrayList<ResourceLocation>();
        if (pick != null) {
            list.add(pick);
        }
        if (old != null) {
            for (ResourceLocation id : old) {
                if (!alternatives.contains(id) && !list.contains(id) && list.size() < MAX_CHOSEN) {
                    list.add(id);
                }
            }
        }
        if (!list.isEmpty()) {
            choices.put(key, Collections.unmodifiableList(list));
        }
        Iterator<ResourceLocation> oldest = choices.keySet().iterator();
        while (choices.size() > MAX_FIRSTS && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
    }

    /** Die Wahl des Spielers - beim ersten Mal aus seinem NBT. */
    private static Map<ResourceLocation, List<ResourceLocation>> choices(EntityPlayer player) {
        Map<ResourceLocation, List<ResourceLocation>> choices = CHOICES.get(player.getUniqueID());
        if (choices == null) {
            choices = load(persisted(player));
            CHOICES.put(player.getUniqueID(), choices);
        }
        return choices;
    }

    // ------------------------------------------------------------------
    // Im Spieler-NBT
    // ------------------------------------------------------------------

    private static NBTTagCompound persisted(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG, Constants.NBT.TAG_COMPOUND)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    /** Die Wahl aus dem PlayerPersisted-NBT. */
    static Map<ResourceLocation, List<ResourceLocation>> load(NBTTagCompound persisted) {
        Map<ResourceLocation, List<ResourceLocation>> choices =
                Collections.synchronizedMap(new LinkedHashMap<ResourceLocation, List<ResourceLocation>>());
        NBTTagCompound tag = persisted.getCompoundTag(NBT_KEY);
        for (String first : tag.getKeySet()) {
            NBTTagList list = tag.getTagList(first, Constants.NBT.TAG_STRING);
            List<ResourceLocation> chosen = new ArrayList<ResourceLocation>();
            for (int i = 0; i < list.tagCount() && chosen.size() < MAX_CHOSEN; i++) {
                String id = list.getStringTagAt(i);
                if (!id.isEmpty()) {
                    chosen.add(new ResourceLocation(id));
                }
            }
            if (!chosen.isEmpty()) {
                choices.put(new ResourceLocation(first), Collections.unmodifiableList(chosen));
            }
        }
        return choices;
    }

    /** ... und wieder hinein. */
    static void save(NBTTagCompound persisted, Map<ResourceLocation, List<ResourceLocation>> choices) {
        NBTTagCompound tag = new NBTTagCompound();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : choices.entrySet()) {
            NBTTagList list = new NBTTagList();
            for (ResourceLocation id : entry.getValue()) {
                list.appendTag(new NBTTagString(id.toString()));
            }
            tag.setTag(entry.getKey().toString(), list);
        }
        persisted.setTag(NBT_KEY, tag);
    }

    // ------------------------------------------------------------------
    // Wem welches Feld gehoert
    // ------------------------------------------------------------------

    /**
     * Das Craftingfeld des Fensters gehoert jetzt dem Spieler. Ist es neu und
     * liegt schon etwas darin (Tinkers' Crafting Station), wird das Ergebnis mit
     * seiner Wahl neu berechnet.
     */
    static void own(@Nullable Container container, EntityPlayer player) {
        InventoryCrafting inv = craftMatrix(resultSlot(container));
        if (inv == null) {
            return;
        }
        UUID id = player.getUniqueID();
        UUID before = OWNERS.put(inv, id);
        if (id.equals(before) || inv.isEmpty()) {
            return;
        }
        Map<ResourceLocation, List<ResourceLocation>> choices = CHOICES.get(id);
        if (choices != null && !choices.isEmpty()) {
            setLastRecipe(container, null);
            container.onCraftMatrixChanged(inv);
        }
    }

    /** Server-Ereignisse; angemeldet in CommonProxy.init. */
    public static final class Events {

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            EntityPlayer player = event.player;
            if (player == null || player.world.isRemote) {
                return;
            }
            CHOICES.put(player.getUniqueID(), load(persisted(player)));
            own(player.inventoryContainer, player);
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.player != null && !event.player.world.isRemote) {
                CHOICES.remove(event.player.getUniqueID());
            }
        }

        /** Nach dem Tod oder der Rueckkehr aus dem End: ein neues Spielerobjekt mit neuem 2x2-Feld. */
        @SubscribeEvent
        public void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
            EntityPlayer player = event.getEntityPlayer();
            if (player != null && !player.world.isRemote) {
                own(player.inventoryContainer, player);
            }
        }

        @SubscribeEvent
        public void onOpen(PlayerContainerEvent.Open event) {
            EntityPlayer player = event.getEntityPlayer();
            if (player != null && !player.world.isRemote) {
                own(event.getContainer(), player);
            }
        }

        /** Fuer Fenster, die ohne PlayerContainerEvent aufgehen: alle 10 Ticks nachsehen. */
        @SubscribeEvent
        public void onTick(TickEvent.PlayerTickEvent event) {
            EntityPlayer player = event.player;
            if (event.phase == TickEvent.Phase.END && !player.world.isRemote && player.ticksExisted % 10 == 0) {
                own(player.openContainer, player);
            }
        }
    }
}
