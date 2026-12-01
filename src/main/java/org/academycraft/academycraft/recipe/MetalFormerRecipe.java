package org.academycraft.academycraft.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * A single Metal Former recipe: one {@link MetalFormerMode}, one ingredient (consuming
 * {@code inputCount} of it, default 1), one result. Mirrors the per-mode recipe lists in the
 * original's {@code cn.academy.crafting.MetalFormerRecipes}, whose {@code ItemStack} inputs
 * sometimes had a count &gt; 1 (e.g. 2 Reinforced Iron Plate -> 3 Coin).
 */
public record MetalFormerRecipe(MetalFormerMode mode, Ingredient ingredient, int inputCount, ItemStack result) implements Recipe<SingleRecipeInput> {

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ingredient.test(input.item()) && input.item().getCount() >= inputCount;
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(ingredient);
        return list;
    }

    @Override
    public RecipeSerializer<? extends Recipe<SingleRecipeInput>> getSerializer() {
        return ModRecipes.METAL_FORMER_SERIALIZER.get();
    }

    @Override
    public RecipeType<? extends Recipe<SingleRecipeInput>> getType() {
        return ModRecipes.METAL_FORMER_TYPE.get();
    }

    public static class Serializer implements RecipeSerializer<MetalFormerRecipe> {
        public static final MapCodec<MetalFormerRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                MetalFormerMode.CODEC.fieldOf("mode").forGetter(MetalFormerRecipe::mode),
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(MetalFormerRecipe::ingredient),
                Codec.INT.optionalFieldOf("inputCount", 1).forGetter(MetalFormerRecipe::inputCount),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MetalFormerRecipe::result)
        ).apply(instance, MetalFormerRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MetalFormerRecipe> STREAM_CODEC = StreamCodec.composite(
                MetalFormerMode.STREAM_CODEC, MetalFormerRecipe::mode,
                Ingredient.CONTENTS_STREAM_CODEC, MetalFormerRecipe::ingredient,
                ByteBufCodecs.VAR_INT, MetalFormerRecipe::inputCount,
                ItemStack.STREAM_CODEC, MetalFormerRecipe::result,
                MetalFormerRecipe::new
        );

        @Override
        public MapCodec<MetalFormerRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MetalFormerRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
