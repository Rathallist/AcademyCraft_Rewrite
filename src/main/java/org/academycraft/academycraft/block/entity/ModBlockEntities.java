package org.academycraft.academycraft.block.entity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.ModBlocks;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Academycraft.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MetalFormerBlockEntity>> METAL_FORMER =
            BLOCK_ENTITY_TYPES.register("metal_former", () -> BlockEntityType.Builder.of(
                    MetalFormerBlockEntity::new, ModBlocks.METAL_FORMER.get()).build(null));

    // Shared by both DeveloperTier master blocks, same pattern as NODE below (registry name kept
    // as "ability_developer" for save compatibility).
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AbilityDeveloperBlockEntity>> ABILITY_DEVELOPER =
            BLOCK_ENTITY_TYPES.register("ability_developer", () -> BlockEntityType.Builder.of(
                    AbilityDeveloperBlockEntity::new, ModBlocks.ABILITY_DEVELOPER.get(), ModBlocks.ABILITY_DEVELOPER_ADVANCED.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AbilityDeveloperPartBlockEntity>> ABILITY_DEVELOPER_PART =
            BLOCK_ENTITY_TYPES.register("ability_developer_part", () -> BlockEntityType.Builder.of(
                    AbilityDeveloperPartBlockEntity::new, ModBlocks.ABILITY_DEVELOPER_PART.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatrixBlockEntity>> MATRIX =
            BLOCK_ENTITY_TYPES.register("matrix", () -> BlockEntityType.Builder.of(
                    MatrixBlockEntity::new, ModBlocks.MATRIX.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatrixPartBlockEntity>> MATRIX_PART =
            BLOCK_ENTITY_TYPES.register("matrix_part", () -> BlockEntityType.Builder.of(
                    MatrixPartBlockEntity::new, ModBlocks.MATRIX_PART.get()).build(null));

    // Registry name kept as "node_basic" for save compatibility even though this now covers all 3
    // NodeTier blocks -- BlockEntityType ids are stored per placed block entity in chunk data, so
    // renaming would silently drop every already-placed Node's data on next load.
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NodeBlockEntity>> NODE =
            BLOCK_ENTITY_TYPES.register("node_basic", () -> BlockEntityType.Builder.of(
                    NodeBlockEntity::new, ModBlocks.NODE_BASIC.get(), ModBlocks.NODE_STANDARD.get(), ModBlocks.NODE_ADVANCED.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CatEngineBlockEntity>> CAT_ENGINE =
            BLOCK_ENTITY_TYPES.register("cat_engine", () -> BlockEntityType.Builder.of(
                    CatEngineBlockEntity::new, ModBlocks.CAT_ENGINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImagPhaseLiquidBlockEntity>> IMAG_PHASE_LIQUID =
            BLOCK_ENTITY_TYPES.register("imag_phase_liquid", () -> BlockEntityType.Builder.of(
                    ImagPhaseLiquidBlockEntity::new, ModBlocks.IMAG_PHASE_LIQUID.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImagFusorBlockEntity>> IMAG_FUSOR =
            BLOCK_ENTITY_TYPES.register("imag_fusor", () -> BlockEntityType.Builder.of(
                    ImagFusorBlockEntity::new, ModBlocks.IMAG_FUSOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CloningTankBlockEntity>> CLONING_TANK =
            BLOCK_ENTITY_TYPES.register("cloning_tank", () -> BlockEntityType.Builder.of(
                    CloningTankBlockEntity::new, ModBlocks.CLONING_TANK.get(), ModBlocks.CLONING_TANK_ADVANCED.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FabricatorBlockEntity>> FABRICATOR =
            BLOCK_ENTITY_TYPES.register("fabricator", () -> BlockEntityType.Builder.of(
                    FabricatorBlockEntity::new, ModBlocks.FABRICATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupercomputerBlockEntity>> SUPERCOMPUTER =
            BLOCK_ENTITY_TYPES.register("supercomputer_core", () -> BlockEntityType.Builder.of(
                    SupercomputerBlockEntity::new, ModBlocks.SUPERCOMPUTER_CORE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PhaseGenBlockEntity>> PHASE_GEN =
            BLOCK_ENTITY_TYPES.register("phase_gen", () -> BlockEntityType.Builder.of(
                    PhaseGenBlockEntity::new, ModBlocks.PHASE_GEN.get()).build(null));

    // Animated multi-panel gates: steel Security Gate + automatic Glass Door share one block entity type.
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DisplayShelfBlockEntity>> DISPLAY_SHELF =
            BLOCK_ENTITY_TYPES.register("display_shelf", () -> BlockEntityType.Builder.of(
                    DisplayShelfBlockEntity::new, ModBlocks.DISPLAY_SHELF.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallClockBlockEntity>> WALL_CLOCK =
            BLOCK_ENTITY_TYPES.register("wall_clock", () -> BlockEntityType.Builder.of(
                    WallClockBlockEntity::new, ModBlocks.WALL_CLOCK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlidingGateBlockEntity>> SLIDING_GATE =
            BLOCK_ENTITY_TYPES.register("sliding_gate", () -> BlockEntityType.Builder.of(
                    SlidingGateBlockEntity::new, ModBlocks.SECURITY_GATE.get(), ModBlocks.GLASS_DOOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VendingMachineBlockEntity>> VENDING_MACHINE =
            BLOCK_ENTITY_TYPES.register("vending_machine", () -> BlockEntityType.Builder.of(
                    VendingMachineBlockEntity::new, ModBlocks.VENDING_MACHINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarGenBlockEntity>> SOLAR_GEN =
            BLOCK_ENTITY_TYPES.register("solar_gen", () -> BlockEntityType.Builder.of(
                    SolarGenBlockEntity::new, ModBlocks.SOLAR_GEN.get()).build(null));

    // Shared by both WindGenBaseBlock's single part and WindGenMainBlock's two parts, same pattern
    // as ABILITY_DEVELOPER_PART/MATRIX_PART.
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindGenPartBlockEntity>> WINDGEN_PART =
            BLOCK_ENTITY_TYPES.register("windgen_part", () -> BlockEntityType.Builder.of(
                    WindGenPartBlockEntity::new, ModBlocks.WINDGEN_PART.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindGenBaseBlockEntity>> WINDGEN_BASE =
            BLOCK_ENTITY_TYPES.register("windgen_base", () -> BlockEntityType.Builder.of(
                    WindGenBaseBlockEntity::new, ModBlocks.WINDGEN_BASE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindGenMainBlockEntity>> WINDGEN_MAIN =
            BLOCK_ENTITY_TYPES.register("windgen_main", () -> BlockEntityType.Builder.of(
                    WindGenMainBlockEntity::new, ModBlocks.WINDGEN_MAIN.get()).build(null));

    private ModBlockEntities() {
    }

    /**
     * Exposes each machine's {@code ItemStackHandler} through the standard NeoForge item-handler
     * capability, so hoppers/pipes/other mods can interact with it like any vanilla inventory.
     */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, METAL_FORMER.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, IMAG_FUSOR.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, IMAG_FUSOR.get(),
                (blockEntity, side) -> blockEntity);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CLONING_TANK.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        // Fabricator storage is the "storage system" hoppers/pipes can feed ingredients into.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FABRICATOR.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PHASE_GEN.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PHASE_GEN.get(),
                (blockEntity, side) -> blockEntity);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SOLAR_GEN.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, WINDGEN_BASE.get(),
                (blockEntity, side) -> blockEntity.getInventory());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, WINDGEN_MAIN.get(),
                (blockEntity, side) -> blockEntity.getInventory());
    }
}
