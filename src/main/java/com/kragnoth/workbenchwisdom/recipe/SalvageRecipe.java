package com.kragnoth.workbenchwisdom.recipe;

import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import com.kragnoth.workbenchwisdom.bench.BenchInput;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * A datapack salvage for the Reforging Bench ({@code "type": "workbenchwisdom:salvage"}): each {@code input} breaks
 * down into {@code result} (worn gear gives less in proportion). Takes priority over what the bench works out by
 * itself; {@code salvage.returns} doesn't apply, the result is exactly what the pack says.
 */
public record SalvageRecipe(Ingredient input, ItemStackTemplate output) implements Recipe<BenchInput> {
    /** A new stack of the result. The recipe keeps a template: items have no components yet while recipes load. */
    public ItemStack result() {
        return output.create();
    }

    @Override
    public boolean matches(BenchInput in, Level level) {
        return in.addition().isEmpty() && input.test(in.base());
    }

    @Override
    public ItemStack assemble(BenchInput in) {
        return result();
    }

        public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

        public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result();
    }

        public java.util.List<Ingredient> getIngredients() {
        return java.util.List.of(input);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<SalvageRecipe> getSerializer() {
        return WorkbenchWisdom.SALVAGE_SERIALIZER.get();
    }

    @Override
    public RecipeType<SalvageRecipe> getType() {
        return WorkbenchWisdom.SALVAGE.get();
    }

    private static final MapCodec<SalvageRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC.fieldOf("input").forGetter(SalvageRecipe::input),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(SalvageRecipe::output)
    ).apply(i, SalvageRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, SalvageRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, SalvageRecipe::input,
            ItemStackTemplate.STREAM_CODEC, SalvageRecipe::output,
            SalvageRecipe::new);

    public static final RecipeSerializer<SalvageRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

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
