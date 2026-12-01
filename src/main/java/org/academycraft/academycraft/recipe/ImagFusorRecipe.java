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
 * A single Imag Fusor recipe: one item ingredient (consuming {@code inputCount} of it), one
 * {@code liquidAmount} of Imag Phase Liquid (mB), one result. Mirrors
 * {@code cn.academy.crafting.ImagFusorRecipes.IFRecipe} -- the original's authoritative list
 * (see {@code MFIFRecipes.init}) has exactly 2: crystal_low -[3000mB]-> crystal_normal and
 * crystal_normal -[8000mB]-> crystal_pure. Modeled directly on {@link MetalFormerRecipe} (same
 * shape minus the {@code mode} field, plus {@code liquidAmount}).
 */
public record ImagFusorRecipe(Ingredient ingredient, int inputCount, int liquidAmount, ItemStack result) implements Recipe<SingleRecipeInput> {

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
        return ModRecipes.IMAG_FUSOR_SERIALIZER.get();
    }

    @Override
    public RecipeType<? extends Recipe<SingleRecipeInput>> getType() {
        return ModRecipes.IMAG_FUSOR_TYPE.get();
    }

    public static class Serializer implements RecipeSerializer<ImagFusorRecipe> {
        public static final MapCodec<ImagFusorRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(ImagFusorRecipe::ingredient),
                Codec.INT.optionalFieldOf("inputCount", 1).forGetter(ImagFusorRecipe::inputCount),
                Codec.INT.fieldOf("liquidAmount").forGetter(ImagFusorRecipe::liquidAmount),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(ImagFusorRecipe::result)
        ).apply(instance, ImagFusorRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ImagFusorRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, ImagFusorRecipe::ingredient,
                ByteBufCodecs.VAR_INT, ImagFusorRecipe::inputCount,
                ByteBufCodecs.VAR_INT, ImagFusorRecipe::liquidAmount,
                ItemStack.STREAM_CODEC, ImagFusorRecipe::result,
                ImagFusorRecipe::new
        );

        @Override
        public MapCodec<ImagFusorRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ImagFusorRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
