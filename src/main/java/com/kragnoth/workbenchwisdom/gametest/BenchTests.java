package com.kragnoth.workbenchwisdom.gametest;

import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import com.kragnoth.workbenchwisdom.bench.BenchAction;
import com.kragnoth.workbenchwisdom.bench.ReforgingMenu;
import com.kragnoth.workbenchwisdom.rules.BenchRules;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/** {@code ./gradlew runGameTestServer}: the bench's rules and the block-family recipes against vanilla's own items. */
public final class BenchTests {
    private BenchTests() {}

    private static BenchAction bench(GameTestHelper h, ItemStack base, ItemStack add) {
        return BenchAction.of(base, add, BenchRules.of(h.getLevel()));
    }

    private static void expect(GameTestHelper h, String what, ItemStack got, Item item, int count) {
        if (!got.is(item) || got.getCount() != count) {
            h.fail(what + ": expected " + count + " " + item + ", got " + got);
        }
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) {
            h.fail(what);
        }
    }

    public static void salvageGear(GameTestHelper h) {
        expect(h, "diamond pickaxe", bench(h, new ItemStack(Items.DIAMOND_PICKAXE), ItemStack.EMPTY).result(), Items.DIAMOND, 2);
        expect(h, "iron chestplate", bench(h, new ItemStack(Items.IRON_CHESTPLATE), ItemStack.EMPTY).result(), Items.IRON_INGOT, 5);
        ItemStack worn = new ItemStack(Items.IRON_CHESTPLATE);
        worn.setDamageValue(worn.getMaxDamage() / 2);
        expect(h, "half-worn iron chestplate", bench(h, worn, ItemStack.EMPTY).result(), Items.IRON_INGOT, 3);
        expect(h, "netherite sword", bench(h, new ItemStack(Items.NETHERITE_SWORD), ItemStack.EMPTY).result(), Items.NETHERITE_INGOT, 1);
        ItemStack broken = new ItemStack(Items.NETHERITE_SWORD);
        broken.setDamageValue(broken.getMaxDamage() * 3 / 4);
        check(h, bench(h, broken, ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "a three-quarters-worn netherite sword gives nothing");
        check(h, bench(h, new ItemStack(Items.GOLDEN_SHOVEL), ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "a one-ingot shovel gives nothing");
        ItemStack enchanted = new ItemStack(Items.DIAMOND_SWORD);
        enchanted.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
        check(h, bench(h, enchanted, ItemStack.EMPTY).xp() > 0, "enchanted gear gives experience back");
        h.succeed();
    }

    public static void salvageBlocks(GameTestHelper h) {
        BenchAction slabs = bench(h, new ItemStack(Items.STONE_SLAB, 64), ItemStack.EMPTY);
        expect(h, "64 stone slabs", slabs.result(), Items.STONE, 21);
        check(h, slabs.baseUse() == 63, "64 stone slabs use 63, not " + slabs.baseUse());
        expect(h, "64 stone bricks", bench(h, new ItemStack(Items.STONE_BRICKS, 64), ItemStack.EMPTY).result(), Items.STONE, 42);
        expect(h, "3 polished andesite", bench(h, new ItemStack(Items.POLISHED_ANDESITE, 3), ItemStack.EMPTY).result(), Items.ANDESITE, 2);
        // a door is 1 plank at the stonecutter: 64 planks -> 64 doors -> 42 planks, never more than went in
        for (Item wood : new Item[] {Items.OAK_DOOR, Items.OAK_TRAPDOOR, Items.OAK_STAIRS, Items.OAK_PRESSURE_PLATE}) {
            expect(h, "64 " + wood, bench(h, new ItemStack(wood, 64), ItemStack.EMPTY).result(), Items.OAK_PLANKS, 42);
        }
        // the same for everything any mod's blocks can be cut into
        BenchRules rules = BenchRules.of(h.getLevel());
        for (var cut : com.kragnoth.workbenchwisdom.pack.Families.cuts()) {
            BenchRules.Salvage s = rules.salvage(cut.result());
            check(h, s == null || s.gear() || !s.material().is(cut.input()) || s.perItem() * cut.count() <= 1,
                    cut + " salvages for more than it took: " + (s == null ? 0 : s.perItem()));
        }
        check(h, bench(h, new ItemStack(Items.STONE_SLAB, 1), ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "one slab is too little");
        check(h, bench(h, new ItemStack(Items.IRON_BLOCK), ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "iron blocks already uncraft");
        check(h, bench(h, new ItemStack(Items.IRON_INGOT, 64), ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "ingots already uncraft");
        check(h, bench(h, new ItemStack(Items.ANDESITE, 64), ItemStack.EMPTY).mode() == BenchAction.Mode.NONE, "andesite is two materials");
        h.succeed();
    }

    public static void upgradeAndTransfer(GameTestHelper h) {
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        pick.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);
        BenchAction short2 = bench(h, pick, new ItemStack(Items.DIAMOND, 2));
        check(h, short2.mode() == BenchAction.Mode.UPGRADE && short2.missing() == 1, "2 diamonds: needs 1 more, got " + short2);
        BenchAction up = bench(h, pick, new ItemStack(Items.DIAMOND, 5));
        expect(h, "iron pickaxe + diamonds", up.result(), Items.DIAMOND_PICKAXE, 1);
        check(h, up.addUse() == 3 && up.result().isEnchanted(), "uses 3 diamonds and keeps Fortune");
        check(h, bench(h, new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.NETHERITE_INGOT)).mode() == BenchAction.Mode.NONE,
                "diamond to netherite stays the smithing table's");
        BenchAction transfer = bench(h, new ItemStack(Items.DIAMOND_PICKAXE), pick);
        check(h, transfer.mode() == BenchAction.Mode.TRANSFER && transfer.result().isEnchanted() && transfer.levels() > 0, "transfer: " + transfer);
        check(h, bench(h, new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.IRON_HELMET)).mode() == BenchAction.Mode.NONE,
                "tool and armour don't pair");

        // armour ranked by the game: total protection, toughness, knockback resistance, durability
        // (copper, new since 1.21.9, comes between leather and gold; the bench goes up one tier at a time)
        expect(h, "leather helmet + copper", bench(h, new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.COPPER_INGOT, 5)).result(),
                Items.COPPER_HELMET, 1);
        check(h, bench(h, new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.GOLD_INGOT, 5)).mode() == BenchAction.Mode.NONE,
                "leather doesn't skip copper");
        expect(h, "copper helmet + gold", bench(h, new ItemStack(Items.COPPER_HELMET), new ItemStack(Items.GOLD_INGOT, 5)).result(),
                Items.GOLDEN_HELMET, 1);
        expect(h, "gold chestplate + iron", bench(h, new ItemStack(Items.GOLDEN_CHESTPLATE), new ItemStack(Items.IRON_INGOT, 8)).result(),
                Items.CHAINMAIL_CHESTPLATE, 1);
        expect(h, "chainmail boots + iron", bench(h, new ItemStack(Items.CHAINMAIL_BOOTS), new ItemStack(Items.IRON_INGOT, 4)).result(),
                Items.IRON_BOOTS, 1);
        expect(h, "wooden sword + cobblestone", bench(h, new ItemStack(Items.WOODEN_SWORD), new ItemStack(Items.COBBLESTONE, 2)).result(),
                Items.STONE_SWORD, 1);
        expect(h, "stone sword + iron", bench(h, new ItemStack(Items.STONE_SWORD), new ItemStack(Items.IRON_INGOT, 2)).result(),
                Items.IRON_SWORD, 1);
        expect(h, "iron sword + diamonds", bench(h, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND, 2)).result(),
                Items.DIAMOND_SWORD, 1);

        // and through the menu, as a player would
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        ReforgingMenu menu = new ReforgingMenu(1, player.getInventory());
        menu.getSlot(ReforgingMenu.BASE).set(pick.copy());
        menu.getSlot(ReforgingMenu.ADDITION).set(new ItemStack(Items.DIAMOND, 5));
        ItemStack taken = menu.getSlot(ReforgingMenu.RESULT).remove(1);
        menu.getSlot(ReforgingMenu.RESULT).onTake(player, taken);
        expect(h, "menu result", taken, Items.DIAMOND_PICKAXE, 1);
        expect(h, "diamonds left", menu.getSlot(ReforgingMenu.ADDITION).getItem(), Items.DIAMOND, 2);
        check(h, menu.getSlot(ReforgingMenu.BASE).getItem().isEmpty(), "the iron pickaxe is used up");
        h.succeed();
    }

    public static void blockFamilies(GameTestHelper h) {
        var fromPlanks = cuts(h, Items.OAK_PLANKS);
        check(h, fromPlanks.stream().anyMatch(r -> r.value().assemble(new SingleRecipeInput(ItemStack.EMPTY)).is(Items.OAK_FENCE)), "oak planks cut into fences");
        check(h, fromPlanks.stream().anyMatch(r -> r.value().assemble(new SingleRecipeInput(ItemStack.EMPTY)).is(Items.OAK_DOOR)), "oak planks cut into doors");
        var fromStone = cuts(h, Items.STONE);
        long slabs = fromStone.stream().filter(r -> r.value().assemble(new SingleRecipeInput(ItemStack.EMPTY)).is(Items.STONE_SLAB)).count();
        check(h, slabs == 1, "stone to stone slab listed once, not " + slabs);

        expect(h, "two stone slabs side by side", craft(h, 2, 1, Items.STONE_SLAB), Items.STONE, 1);
        expect(h, "two stone brick slabs stacked", craft(h, 1, 2, Items.STONE_BRICK_SLAB), Items.CHISELED_STONE_BRICKS, 1);
        expect(h, "two stone brick slabs side by side", craft(h, 2, 1, Items.STONE_BRICK_SLAB), Items.STONE_BRICKS, 1);
        expect(h, "four oak stairs", craft(h, 2, 2, Items.OAK_STAIRS), Items.OAK_PLANKS, 3);
        h.succeed();
    }

    /** 26.1.2: no RecipeManager.getRecipesFor; every stonecutting recipe that takes {@code input}. */
    private static List<net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.StonecutterRecipe>> cuts(GameTestHelper h, Item input) {
        SingleRecipeInput in = new SingleRecipeInput(new ItemStack(input));
        return com.kragnoth.workbenchwisdom.rules.RecipeIndex.recipes(h.getLevel(), RecipeType.STONECUTTING).stream()
                .filter(r -> r.value().matches(in, h.getLevel())).toList();
    }

    private static ItemStack craft(GameTestHelper h, int w, int ht, Item item) {
        List<ItemStack> grid = new java.util.ArrayList<>();
        for (int i = 0; i < w * ht; i++) {
            grid.add(new ItemStack(item));
        }
        CraftingInput in = CraftingInput.of(w, ht, grid);
        return h.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, h.getLevel())
                .map(r -> r.value().assemble(in)).orElse(ItemStack.EMPTY);
    }

    // 26.1.2: GameTests are registry entries. Each method is a test function; RegisterGameTestsEvent turns each into a
    // test on the workbenchwisdom:empty structure in the default environment. Wired up in WorkbenchWisdom.
    public static final net.neoforged.neoforge.registries.DeferredRegister<java.util.function.Consumer<GameTestHelper>> FUNCTIONS =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.TEST_FUNCTION, WorkbenchWisdom.MODID);
    private static final java.util.Map<String, java.util.function.Consumer<GameTestHelper>> TESTS = java.util.Map.of(
            "salvage_gear", BenchTests::salvageGear,
            "salvage_blocks", BenchTests::salvageBlocks,
            "upgrade_and_transfer", BenchTests::upgradeAndTransfer,
            "block_families", BenchTests::blockFamilies,
            "recipes_load", BenchTests::recipesLoad);

    static {
        TESTS.forEach((name, fn) -> FUNCTIONS.register(name, () -> fn));
    }

    public static void register(net.neoforged.neoforge.event.RegisterGameTestsEvent e) {
        var env = e.registerEnvironment(WorkbenchWisdom.id("default"), new net.minecraft.gametest.framework.TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS.keySet()) {
            var fn = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TEST_FUNCTION, WorkbenchWisdom.id(name));
            e.registerTest(WorkbenchWisdom.id(name), new net.minecraft.gametest.framework.FunctionGameTestInstance(fn,
                    new net.minecraft.gametest.framework.TestData<>(env, WorkbenchWisdom.id("empty"), 100, 0, true)));
        }
    }

    /** Every kind of recipe with a result parses while the game loads (items have no components yet at that point). */
    public static void recipesLoad(GameTestHelper h) {
        long cuts = h.getLevel().recipeAccess().getRecipes().stream()
                .filter(r -> r.value() instanceof com.kragnoth.workbenchwisdom.recipe.FamilyCutRecipe).count();
        check(h, cuts > 100, "only " + cuts + " block family cuts loaded");
        var ops = h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        for (String json : new String[] {
                "{\"type\":\"workbenchwisdom:upgrade\",\"base\":\"minecraft:iron_sword\",\"addition\":\"minecraft:diamond\",\"count\":2,\"result\":{\"id\":\"minecraft:diamond_sword\"}}",
                "{\"type\":\"workbenchwisdom:salvage\",\"input\":\"minecraft:anvil\",\"result\":{\"id\":\"minecraft:iron_ingot\",\"count\":9}}"}) {
            net.minecraft.world.item.crafting.Recipe.CODEC.parse(ops, com.google.gson.JsonParser.parseString(json))
                    .getOrThrow(e -> new IllegalStateException(json + ": " + e));
        }
        h.succeed();
    }
}
