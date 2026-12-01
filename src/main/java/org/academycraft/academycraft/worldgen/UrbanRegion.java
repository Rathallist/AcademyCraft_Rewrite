package org.academycraft.academycraft.worldgen;

import com.mojang.datafixers.util.Pair;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.academycraft.academycraft.Academycraft;
import terrablender.api.Region;
import terrablender.api.RegionType;
import terrablender.api.Regions;

/**
 * TerraBlender region: a copy of the vanilla overworld layout where plains (flat, temperate -- good city
 * ground) become {@link ModStructures#URBAN}. TerraBlender blends regions across the world by weight, so
 * urban areas show up as patches of former plains in some parts of the world, not everywhere.
 */
public class UrbanRegion extends Region {

    public static final int WEIGHT = 3;

    public UrbanRegion() {
        super(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "urban"), RegionType.OVERWORLD, WEIGHT);
    }

    @Override
    public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
        addModifiedVanillaOverworldBiomes(mapper, builder -> {
            builder.replaceBiome(Biomes.PLAINS, ModStructures.URBAN);
            builder.replaceBiome(Biomes.SUNFLOWER_PLAINS, ModStructures.URBAN);
        });
    }

    /** Must run in common setup (enqueueWork): TerraBlender's region list isn't thread-safe. */
    public static void register() {
        Regions.register(new UrbanRegion());
    }
}
