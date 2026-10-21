package net.milchmann77.milifi.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.needs.MatchSpec;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.common.Loader;

/**
 * Jedes Lebensmittel laesst sich in IndustrialCrafts Canning Machine in
 * Konservendosen abfuellen: je Hungerpunkt geht eine leere Dose hinein und
 * kommt eine gefuellte heraus. Ein Brot (5 Hungerpunkte) fuellt also 5 Dosen.
 *
 * Gesucht wird, wenn alle Mods ihre Items angelegt haben (postInit), in der
 * ganzen Item-Liste: jedes ItemFood weiss selbst, wie viele Hungerpunkte es
 * bringt, und zwar fuer jede seiner Sorten einzeln - roher Kabeljau und
 * Kugelfisch sind dasselbe Item. Ob ein Lebensmittel schadet, spielt keine
 * Rolle; auch ein Spinnenauge fuellt seine 2 Dosen.
 *
 * Was schon ein Abfuell-Rezept hat, bleibt, wie es ist. IC2 bringt fuer 20
 * Vanilla-Lebensmittel eigene mit, teils mit anderen Mengen (Karotte 4) und
 * fuer verrottetes Fleisch und giftige Kartoffeln mit Absicht sparsam: 2 Stueck
 * fuer eine Dose. Was andere Mods schon angelegt haben, ebenso.
 *
 * IC2 wird nur ueber Reflection angesprochen - gebaut wird ohne die Mod, und
 * ohne IC2 passiert hier gar nichts.
 */
public final class FoodCanning {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Mehr leere Dosen passen nicht in den Schacht der Maschine. */
    static final int MAX_CANS = 64;

    private FoodCanning() {
    }

    /** Ein Lebensmittel - genau eine Sorte - und wie viele Dosen es fuellt. */
    static final class Food {

        final ItemStack stack;
        final int cans;

        Food(ItemStack stack, int cans) {
            this.stack = stack;
            this.cans = cans;
        }
    }

    /** Was bei der Suche und beim Anlegen herauskam - fuer die Zeile im Log. */
    static final class Counts {
        int added;
        int kept;
        int excepted;
        int tooMany;
    }

    /** Nach dem Laden aller Mods aufrufen. */
    public static void register() {
        if (!Milchmann77ConfigHandler.canAnyFood || !Loader.isModLoaded("ic2")) {
            return;
        }
        Ic2 ic2;
        try {
            ic2 = Ic2.connect();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Konserven: IC2 ist da, aber seine Rezepte sind nicht erreichbar - "
                    + "keine neuen Abfuell-Rezepte. ({})", String.valueOf(e));
            return;
        }
        Counts counts = new Counts();
        List<Food> foods = findFoods(exceptions(), counts);
        try {
            addAll(ic2, foods, counts);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Konserven: Abbruch nach {} neuen Rezepten. ({})", counts.added, String.valueOf(cause(e)));
            return;
        }
        LOG.info("Konserven: {} Lebensmittel lassen sich jetzt abfuellen, {} hatten schon ein Rezept "
                + "und bleiben so, {} ausgenommen, {} braeuchten mehr als {} Dosen.",
                counts.added, counts.kept, counts.excepted, counts.tooMany, MAX_CANS);
    }

    /**
     * Alle Lebensmittel mit ihren Hungerpunkten, jede Sorte fuer sich. Was
     * nicht satt macht, fehlt; Ausnahmen und zu Grosses fehlen auch, werden
     * aber mitgezaehlt.
     */
    static List<Food> findFoods(List<MatchSpec> exceptions, Counts counts) {
        List<Food> foods = new ArrayList<Food>();
        Set<String> seen = new HashSet<String>();
        for (Item item : Item.REGISTRY) {
            if (!(item instanceof ItemFood)) {
                continue;
            }
            ItemFood food = (ItemFood) item;
            for (ItemStack stack : variants(item)) {
                if (!seen.add(String.valueOf(item.getRegistryName()) + "@" + stack.getMetadata()
                        + String.valueOf(stack.getTagCompound()))) {
                    continue;
                }
                int points;
                try {
                    points = food.getHealAmount(stack);
                } catch (RuntimeException e) {
                    continue;   // eine Mod, die sich ohne Spieler nicht fragen laesst
                }
                if (points <= 0) {
                    continue;
                }
                if (excepted(stack, exceptions)) {
                    counts.excepted++;
                    continue;
                }
                if (points > MAX_CANS) {
                    counts.tooMany++;
                    continue;
                }
                ItemStack one = stack.copy();
                one.setCount(1);
                foods.add(new Food(one, points));
            }
        }
        return foods;
    }

    /**
     * Alle Sorten eines Items, wie sie im Kreativ-Inventar stehen. Hat es dort
     * keinen Platz, nur die Grundsorte.
     */
    static List<ItemStack> variants(Item item) {
        NonNullList<ItemStack> list = NonNullList.create();
        try {
            item.getSubItems(CreativeTabs.SEARCH, list);
        } catch (RuntimeException | LinkageError e) {
            list.clear();
        }
        List<ItemStack> own = new ArrayList<ItemStack>();
        for (ItemStack stack : list) {
            if (!stack.isEmpty() && stack.getItem() == item) {
                own.add(stack);
            }
        }
        if (own.isEmpty()) {
            own.add(new ItemStack(item));
        }
        return own;
    }

    /**
     * Legt die Rezepte an. Was schon eines hat, bleibt, wie es ist - auch wenn
     * IC2 erst beim Anlegen merkt, dass es sich mit einem vorhandenen beisst.
     */
    static void addAll(Ic2 ic2, List<Food> foods, Counts counts) throws ReflectiveOperationException {
        List<Object> existing = ic2.existingInputs();
        for (Food food : foods) {
            if (ic2.hasRecipe(existing, food.stack) || !ic2.add(food.stack, food.cans)) {
                counts.kept++;
            } else {
                counts.added++;
            }
        }
    }

    private static boolean excepted(ItemStack stack, List<MatchSpec> exceptions) {
        for (MatchSpec spec : exceptions) {
            if (spec.matches(stack)) {
                return true;
            }
        }
        return false;
    }

    /** Die Ausnahmen aus der Config. */
    static List<MatchSpec> exceptions() {
        String[] lines = Milchmann77ConfigHandler.canFoodExceptions;
        if (lines == null || lines.length == 0) {
            return Collections.emptyList();
        }
        List<MatchSpec> specs = new ArrayList<MatchSpec>();
        for (String line : lines) {
            if (line == null || line.trim().isEmpty() || line.trim().startsWith("#")) {
                continue;
            }
            MatchSpec spec = MatchSpec.parse(line);
            if (spec == null) {
                LOG.warn("Konserven: Ausnahme \"{}\" nicht lesbar - uebersprungen.", line);
            } else {
                specs.add(spec);
            }
        }
        return specs;
    }

    private static Throwable cause(Throwable e) {
        return e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
    }

    /**
     * IC2s Rezept-Schnittstelle, ueber Reflection:
     * Recipes.cannerBottle ist die Abfuell-Liste der Canning Machine,
     * Recipes.inputFactory baut die Eingaben, IC2Items kennt die Dosen.
     */
    static final class Ic2 {

        private final Object canner;
        private final Object inputs;
        private final Method forStack;
        private final Method addRecipe;
        private final Method getRecipes;
        private final Method getInput;
        private final Method matches;
        final ItemStack emptyCan;
        final ItemStack filledCan;

        private Ic2(Object canner, Object inputs, Method forStack, Method addRecipe, Method getRecipes,
                    Method getInput, Method matches, ItemStack emptyCan, ItemStack filledCan) {
            this.canner = canner;
            this.inputs = inputs;
            this.forStack = forStack;
            this.addRecipe = addRecipe;
            this.getRecipes = getRecipes;
            this.getInput = getInput;
            this.matches = matches;
            this.emptyCan = emptyCan;
            this.filledCan = filledCan;
        }

        static Ic2 connect() throws ReflectiveOperationException {
            Class<?> recipes = Class.forName("ic2.api.recipe.Recipes");
            Object canner = recipes.getField("cannerBottle").get(null);
            Object inputs = recipes.getField("inputFactory").get(null);
            if (canner == null || inputs == null) {
                throw new IllegalStateException("Recipes.cannerBottle oder inputFactory ist leer");
            }
            Class<?> input = Class.forName("ic2.api.recipe.IRecipeInput");
            Method forStack = Class.forName("ic2.api.recipe.IRecipeInputFactory")
                    .getMethod("forStack", ItemStack.class, int.class);
            Method addRecipe = Class.forName("ic2.api.recipe.ICannerBottleRecipeManager")
                    .getMethod("addRecipe", input, input, ItemStack.class, boolean.class);
            Method getRecipes = Class.forName("ic2.api.recipe.IMachineRecipeManager").getMethod("getRecipes");
            Method getInput = Class.forName("ic2.api.recipe.MachineRecipe").getMethod("getInput");
            Method matches = Class.forName("ic2.api.recipe.ICannerBottleRecipeManager$Input")
                    .getMethod("matches", ItemStack.class, ItemStack.class);

            Method getItem = Class.forName("ic2.api.item.IC2Items").getMethod("getItem", String.class, String.class);
            ItemStack emptyCan = (ItemStack) getItem.invoke(null, "crafting", "tin_can");
            ItemStack filledCan = (ItemStack) getItem.invoke(null, "filled_tin_can", null);
            if (emptyCan == null || emptyCan.isEmpty() || filledCan == null || filledCan.isEmpty()) {
                throw new IllegalStateException("leere oder gefuellte Dose nicht gefunden");
            }
            emptyCan = emptyCan.copy();
            emptyCan.setCount(1);
            return new Ic2(canner, inputs, forStack, addRecipe, getRecipes, getInput, matches,
                    emptyCan, filledCan.copy());
        }

        /** Die Eingaben aller Abfuell-Rezepte, die es schon gibt - vor dem Anlegen gemerkt. */
        List<Object> existingInputs() throws ReflectiveOperationException {
            List<Object> list = new ArrayList<Object>();
            Object recipes;
            try {
                recipes = this.getRecipes.invoke(this.canner);
            } catch (InvocationTargetException e) {
                return list;   // nicht aufzaehlbar - dann prueft IC2 selbst beim Anlegen
            }
            if (recipes instanceof Iterable) {
                for (Object recipe : (Iterable<?>) recipes) {
                    list.add(this.getInput.invoke(recipe));
                }
            }
            return list;
        }

        /** Gibt es fuer dieses Lebensmittel in einer leeren Dose schon ein Rezept? */
        boolean hasRecipe(List<Object> existing, ItemStack food) throws ReflectiveOperationException {
            for (Object input : existing) {
                if (Boolean.TRUE.equals(this.matches.invoke(input, this.emptyCan, food))) {
                    return true;
                }
            }
            return false;
        }

        /** So viele leere Dosen und das Lebensmittel hinein, so viele gefuellte heraus. */
        boolean add(ItemStack food, int cans) throws ReflectiveOperationException {
            Object container = this.forStack.invoke(this.inputs, this.emptyCan, cans);
            Object fill = this.forStack.invoke(this.inputs, food, 1);
            ItemStack output = this.filledCan.copy();
            output.setCount(cans);
            return Boolean.TRUE.equals(this.addRecipe.invoke(this.canner, container, fill, output, Boolean.FALSE));
        }
    }
}
