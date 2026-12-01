package org.academycraft.academycraft.recipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

public final class ModRecipes {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Academycraft.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Academycraft.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<MetalFormerRecipe>> METAL_FORMER_TYPE =
            RECIPE_TYPES.register("metal_former", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "metal_former")));

    public static final DeferredHolder<RecipeSerializer<?>, MetalFormerRecipe.Serializer> METAL_FORMER_SERIALIZER =
            RECIPE_SERIALIZERS.register("metal_former", MetalFormerRecipe.Serializer::new);

    public static final DeferredHolder<RecipeType<?>, RecipeType<ImagFusorRecipe>> IMAG_FUSOR_TYPE =
            RECIPE_TYPES.register("imag_fusor", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "imag_fusor")));

    public static final DeferredHolder<RecipeSerializer<?>, ImagFusorRecipe.Serializer> IMAG_FUSOR_SERIALIZER =
            RECIPE_SERIALIZERS.register("imag_fusor", ImagFusorRecipe.Serializer::new);

    // Schematic-gated 3x3 crafting at the Fabricator (see FabricatorRecipe).
    public static final DeferredHolder<RecipeType<?>, RecipeType<FabricatorRecipe>> FABRICATOR_TYPE =
            RECIPE_TYPES.register("fabricator", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "fabricator")));

    public static final DeferredHolder<RecipeSerializer<?>, FabricatorRecipe.Serializer> FABRICATOR_SERIALIZER =
            RECIPE_SERIALIZERS.register("fabricator", FabricatorRecipe.Serializer::new);

    // Judgment armband pin / unpin onto any chestplate (Phase 6b).
    public static final DeferredHolder<RecipeSerializer<?>, net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<org.academycraft.academycraft.armor.ArmbandRecipe>> ARMBAND_SERIALIZER =
            RECIPE_SERIALIZERS.register("armband", () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(
                    org.academycraft.academycraft.armor.ArmbandRecipe::new));

    private ModRecipes() {
    }
}
