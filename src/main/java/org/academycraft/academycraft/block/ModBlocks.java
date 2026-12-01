package org.academycraft.academycraft.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.fluid.ModFluids;

/**
 * Blocks introduced by the resource/processing chain. See reference/AcademyCraft-original's
 * {@code cn.academy.ACBlocks} for the originals this mirrors.
 */
public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Academycraft.MODID);

    // Hardness values match BlockGenericOre's real per-block constructor args in ACBlocks.java
    // (constraint_metal(4.0f,1), crystal_ore(3.0f,2), imagsil_ore(3.75f,2), reso_ore(3f,2)) -- the
    // harvest-level argument is the pickaxe tier each needs, ported as the matching vanilla
    // needs_*_tool block tag (see data/minecraft/tags/block) rather than a Block.Properties call,
    // since modern Minecraft has no per-block setHarvestLevel API.
    public static final DeferredBlock<Block> CRYSTAL_ORE = ore("crystal_ore", MapColor.STONE, 3.0f);
    public static final DeferredBlock<Block> RESO_ORE = ore("reso_ore", MapColor.COLOR_RED, 3.0f);
    public static final DeferredBlock<Block> IMAGSIL_ORE = ore("imagsil_ore", MapColor.COLOR_LIGHT_BLUE, 3.75f);
    public static final DeferredBlock<Block> CONSTRAINT_METAL = ore("constraint_metal", MapColor.METAL, 4.0f);

    // The original's machine_frame is a plain net.minecraft.block.Block(Material.ROCK) with no
    // setHarvestLevel call at all -- no tool required for drops, matching the missing
    // requiresCorrectToolForDrops() here.
    public static final DeferredBlock<Block> MACHINE_FRAME = BLOCKS.registerSimpleBlock("machine_frame",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5f)
                    .sound(SoundType.METAL));

    // Hardness/harvest level from BlockMetalFormer's real constructor (setHardness(3.0f);
    // setHarvestLevel("pickaxe", 1) -- stone tier, see data/minecraft/tags/block/needs_stone_tool).
    public static final DeferredBlock<MetalFormerBlock> METAL_FORMER = BLOCKS.registerBlock("metal_former", MetalFormerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    // BlockDeveloper: setHardness(4.0f); setHarvestLevel("pickaxe", 2) -- iron tier, see
    // data/minecraft/tags/block/needs_iron_tool.
    // noOcclusion() here too, same reasoning as ABILITY_DEVELOPER_PART below: the master's own
    // custom OBJ model doesn't fill a full cube, so without it the ground/blocks it sits against
    // still get treated as fully covered and have their faces culled away.
    public static final DeferredBlock<AbilityDeveloperBlock> ABILITY_DEVELOPER = BLOCKS.registerBlock("ability_developer",
            properties -> new AbilityDeveloperBlock(properties, DeveloperTier.NORMAL),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .lightLevel(state -> 7));

    // The Advanced tier of the same multiblock (cn.academy's BlockDeveloper(DeveloperType.ADVANCED))
    // -- same shape/hardness/harvest level as NORMAL, only the DeveloperTier stat parameter differs
    // (see AbilityDeveloperBlockEntity/DeveloperTier). Real OBJ model (developer_advanced.obj), same
    // scale/shift transform derivation as ABILITY_DEVELOPER's own model (both share the same raw
    // coordinate origin).
    public static final DeferredBlock<AbilityDeveloperBlock> ABILITY_DEVELOPER_ADVANCED = BLOCKS.registerBlock("ability_developer_advanced",
            properties -> new AbilityDeveloperBlock(properties, DeveloperTier.ADVANCED),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .lightLevel(state -> 7));

    // The 7 non-master positions of the Ability Developer multiblock — invisible (the master's
    // model covers the footprint), solid, no independent drop (never obtainable on its own).
    // noOcclusion() matters here: without it this solid-but-invisible block still counts as an
    // opaque neighbor for chunk-mesh face culling (same reason vanilla's barrier block sets it) --
    // any real block's face touching a part position was getting culled as "covered", leaving a
    // literal hole in the terrain since the thing doing the covering never draws anything.
    public static final DeferredBlock<AbilityDeveloperPartBlock> ABILITY_DEVELOPER_PART = BLOCKS.registerBlock("ability_developer_part", AbilityDeveloperPartBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .noLootTable());

    // BlockMatrix: setHardness(3.0f), no setHarvestLevel call at all -- no tool required for drops,
    // matching the missing requiresCorrectToolForDrops() here (still in the pickaxe tag for the
    // mining-speed bonus, just not gated behind a tier).
    // noOcclusion() -- same reasoning as ABILITY_DEVELOPER/_PART below: a custom non-full-cube OBJ
    // master shouldn't act as a full opaque neighbor for chunk-mesh face culling.
    public static final DeferredBlock<MatrixBlock> MATRIX = BLOCKS.registerBlock("matrix", MatrixBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> 1));

    // The 7 non-master positions of the Matrix multiblock (2x2x2 cube) — same pattern as the
    // Ability Developer's part block, including noOcclusion() for the same reason.
    public static final DeferredBlock<MatrixPartBlock> MATRIX_PART = BLOCKS.registerBlock("matrix_part", MatrixPartBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .noLootTable());

    public static final DeferredBlock<NodeBlock> NODE_BASIC = BLOCKS.registerBlock("node_basic",
            properties -> new NodeBlock(properties, NodeTier.BASIC), nodeProperties());
    public static final DeferredBlock<NodeBlock> NODE_STANDARD = BLOCKS.registerBlock("node_standard",
            properties -> new NodeBlock(properties, NodeTier.STANDARD), nodeProperties());
    public static final DeferredBlock<NodeBlock> NODE_ADVANCED = BLOCKS.registerBlock("node_advanced",
            properties -> new NodeBlock(properties, NodeTier.ADVANCED), nodeProperties());

    // No recipe registered for this one — matches the original, which has none either (creative/
    // give-only test generator; see the porting plan).
    public static final DeferredBlock<CatEngineBlock> CAT_ENGINE = BLOCKS.registerBlock("cat_engine", CatEngineBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    // Rendered entirely by CatEngineBlockEntityRenderer as a flat sprite (see
                    // CatEngineBlock.getRenderShape) -- no block model geometry exists to occlude
                    // neighboring faces, matching the original's isOpaqueCube() == false.
                    .noOcclusion());

    // Mirrors cn.academy.block.block.BlockImagPhase -- a BlockFluidClassic there,
    // ImagPhaseLiquidBlock (a LiquidBlock + block entity, see that class doc for why) here (this
    // port's fluid framework is the standard modern one, not the original's now-removed
    // BlockFluidClassic). Same property shape as vanilla WATER/LAVA (see Blocks.java): replaceable,
    // no collision, destroyed by pistons, no loot table (fluids drop nothing on their own -- see
    // item.MatterUnitItem for how this liquid is actually collected). lightLevel(8) matches the
    // original's luminosity.
    public static final DeferredBlock<ImagPhaseLiquidBlock> IMAG_PHASE_LIQUID = BLOCKS.register("imag_phase_liquid",
            () -> new ImagPhaseLiquidBlock(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .replaceable()
                    .noCollission()
                    .strength(100.0f)
                    .pushReaction(PushReaction.DESTROY)
                    .noLootTable()
                    .liquid()
                    .lightLevel(state -> 8)
                    .sound(SoundType.EMPTY)));

    // BlockImagFusor: setHardness(3.0f); setHarvestLevel("pickaxe", 1) -- same stone tier as
    // METAL_FORMER. lightLevel mirrors getLightValue's real te.isWorking() ? 6 : 0 via the LIT
    // blockstate property (flipped by ImagFusorBlockEntity only on work start/stop).
    // Radio Noise's Cloning Tank (new content, see CloningTankBlock): basic grows level-1 clones,
    // advanced level-2. Same hardness/tool tier as the other machines.
    public static final DeferredBlock<org.academycraft.academycraft.block.CloningTankBlock> CLONING_TANK =
            BLOCKS.register("cloning_tank", () -> new org.academycraft.academycraft.block.CloningTankBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0f)
                            .sound(SoundType.METAL)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> state.getValue(org.academycraft.academycraft.block.CloningTankBlock.LIT) ? 7 : 0), false));
    public static final DeferredBlock<org.academycraft.academycraft.block.CloningTankBlock> CLONING_TANK_ADVANCED =
            BLOCKS.register("cloning_tank_advanced", () -> new org.academycraft.academycraft.block.CloningTankBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0f)
                            .sound(SoundType.METAL)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> state.getValue(org.academycraft.academycraft.block.CloningTankBlock.LIT) ? 7 : 0), true));

    // Upper two positions of the vertical Cloning Tank multiblock (invisible, solid, drops nothing).
    public static final DeferredBlock<org.academycraft.academycraft.block.CloningTankPartBlock> CLONING_TANK_PART =
            BLOCKS.registerBlock("cloning_tank_part", org.academycraft.academycraft.block.CloningTankPartBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.NONE)
                            .strength(3.0f)
                            .sound(SoundType.METAL)
                            .noOcclusion()
                            .noLootTable());

    // Vector Manipulation L5 supercomputer multiblock (SupercomputerBlockEntity): core + racks + cooling units.
    public static final DeferredBlock<org.academycraft.academycraft.block.SupercomputerCoreBlock> SUPERCOMPUTER_CORE =
            BLOCKS.registerBlock("supercomputer_core", org.academycraft.academycraft.block.SupercomputerCoreBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5.0f, 8.0f).sound(SoundType.METAL)
                            .requiresCorrectToolForDrops().lightLevel(st -> st.getValue(org.academycraft.academycraft.block.SupercomputerCoreBlock.ONLINE) ? 9 : 0));
    public static final DeferredBlock<FacingBlock> SERVER_RACK =
            BLOCKS.registerBlock("server_rack", FacingBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4.0f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops());
    public static final DeferredBlock<FacingBlock> COOLING_UNIT =
            BLOCKS.registerBlock("cooling_unit", FacingBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4.0f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops());

    // Schematic-gated crafting station (see FabricatorBlock).
    public static final DeferredBlock<org.academycraft.academycraft.block.FabricatorBlock> FABRICATOR =
            BLOCKS.registerBlock("fabricator", org.academycraft.academycraft.block.FabricatorBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0f)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops());

    public static final DeferredBlock<org.academycraft.academycraft.block.ImagFusorBlock> IMAG_FUSOR =
            BLOCKS.registerBlock("imag_fusor", org.academycraft.academycraft.block.ImagFusorBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0f)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> state.getValue(org.academycraft.academycraft.block.ImagFusorBlock.LIT) ? 6 : 0));

    // BlockPhaseGen: setHardness(2.5f); setHarvestLevel("pickaxe", 1). Now rendered via the real
    // ip_gen.obj model (see models/block/phase_gen.json/.obj) instead of a full cube_all fallback
    // -- noOcclusion() IS needed here, same reasoning as MATRIX/ABILITY_DEVELOPER above: a custom
    // non-full-cube OBJ shouldn't act as a full opaque neighbor for chunk-mesh face culling.
    public static final DeferredBlock<org.academycraft.academycraft.block.PhaseGenBlock> PHASE_GEN =
            BLOCKS.registerBlock("phase_gen", org.academycraft.academycraft.block.PhaseGenBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.5f)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops()
                            .noOcclusion());

    // BlockSolarGen: setHardness(1.5f); setHarvestLevel("pickaxe", 1). Same noOcclusion() as
    // PHASE_GEN above, same reason -- real solar.obj model, not a full cube.
    public static final DeferredBlock<org.academycraft.academycraft.block.SolarGenBlock> SOLAR_GEN =
            BLOCKS.registerBlock("solar_gen", org.academycraft.academycraft.block.SolarGenBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(1.5f)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops()
                            .noOcclusion());

    // BlockWindGenBase/Main/Pillar: setHardness(4.0f); setHarvestLevel("pickaxe", 2) -- iron tier,
    // same as ABILITY_DEVELOPER. noOcclusion() on all 3 real shapes -- none is a full cube (base is
    // a 2-tall thin pedestal, main a 1-wide rotor housing, pillar a thin post).
    public static final DeferredBlock<WindGenPartBlock> WINDGEN_PART = BLOCKS.registerBlock("windgen_part", WindGenPartBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .noLootTable());

    public static final DeferredBlock<WindGenPillarBlock> WINDGEN_PILLAR = BLOCKS.registerBlock("windgen_pillar", WindGenPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());

    public static final DeferredBlock<WindGenBaseBlock> WINDGEN_BASE = BLOCKS.registerBlock("windgen_base", WindGenBaseBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());

    public static final DeferredBlock<WindGenMainBlock> WINDGEN_MAIN = BLOCKS.registerBlock("windgen_main", WindGenMainBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());

    // Magnetic iron-sand carpet laid by a thrown iron_sand_jar -- see IronSandLayerBlock's own doc.
    // Strength/sound copied from vanilla snow layers' loose-granular feel (sand sound, near-instant
    // with a shovel). noLootTable() is deliberate: see the class doc's dupe reasoning.
    public static final DeferredBlock<IronSandLayerBlock> IRON_SAND_LAYER = BLOCKS.registerBlock("iron_sand_layer", IronSandLayerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY)
                    .strength(0.1f)
                    .sound(SoundType.SAND)
                    .replaceable()
                    .forceSolidOff()
                    .noLootTable()
                    .pushReaction(PushReaction.DESTROY));

    // Meltdowner Hard Electron Construct: temporary wall / foothold of hardened electrons (dissolves via scheduled tick).
    public static final DeferredBlock<ElectronWallBlock> ELECTRON_WALL = BLOCKS.registerBlock("electron_wall", ElectronWallBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_GREEN)
                    .strength(3.0f, 6.0f)
                    .sound(SoundType.AMETHYST)
                    .lightLevel(s -> 8)
                    .noOcclusion()
                    .isValidSpawn((st, l, p, t) -> false)
                    .isRedstoneConductor((st, l, p) -> false)
                    .isSuffocating((st, l, p) -> false)
                    .isViewBlocking((st, l, p) -> false)
                    .noLootTable()
                    .pushReaction(PushReaction.DESTROY));

    // ---- Academy City building set (city generator palette; assets from tools/gen_city_blocks.py) ----
    public static final DeferredBlock<Block> CITY_CONCRETE = BLOCKS.registerSimpleBlock("city_concrete", concrete(MapColor.SNOW));
    public static final DeferredBlock<Block> CITY_CONCRETE_GREY = BLOCKS.registerSimpleBlock("city_concrete_grey", concrete(MapColor.COLOR_LIGHT_GRAY));
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> CITY_CONCRETE_STAIRS = BLOCKS.registerBlock("city_concrete_stairs",
            p -> new net.minecraft.world.level.block.StairBlock(CITY_CONCRETE.get().defaultBlockState(), p), concrete(MapColor.SNOW));
    public static final DeferredBlock<Block> CRACKED_CITY_CONCRETE = BLOCKS.registerSimpleBlock("cracked_city_concrete", concrete(MapColor.STONE));
    public static final DeferredBlock<Block> MOSSY_CITY_CONCRETE = BLOCKS.registerSimpleBlock("mossy_city_concrete", concrete(MapColor.STONE));
    public static final DeferredBlock<Block> CONCRETE_PANEL = BLOCKS.registerSimpleBlock("concrete_panel", concrete(MapColor.QUARTZ));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> STEEL_BEAM = BLOCKS.registerBlock("steel_beam", net.minecraft.world.level.block.RotatedPillarBlock::new, steel());
    public static final DeferredBlock<Block> STEEL_GIRDER = BLOCKS.registerSimpleBlock("steel_girder", steel().noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false));
    public static final DeferredBlock<Block> STEEL_FLOOR_PLATE = BLOCKS.registerSimpleBlock("steel_floor_plate", steel());
    public static final DeferredBlock<net.minecraft.world.level.block.TransparentBlock> WINDOW_GLASS = BLOCKS.registerBlock("window_glass", net.minecraft.world.level.block.TransparentBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.6f).sound(SoundType.GLASS).noOcclusion().isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false));
    public static final DeferredBlock<Block> ASPHALT = BLOCKS.registerSimpleBlock("asphalt", concrete(MapColor.COLOR_BLACK));
    public static final DeferredBlock<Block> ROAD_PAINT = BLOCKS.registerSimpleBlock("road_paint", concrete(MapColor.SNOW));
    public static final DeferredBlock<Block> SIDEWALK_TILES = BLOCKS.registerSimpleBlock("sidewalk_tiles", concrete(MapColor.SAND));
    public static final DeferredBlock<Block> LIGHT_PANEL = BLOCKS.registerSimpleBlock("light_panel", BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.8f).sound(SoundType.GLASS).lightLevel(s -> 15));

    public static final DeferredBlock<StreetLampPostBlock> STREET_LAMP_POST = BLOCKS.registerBlock("street_lamp_post", StreetLampPostBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(2f, 6f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<StreetLampBlock> STREET_LAMP = BLOCKS.registerBlock("street_lamp", StreetLampBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(2f, 6f).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 15));

    // ---- furniture & decoration (2026-11-15) ----
    public static final DeferredBlock<BlackboardBlock> BLACKBOARD = BLOCKS.registerBlock("blackboard", BlackboardBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(1f).sound(SoundType.WOOD).noOcclusion());
    /** School desk: tabletop on metal legs (FACING = the way the pupil looks). */
    public static final DeferredBlock<FurnitureBlock> SCHOOL_DESK = BLOCKS.registerBlock("school_desk",
            p -> new FurnitureBlock(p, new double[]{0, 12, 0, 16, 14, 16}, new double[]{1, 0, 1, 3, 12, 3}, new double[]{13, 0, 1, 15, 12, 3},
                    new double[]{1, 0, 13, 3, 12, 15}, new double[]{13, 0, 13, 15, 12, 15}),
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1f).sound(SoundType.WOOD).noOcclusion());
    /** School chair: seat + backrest behind the sitter (FACING = the way the sitter looks). */
    public static final DeferredBlock<FurnitureBlock> SCHOOL_CHAIR = BLOCKS.registerBlock("school_chair",
            p -> new FurnitureBlock(p, new double[]{2, 7, 2, 14, 9, 14}, new double[]{2, 9, 12, 14, 16, 14},
                    new double[]{2, 0, 2, 4, 7, 4}, new double[]{12, 0, 2, 14, 7, 4}, new double[]{2, 0, 12, 4, 7, 14},
                    new double[]{12, 0, 12, 14, 7, 14}),
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1f).sound(SoundType.WOOD).noOcclusion());
    /** Painted floor markings (helipads, parking...): carpet-thin. */
    public static final DeferredBlock<net.minecraft.world.level.block.CarpetBlock> YELLOW_FLOOR_MARKING = BLOCKS.registerBlock("yellow_floor_marking",
            net.minecraft.world.level.block.CarpetBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.2f).sound(SoundType.STONE).noOcclusion());
    public static final DeferredBlock<net.minecraft.world.level.block.CarpetBlock> WHITE_FLOOR_MARKING = BLOCKS.registerBlock("white_floor_marking",
            net.minecraft.world.level.block.CarpetBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.2f).sound(SoundType.STONE).noOcclusion());
    /** Large floor pot (soil on top, in #minecraft:dirt so bushes / tall plants grow on it). */
    public static final DeferredBlock<ShapedBlock> LARGE_POT = BLOCKS.registerBlock("large_pot",
            p -> new ShapedBlock(p, 2, 0, 2, 14, 16, 14),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(1f).sound(SoundType.DECORATED_POT).noOcclusion());
    /** Concrete planter box (soil top, #minecraft:dirt): indoor bush beds. */
    public static final DeferredBlock<Block> PLANTER = BLOCKS.registerSimpleBlock("planter",
            BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.5f, 6f).sound(SoundType.STONE));

    /** Hospital privacy curtain (pane-like, walk-through). */
    public static final DeferredBlock<CurtainBlock> CURTAIN = BLOCKS.registerBlock("curtain", CurtainBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.3f).sound(SoundType.WOOL).noOcclusion());
    /** Desktop computer (monitor + keyboard) standing on a desk below (model sits 2 px low, on the desk top). */
    public static final DeferredBlock<FurnitureBlock> COMPUTER = BLOCKS.registerBlock("computer",
            p -> new FurnitureBlock(p, new double[]{1.5, 2, 3.25, 14.5, 11, 4.75}, new double[]{5, -2, 1.5, 11, 4.5, 5.5},
                    new double[]{3, -2, 9, 13, -1, 13}),
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1f).sound(SoundType.METAL).noOcclusion().noCollission());
    /** Shop display shelf (block entity shows items; city ones locked). */
    public static final DeferredBlock<DisplayShelfBlock> DISPLAY_SHELF = BLOCKS.registerBlock("display_shelf", DisplayShelfBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).noOcclusion());

    /** Big animated wall clock (school entrance; craftable). */
    public static final DeferredBlock<WallClockBlock> WALL_CLOCK = BLOCKS.registerBlock("wall_clock", WallClockBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1f).sound(SoundType.METAL).noOcclusion().noCollission());

    public static final DeferredBlock<NetworkTerminalBlock> NETWORK_TERMINAL = BLOCKS.registerBlock("network_terminal", NetworkTerminalBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4f, 12f).sound(SoundType.METAL).lightLevel(s -> 7));

    public static final DeferredBlock<SecurityGateBlock> SECURITY_GATE = BLOCKS.registerBlock("security_gate", SecurityGateBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(6f, 20f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<GlassDoorBlock> GLASS_DOOR = BLOCKS.registerBlock("glass_door", GlassDoorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5f, 6f).sound(SoundType.GLASS).noOcclusion());
    public static final DeferredBlock<BarbedWireBlock> BARBED_WIRE = BLOCKS.registerBlock("barbed_wire", BarbedWireBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f, 4f).sound(SoundType.CHAIN).noOcclusion().noCollission());

    public static final DeferredBlock<ScreeningDeviceBlock> SCREENING_DEVICE = BLOCKS.registerBlock("screening_device", ScreeningDeviceBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(4f, 12f).sound(SoundType.METAL).lightLevel(s -> 6));

    public static final DeferredBlock<VendingMachineBlock> VENDING_MACHINE = BLOCKS.registerBlock("vending_machine", VendingMachineBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(5f, 12f).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(VendingMachineBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER ? 9 : 0));

    private static BlockBehaviour.Properties concrete(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(1.8f, 6f).sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4f, 8f).sound(SoundType.METAL);
    }

    private ModBlocks() {
    }

    private static DeferredBlock<Block> ore(String name, MapColor mapColor, float hardness) {
        return BLOCKS.registerSimpleBlock(name,
                BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .strength(hardness, hardness)
                        .sound(SoundType.STONE)
                        .requiresCorrectToolForDrops());
    }

    // BlockNode's original constructor sets identical hardness/harvest-level across all 3
    // NodeType tiers (only capacity/bandwidth/range/userCapacity vary, see NodeTier) --
    // setHardness(2.5f); setHarvestLevel("pickaxe", 1) -- stone tier, see
    // data/minecraft/tags/block/needs_stone_tool. A fresh Properties instance per call, since
    // Properties objects aren't meant to be shared/reused across multiple block registrations.
    private static BlockBehaviour.Properties nodeProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_BLUE)
                .strength(2.5f)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops();
    }
}
