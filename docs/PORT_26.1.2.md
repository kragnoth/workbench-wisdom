# Workbench Wisdom: 1.21.1 -> 26.1.2

Branch `26.1.2`. MC 26.1.2, NeoForge 26.1.2.130, Java 25, ModDevGradle 2.0.150, Gradle 9.2.1, JEI 29.54.

Ported with the creating-minamalism toolkit (`AGENTS.md` there): `modkit convert` (javac-exact resolution + API map +
structural fixers + rules) took the 1.21.1 source from 192 to 82 javac errors on its own; the rest was done by hand
and the branch builds clean with no removal warnings. History: first commit = tool output only, second = hand pass.

## What changed

- **Gear detection** (`gear/Gear`, `gear/GearTiers`): ArmorItem / TieredItem / Tier / Equipable / ElytraItem /
  BookItem are gone. Gear is read from data components via `compat/ItemKinds` (shared with Hallmarked): armour =
  equippable in a humanoid slot with armour stats, material = equipment asset id; tools = tool tags (spears
  included) or tool/weapon + repairable; mining level = the tool component's "incorrect for drops" rule; repair
  material = the repairable component. Elytra = glider component.
- **Recipes**: `UpgradeRecipe` / `SalvageRecipe` on the 26.1 Recipe interface; `FamilyCutRecipe` /
  `BackToBlockRecipe` on the new StonecutterRecipe / ShapedRecipe constructors (`FamilyCutRecipe.input()/result()`
  are now `inputItem()/resultStack()`, the parent owns the old names).
- **RecipeIndex**: recipes are server-only in 26.1. The server reads its RecipeManager; the client reads the
  crafting / stonecutting / smithing recipes the mod now syncs (`OnDatapackSyncEvent.sendRecipes` +
  `RecipesReceivedEvent`). Results come from `Recipe.display()`, ingredients from `placementInfo()`.
- **Bench menu**: slot layout goes to the ItemCombinerMenu constructor; shift-click "gear to the left slot first"
  kept by overriding `quickMoveStack` (`getSlotToQuickMoveTo` is gone).
- **Screen**: `extractErrorIcon` / `extractLabels`, `blitSprite` with the GUI pipeline.
- **Reload listener**: `UpgradePaths` on `SimpleJsonResourceReloadListener<JsonElement>`, registered through
  `AddServerReloadListenersEvent` (id `workbenchwisdom:upgrade_paths`).
- **Generated pack**: `pack.mcmeta` declares `min_format` / `max_format` (26.1 dropped bare `pack_format`).
- **GameTests**: annotations are gone; the four tests are registered test functions + `RegisterGameTestsEvent`
  (`workbenchwisdom:salvage_gear`, `salvage_blocks`, `upgrade_and_transfer`, `block_families`, on `empty`).
- **JEI**: `IRecipeType`, `add(...)`, `addCraftingStation`.
- **Data**: recipe ingredients are strings / `"#tag"`; `assets/workbenchwisdom/items/reforging_bench.json` added.
  Upgrade-path override JSON takes 26.1 ingredients too (`"ingredient": "#c:ingots/bronze"`, README updated).

## Test in game

- Bench: upgrade (keeps enchants, name, wear), enchant transfer (XP cost, creative), salvage (gear and blocks),
  error icon, labels, shift-click from the inventory.
- Tier detection with modded gear (paxels, modded armour sets, spears), lone pieces (turtle shell).
- Multiplayer client: bench preview + JEI pages (they use the synced recipes).
- Family stonecutting and back-to-block crafting, `/reload`.
- `./gradlew runGameTestServer`.
