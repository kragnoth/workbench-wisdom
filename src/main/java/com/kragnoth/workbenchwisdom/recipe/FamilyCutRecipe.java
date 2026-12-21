package com.kragnoth.workbenchwisdom.recipe;

import com.kragnoth.workbenchwisdom.Config;
import com.kragnoth.workbenchwisdom.WorkbenchWisdom;
import com.kragnoth.workbenchwisdom.rules.RecipeIndex;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;

/**
 * A stonecutter cut from a block into a piece of its family (stone into stone stairs, oak planks into an oak door),
 * written by {@link com.kragnoth.workbenchwisdom.pack.GeneratedPack} for every family in the game. It stands aside
 * when the stonecutter already has the same cut from some other recipe, so nothing is listed twice.
 */
public class FamilyCutRecipe extends StonecutterRecipe {
    private final Item input;

    public FamilyCutRecipe(Item input, ItemStackTemplate output) {
        super(new Recipe.CommonInfo(false), Ingredient.of(input), output);
        this.input = input;
        this.output = output;
    }

    /** A template, not a stack: items have no components yet while recipes load. */
    private final ItemStackTemplate output;

    // 26.1.2: SingleItemRecipe has its own input() (Ingredient) and result(); these are the codec's fields
    public Item inputItem() {
        return input;
    }

    public ItemStackTemplate output() {
        return output;
    }

    /** Whether this cut adds something the stonecutter doesn't already do. */
    public boolean isNeeded(Level level) {
        return Config.FAMILY_CUTTING.get() && !RecipeIndex.of(level).isRealCut(input, output.item().value());
    }

    @Override
    public boolean matches(SingleRecipeInput in, Level level) {
        return super.matches(in, level) && isNeeded(level);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public RecipeSerializer<StonecutterRecipe> getSerializer() {
        return (RecipeSerializer) WorkbenchWisdom.FAMILY_CUTTING_SERIALIZER.get(); // 26.1.2: parent declares its own type
    }

    private static final MapCodec<FamilyCutRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("input").forGetter(FamilyCutRecipe::inputItem),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(FamilyCutRecipe::output)
    ).apply(i, FamilyCutRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, FamilyCutRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.ITEM), FamilyCutRecipe::inputItem,
            ItemStackTemplate.STREAM_CODEC, FamilyCutRecipe::output,
            FamilyCutRecipe::new);

    public static final RecipeSerializer<FamilyCutRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);
}
