package org.academycraft.academycraft.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

/**
 * A shaped 3x3 recipe for the Fabricator (user design 2026-11-11) that only works for players who
 * have unlocked its {@link #schematic} (by using a Schematic item -- see {@code SchematicData}).
 * JSON: {@code {"type":"academycraft:fabricator","schematic":"<id>","time":<ticks>,"pattern":[...],"key":{...},"result":{...}}}.
 * {@code time} = manufacturing ticks (default 200); more complex items take longer.
 */
public record FabricatorRecipe(ShapedRecipePattern pattern, ItemStack result, ResourceLocation schematic, int time)
        implements Recipe<CraftingInput> {

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return pattern.matches(input);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= pattern.width() && height >= pattern.height();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return pattern.ingredients();
    }

    @Override
    public RecipeSerializer<? extends Recipe<CraftingInput>> getSerializer() {
        return ModRecipes.FABRICATOR_SERIALIZER.get();
    }

    @Override
    public RecipeType<? extends Recipe<CraftingInput>> getType() {
        return ModRecipes.FABRICATOR_TYPE.get();
    }

    public static class Serializer implements RecipeSerializer<FabricatorRecipe> {
        public static final MapCodec<FabricatorRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ShapedRecipePattern.MAP_CODEC.forGetter(FabricatorRecipe::pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(FabricatorRecipe::result),
                ResourceLocation.CODEC.fieldOf("schematic").forGetter(FabricatorRecipe::schematic),
                com.mojang.serialization.Codec.INT.optionalFieldOf("time", 200).forGetter(FabricatorRecipe::time)
        ).apply(i, FabricatorRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, FabricatorRecipe> STREAM_CODEC = StreamCodec.composite(
                ShapedRecipePattern.STREAM_CODEC, FabricatorRecipe::pattern,
                ItemStack.STREAM_CODEC, FabricatorRecipe::result,
                ResourceLocation.STREAM_CODEC, FabricatorRecipe::schematic,
                net.minecraft.network.codec.ByteBufCodecs.VAR_INT, FabricatorRecipe::time,
                FabricatorRecipe::new);

        @Override
        public MapCodec<FabricatorRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, FabricatorRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
