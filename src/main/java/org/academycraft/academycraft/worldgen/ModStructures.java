package org.academycraft.academycraft.worldgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

/** Academy City worldgen registrations (Phase 2 of the city design). */
public final class ModStructures {

    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, Academycraft.MODID);
    public static final DeferredRegister<StructurePieceType> PIECE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Academycraft.MODID);

    public static final DeferredHolder<StructureType<?>, StructureType<CityStructure>> CITY =
            STRUCTURE_TYPES.register("city", () -> () -> CityStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> CITY_LOT =
            PIECE_TYPES.register("city_lot", () -> (StructurePieceType.ContextlessType) CityLotPiece::new);

    /** The TerraBlender-added biome cities spawn in (data/academycraft/worldgen/biome/urban.json). */
    public static final ResourceKey<Biome> URBAN =
            ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "urban"));

    public static void register(IEventBus modBus) {
        STRUCTURE_TYPES.register(modBus);
        PIECE_TYPES.register(modBus);
    }

    private ModStructures() {
    }
}
