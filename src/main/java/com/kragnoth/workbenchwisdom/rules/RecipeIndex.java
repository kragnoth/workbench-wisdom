package com.kragnoth.workbenchwisdom.rules;

import java.util.Collection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import com.kragnoth.workbenchwisdom.recipe.BackToBlockRecipe;
import com.kragnoth.workbenchwisdom.recipe.FamilyCutRecipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.level.Level;

/**
 * What the loaded recipes say about how things are made, worked out once per recipe set (each reload makes a new
 * {@link RecipeManager}, so the cache follows it) and on each side separately.
 * <ul>
 *   <li><b>Single-material sources:</b> every stonecutter recipe, and every crafting recipe whose ingredients are all
 *       the same one item, as "{@code inputs} of this make {@code outputs} of that".</li>
 *   <li>Crafting recipes by result, for how much of a material a piece of gear took.</li>
 *   <li>Smithing transforms: what they add, and which upgrades they already do.</li>
 *   <li>Which stonecutter cuts exist without Workbench Wisdom, so its family cuts never double one.</li>
 * </ul>
 * Recipes Workbench Wisdom adds back to the crafting table (slabs to blocks) aren't sources: they'd make every block
 * "made from slabs".
 */
public final class RecipeIndex {
    /** {@code inputs} of {@code input} make {@code outputs} of the item; {@code cut}: at the stonecutter. */
    public record Source(Item input, int inputs, int outputs, boolean cut) {
        public double cost() {
            return inputs / (double) outputs;
        }
    }

    private record Pair(Item from, Item to) {}

    private static final Map<Object, RecipeIndex> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * 26.1.2: recipes live on the server. The server reads its RecipeManager; a client reads the crafting,
     * stonecutting and smithing recipes the server syncs for this ({@link ClientRecipes}).
     */
    public static RecipeIndex of(Level level) {
        if (level instanceof ServerLevel sl) {
            RecipeManager m = sl.recipeAccess();
            return CACHE.computeIfAbsent(m, k -> new RecipeIndex(m.getRecipes(), level));
        }
        RecipeMap map = ClientRecipes.map();
        return CACHE.computeIfAbsent(map, k -> new RecipeIndex(map.values(), level));
    }

    /** What the client got from the server (set from RecipesReceivedEvent, see WorkbenchWisdom). */
    public static final class ClientRecipes {
        private static RecipeMap map = RecipeMap.EMPTY;

        public static RecipeMap map() {
            return map;
        }

        public static void set(RecipeMap m) {
            map = m;
        }
    }

    /** Every recipe of one type: the server's, or what the client was sent (26.1.2: no getAllRecipesFor). */
    @SuppressWarnings("unchecked")
    public static <T extends Recipe<?>> List<RecipeHolder<T>> recipes(Level level, RecipeType<T> type) {
        Collection<RecipeHolder<?>> all = level instanceof ServerLevel sl ? sl.recipeAccess().getRecipes() : ClientRecipes.map().values();
        List<RecipeHolder<T>> out = new ArrayList<>();
        for (RecipeHolder<?> h : all) {
            if (h.value().getType() == type) {
                out.add((RecipeHolder<T>) h);
            }
        }
        return out;
    }

    /** Item stacks an ingredient accepts (26.1.2: ingredients are holder sets). */
    public static ItemStack[] stacks(@org.jspecify.annotations.Nullable Ingredient i) {
        return i == null ? new ItemStack[0] : i.items().map(ItemStack::new).toArray(ItemStack[]::new);
    }

    /** A recipe's ingredients, empty slots left out (26.1.2: from its placement info). */
    static List<Ingredient> ingredients(Recipe<?> r) {
        PlacementInfo p = r.placementInfo();
        return p.isImpossibleToPlace() ? List.of() : p.ingredients();
    }

    /** What a recipe shows as its result (26.1.2: recipes have no getResultItem; read the display). */
    static ItemStack result(Recipe<?> r, ContextMap ctx) {
        for (RecipeDisplay d : r.display()) {
            ItemStack s = d.result().resolveForFirstStack(ctx);
            if (!s.isEmpty()) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private final Map<Item, List<Source>> sources = new HashMap<>();
    /** Workbench Wisdom's own cuts: not what an item is "made of" (they follow names), but they do make it cheaper. */
    private final Map<Item, List<Source>> familyCuts = new HashMap<>();
    private final Map<Item, List<CraftingRecipe>> craftedBy = new HashMap<>();
    private final List<RecipeHolder<CraftingRecipe>> crafting = new ArrayList<>();
    private final Set<Pair> realCuts = new HashSet<>();
    private final Map<Item, Ingredient> smithingAdds = new HashMap<>();
    private final Set<Pair> smithingMakes = new HashSet<>();

    @SuppressWarnings("unchecked")
    private RecipeIndex(Collection<RecipeHolder<?>> recipes, Level level) {
        ContextMap ra = SlotDisplayContext.fromLevel(level);
        for (RecipeHolder<?> h : recipes) {
            try {
                if (h.value() instanceof SingleItemRecipe cut && cut.getType() == net.minecraft.world.item.crafting.RecipeType.STONECUTTING) {
                    ItemStack result = result(cut, ra);
                    Ingredient in = cut.input();
                    if (!(cut instanceof FamilyCutRecipe)) {
                        for (ItemStack s : stacks(in)) {
                            realCuts.add(new Pair(s.getItem(), result.getItem()));
                        }
                    }
                    if (cut instanceof FamilyCutRecipe family) {
                        familyCuts.computeIfAbsent(result.getItem(), k -> new ArrayList<>())
                                .add(new Source(family.inputItem(), 1, result.getCount(), true));
                    }
                    Item single = cut instanceof FamilyCutRecipe ? null : single(in); // those follow names, not recipes
                    if (single != null && !result.isEmpty() && single != result.getItem()) {
                        add(result.getItem(), new Source(single, 1, result.getCount(), true));
                    }
                } else if (h.value() instanceof CraftingRecipe c && !(c instanceof BackToBlockRecipe)) {
                    crafting.add((RecipeHolder<CraftingRecipe>) h);
                    ItemStack result = c.isSpecial() ? ItemStack.EMPTY : result(c, ra);
                    if (result.isEmpty()) {
                        continue;
                    }
                    craftedBy.computeIfAbsent(result.getItem(), k -> new ArrayList<>()).add(c);
                    Item same = null;
                    int count = 0;
                    for (Ingredient i : ingredients(c)) {
                        Item one = single(i);
                        if (one == null || (same != null && one != same)) {
                            same = null;
                            count = 0;
                            break;
                        }
                        same = one;
                        count++;
                    }
                    if (same != null && same != result.getItem()) {
                        add(result.getItem(), new Source(same, count, result.getCount(), false));
                    }
                } else if (h.value() instanceof SmithingTransformRecipe s) {
                    Item result = result(s, ra).getItem();
                    s.additionIngredient().ifPresent(a -> smithingAdds.putIfAbsent(result, a));
                    for (ItemStack base : stacks(s.baseIngredient())) {
                        smithingMakes.add(new Pair(base.getItem(), result));
                    }
                }
            } catch (RuntimeException e) {
                // a modded recipe that can't answer these questions: leave it out
            }
        }
    }

    private void add(Item result, Source s) {
        sources.computeIfAbsent(result, k -> new ArrayList<>()).add(s);
    }

    /** The one item an ingredient stands for, or null if it's several (a tag of planks) or none. */
    private static Item single(Ingredient i) {
        ItemStack[] items = stacks(i);
        if (items.length == 0) {
            return null;
        }
        Item first = items[0].getItem();
        for (ItemStack s : items) {
            if (s.getItem() != first) {
                return null;
            }
        }
        return first;
    }

    public List<Source> sources(Item item) {
        return sources.getOrDefault(item, List.of());
    }

    /**
     * The least {@code material} one {@code item} can be made for, through as many as three steps, our own family cuts
     * included: a door is 2 planks at the crafting table but 1 at the stonecutter. Infinite if it can't be.
     */
    public double cheapest(Item item, Item material) {
        return cheapest(item, material, 3);
    }

    private double cheapest(Item item, Item material, int steps) {
        if (item == material) {
            return 1;
        }
        double best = Double.POSITIVE_INFINITY;
        if (steps > 0) {
            for (Source s : sources(item)) {
                best = Math.min(best, s.cost() * cheapest(s.input(), material, steps - 1));
            }
            if (com.kragnoth.workbenchwisdom.Config.FAMILY_CUTTING.get()) {
                for (Source s : familyCuts.getOrDefault(item, List.of())) {
                    best = Math.min(best, s.cost() * cheapest(s.input(), material, steps - 1));
                }
            }
        }
        return best;
    }

    public Set<Item> madeItems() {
        return sources.keySet();
    }

    /** Whether some recipe makes {@code piece} out of {@code block} alone. */
    public boolean isMadeFrom(Item piece, Item block) {
        for (Source s : sources(piece)) {
            if (s.input() == block) {
                return true;
            }
        }
        return false;
    }

    /**
     * How many of {@code material} the cheapest crafting recipe for {@code result} takes: empty if nothing crafts it,
     * 0 if it's crafted without that material.
     */
    public OptionalInt madeFrom(Item result, Ingredient material) {
        List<CraftingRecipe> recipes = craftedBy.get(result);
        if (recipes == null) {
            return OptionalInt.empty();
        }
        ItemStack[] mats = stacks(material);
        int best = Integer.MAX_VALUE;
        for (CraftingRecipe r : recipes) {
            int n = 0;
            for (Ingredient i : ingredients(r)) {
                if (overlaps(i, mats)) {
                    n++;
                }
            }
            best = Math.min(best, n);
        }
        return OptionalInt.of(best);
    }

    /** What crafting an item takes most of, and how many. */
    public record Material(Ingredient ingredient, int count) {}

    /**
     * What a piece of gear is made of, read from its cheapest crafting recipe as loaded (so a KubeJS or datapack
     * recipe that swaps blocks for ingots is what counts): its repair material if every recipe uses it, otherwise
     * whatever ingredient the cheapest recipe uses most of (sticks aside). Null when nothing crafts it.
     */
    public Material material(Item result, Ingredient repair) {
        OptionalInt made = madeFrom(result, repair);
        if (made.isEmpty()) {
            return null;
        }
        if (made.getAsInt() > 0) {
            return new Material(repair, made.getAsInt());
        }
        Material best = null;
        for (CraftingRecipe r : craftedBy.get(result)) {
            Map<String, Material> groups = new java.util.LinkedHashMap<>();
            for (Ingredient i : ingredients(r)) {
                ItemStack[] items = stacks(i);
                if (items.length == 0 || items[0].is(net.minecraft.world.item.Items.STICK)) {
                    continue;
                }
                String key = java.util.Arrays.stream(items).map(st -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString())
                        .sorted().collect(java.util.stream.Collectors.joining(","));
                groups.merge(key, new Material(i, 1), (x, y) -> new Material(x.ingredient(), x.count() + 1));
            }
            Material most = null;
            for (Material m : groups.values()) {
                if (most == null || m.count() > most.count()) {
                    most = m;
                }
            }
            if (most != null && (best == null || most.count() < best.count())) {
                best = most;
            }
        }
        return best;
    }

    /** Whether an item is crafted from another piece of gear (waxed copper armour from the plain piece): a variant, not a tier. */
    public boolean isMadeFromGear(Item result) {
        List<CraftingRecipe> recipes = craftedBy.get(result);
        if (recipes == null) {
            return false;
        }
        for (CraftingRecipe r : recipes) {
            for (Ingredient i : ingredients(r)) {
                for (ItemStack s : stacks(i)) {
                    if (com.kragnoth.workbenchwisdom.gear.Gear.isGear(s)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean overlaps(Ingredient i, ItemStack[] mats) {
        for (ItemStack m : mats) {
            if (i.test(m)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the stonecutter cuts {@code from} into {@code to} without Workbench Wisdom's help. */
    public boolean isRealCut(Item from, Item to) {
        return realCuts.contains(new Pair(from, to));
    }

    /** What the smithing table adds to make {@code result} (a netherite ingot), or null if it doesn't make it. */
    public Ingredient smithingAddition(Item result) {
        return smithingAdds.get(result);
    }

    public boolean isSmithed(Item item) {
        return smithingAdds.containsKey(item);
    }

    /** Whether the smithing table already turns {@code from} into {@code to}. */
    public boolean smithingMakes(Item from, Item to) {
        return smithingMakes.contains(new Pair(from, to));
    }

    /** Whether a crafting recipe other than Workbench Wisdom's slab-and-stair ones takes this grid. */
    public boolean otherCraftMatches(CraftingInput input, Level level) {
        for (RecipeHolder<CraftingRecipe> h : crafting) {
            try {
                if (h.value().matches(input, level)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // a recipe that can't be asked out of its own menu
            }
        }
        return false;
    }
}
