package com.kragnoth.workbenchwisdom.recipe;

import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import com.kragnoth.workbenchwisdom.bench.BenchInput;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * A datapack upgrade for the Reforging Bench ({@code "type": "workbenchwisdom:upgrade"}): {@code base} plus
 * {@code count} of {@code addition} becomes {@code result}, keeping the base's enchantments, name and wear. Takes
 * priority over the upgrades the bench works out by itself for the same base item.
 */
public record UpgradeRecipe(Ingredient base, Ingredient addition, int count, ItemStackTemplate output) implements Recipe<BenchInput> {
    /** A new stack of the result. The recipe keeps a template: items have no components yet while recipes load. */
    public ItemStack result() {
        return output.create();
    }

    @Override
    public boolean matches(BenchInput input, Level level) {
        return base.test(input.base()) && addition.test(input.addition()) && input.addition().getCount() >= count;
    }

    @Override
    public ItemStack assemble(BenchInput input) {
        return input.base().transmuteCopy(output.item().value(), 1);
    }

        public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

        public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result();
    }

        public java.util.List<Ingredient> getIngredients() {
        return java.util.List.of(base, addition);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<UpgradeRecipe> getSerializer() {
        return WorkbenchWisdom.UPGRADE_SERIALIZER.get();
    }

    @Override
    public RecipeType<UpgradeRecipe> getType() {
        return WorkbenchWisdom.UPGRADE.get();
    }

    private static final MapCodec<UpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC.fieldOf("base").forGetter(UpgradeRecipe::base),
            Ingredient.CODEC.fieldOf("addition").forGetter(UpgradeRecipe::addition),
            Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(UpgradeRecipe::count),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(UpgradeRecipe::output)
    ).apply(i, UpgradeRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, UpgradeRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, UpgradeRecipe::base,
            Ingredient.CONTENTS_STREAM_CODEC, UpgradeRecipe::addition,
            ByteBufCodecs.VAR_INT, UpgradeRecipe::count,
            ItemStackTemplate.STREAM_CODEC, UpgradeRecipe::output,
            UpgradeRecipe::new);

    public static final RecipeSerializer<UpgradeRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    // 26.1.2: recipes declare placement / book category / notification / group themselves.
    @Override
    public net.minecraft.world.item.crafting.PlacementInfo placementInfo() {
        return net.minecraft.world.item.crafting.PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public net.minecraft.world.item.crafting.RecipeBookCategory recipeBookCategory() {
        return net.minecraft.world.item.crafting.RecipeBookCategories.CRAFTING_MISC;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }
}
