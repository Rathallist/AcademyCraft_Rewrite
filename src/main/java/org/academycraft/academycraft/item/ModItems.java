package org.academycraft.academycraft.item;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.vanilla.VanillaCategories;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.fluid.ModFluids;

import java.util.ArrayList;
import java.util.List;

/**
 * Plain items introduced by the resource/processing chain, plus the {@link BlockItem}s for
 * {@link ModBlocks}. See reference/AcademyCraft-original's {@code cn.academy.ACItems} for the
 * originals this mirrors (item names kept close to the original where they exist).
 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Academycraft.MODID);

    // Furnace-smelted materials. crystal_ore/reso_ore stay block-drop-only (matches the original --
    // reso_ore in particular has no smelting recipe at all, see reso_ore's loot table/recipe docs).
    // constraint_metal/imagsil_ore, the two blocks whose product is a genuine "ingot", now follow
    // vanilla's own post-1.17 iron/gold/copper convention instead: normal mining drops a RAW_* item
    // (see RAW_CONSTRAINT_METAL/RAW_IMAG_SILICON below), silk touch drops the ore block itself --
    // this is this port's own modernization, not in the 1.12 original, which had no raw-ore tier at
    // all and REFINEd straight from the ore block.
    public static final DeferredItem<Item> CRYSTAL_LOW = simple("crystal_low");
    public static final DeferredItem<Item> RESO_CRYSTAL = simple("reso_crystal");
    public static final DeferredItem<Item> IMAG_SILICON_INGOT = simple("imag_silicon_ingot");
    public static final DeferredItem<Item> CONSTRAINT_INGOT = simple("constraint_ingot");

    // Raw-mineral tier for constraint_metal/imagsil_ore (see the comment above) -- textures are
    // vanilla's raw_gold/prismarine_crystals sprites hue-shifted to this port's own constraint-metal
    // (warm bronze/tan) and imag-silicon (blue-violet) palettes, since neither has a real-world or
    // original-mod equivalent to source a texture from.
    public static final DeferredItem<Item> RAW_CONSTRAINT_METAL = simple("raw_constraint_metal");
    public static final DeferredItem<Item> RAW_IMAG_SILICON = simple("raw_imag_silicon");

    // Metal Former outputs (see cn.academy.crafting.MFIFRecipes for the authoritative recipe list)
    public static final DeferredItem<Item> CONSTRAINT_PLATE = simple("constraint_plate");
    // Port of the original's cn.academy.item.ItemMatrixCore's 3 damage-value tiers as 3 distinct
    // items (this port's usual replacement for 1.12 metadata subtypes -- see NodeBlock's class doc
    // for the same pattern applied to Node). MatrixBlockEntity.getCoreLevel() maps these to 1/2/3.
    // MATRIX_CORE/2/3 all now have real recipes (recipe/matrix_core*.json), nested the same way as
    // the original's mat_core#0/1/2 (each tier's recipe consumes the tier below it) -- unblocked now
    // that CRYSTAL_NORMAL/CRYSTAL_PURE exist (see below), Imag Fusor products.
    public static final DeferredItem<Item> MATRIX_CORE = simple("matrix_core");
    public static final DeferredItem<Item> MATRIX_CORE_2 = simple("matrix_core_2");
    public static final DeferredItem<Item> MATRIX_CORE_3 = simple("matrix_core_3");

    // Imag Fusor products (cn.academy.crafting.MFIFRecipes.init: crystal_low -[3000mB]-> normal
    // -[8000mB]-> pure). Feed MATRIX_CORE_2/3 and NODE_STANDARD/ADVANCED's recipes below.
    public static final DeferredItem<Item> CRYSTAL_NORMAL = simple("crystal_normal");
    public static final DeferredItem<Item> CRYSTAL_PURE = simple("crystal_pure");
    public static final DeferredItem<Item> IMAG_SILICON_WAFER = simple("imag_silicon_wafer");
    public static final DeferredItem<Item> IMAG_SILICON_PIECE = simple("imag_silicon_piece");
    public static final DeferredItem<Item> CALC_CHIP = simple("calc_chip");
    public static final DeferredItem<Item> REINFORCED_IRON_PLATE = simple("reinforced_iron_plate");

    // Vanilla-crafted component feeding the Metal Former's ETCH mode
    public static final DeferredItem<Item> DATA_CHIP = simple("data_chip");

    // City robot drops (crafting components for later gear) + spawn eggs.
    public static final DeferredItem<Item> ROBOT_SCRAP = simple("robot_scrap");
    public static final DeferredItem<Item> SERVO_MOTOR = simple("servo_motor");
    public static final DeferredItem<Item> CIRCUIT_BOARD = simple("circuit_board");
    public static final DeferredItem<Item> ROBOT_CORE = ITEMS.register("robot_core",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SECURITY_BOT_SPAWN_EGG = ITEMS.register("security_bot_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.SECURITY_BOT, 0x9AA0A8, 0xFF463C, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SECURITY_GUNNER_SPAWN_EGG = ITEMS.register("security_gunner_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.SECURITY_GUNNER, 0x9AA0A8, 0x5AE6FF, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> PATROL_DRONE_SPAWN_EGG = ITEMS.register("patrol_drone_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.PATROL_DRONE, 0x3E424A, 0xC47A28, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SENTRY_TURRET_SPAWN_EGG = ITEMS.register("sentry_turret_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.SENTRY_TURRET, 0x3E424A, 0x5AE6FF, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> HEAVY_MECH_SPAWN_EGG = ITEMS.register("heavy_mech_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.HEAVY_MECH, 0xC47A28, 0x3E424A, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> CITY_SECURITY_ROBOT_SPAWN_EGG = ITEMS.register("city_security_robot_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.CITY_SECURITY_ROBOT, 0xACB0B6, 0x78EBAA, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> CLEANING_ROBOT_SPAWN_EGG = ITEMS.register("cleaning_robot_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.CLEANING_ROBOT, 0xE4DEBA, 0xD6BE76, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SECURITY_CAMERA_SPAWN_EGG = ITEMS.register("security_camera_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.SECURITY_CAMERA, 0x3E424A, 0xFF463C, new Item.Properties()));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> STUDENT_SPAWN_EGG = ITEMS.register("student_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.STUDENT, 0xD2BE96, 0x6E7080, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> JUDGMENT_SPAWN_EGG = ITEMS.register("judgment_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.JUDGMENT, 0xD2BE96, 0x3CA046, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> ANTI_SKILL_SPAWN_EGG = ITEMS.register("anti_skill_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.ANTI_SKILL, 0x222E4E, 0x3E4E70, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> ESPER_HUNTER_SPAWN_EGG = ITEMS.register("esper_hunter_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.ESPER_HUNTER, 0xD2BE96, 0x4FB4F0, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> DESK_CLERK_SPAWN_EGG = ITEMS.register("desk_clerk_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.DESK_CLERK, 0xEEF0F2, 0x4FA3C7, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> MISSION_GIVER_SPAWN_EGG = ITEMS.register("mission_giver_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(org.academycraft.academycraft.entity.ModEntityTypes.MISSION_GIVER, 0xEEF0F2, 0x3C4678, new Item.Properties()));

    // Port of cn.academy.item.ItemMatterUnit (stacksTo(16) matches the original's
    // setMaxStackSize(16)) -- see MatterUnitItem for its real "recover Imag Phase Liquid from the
    // world, place it back" behavior. Still also a required crafting ingredient for the (currently
    // simplified) Metal Former recipe, same as before.
    public static final DeferredItem<MatterUnitItem> MATTER_UNIT =
            ITEMS.register("matter_unit", () -> new MatterUnitItem(new Item.Properties().stacksTo(16)));

    // Creative/testing-only bucket for fluid.ModFluids.IMAG_PHASE_LIQUID_SOURCE -- the original had
    // no bucket for this fluid at all (see MatterUnitItem's class doc for the real, survival-facing
    // way to move it around); this exists purely so the fluid can actually be placed for testing
    // without natural worldgen or a /setblock. No crafting recipe -- creative-tab/give only, same
    // "creative-only test generator" precedent as block.ModBlocks.CAT_ENGINE. Texture is a real
    // vanilla water_bucket.png with only its blue liquid pixels (detected by blue-channel dominance,
    // not hand-repainted) recolored near-black to match the fluid -- the bucket/handle pixels are
    // untouched vanilla art, same "reuse and reskin" approach vanilla itself uses for lava_bucket.
    public static final DeferredItem<BucketItem> IMAG_PHASE_LIQUID_BUCKET =
            ITEMS.register("imag_phase_liquid_bucket", () -> new BucketItem(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get(),
                    new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

    // Metal Former recipes for these three are in cn.academy.ability.vanilla.VanillaCategories.init
    // (not MFIFRecipes -- easy to miss). needle is still a plain item (its original 1.5x damage bonus lives
    // inside ThreateningTeleport, not built). silbarn is ammo for Meltdowner's Silicon Burn, which launches it
    // (entity.SilbarnEntity) -- user design 2026-11-18: no longer thrown by hand. Coin's own
    // real behavior (a tossed, physics-animated coin -- see entity.CoinThrowEntity) is built.
    public static final DeferredItem<Item> NEEDLE = simple("needle");
    public static final DeferredItem<CoinItem> COIN = ITEMS.register("coin", () -> new CoinItem(new Item.Properties()));
    public static final DeferredItem<Item> SILBARN = simple("silbarn");

    // Portable iron sand for the Magnetism path's sand skills (real user design, 2026-11-11: "use the
    // metal former to transform iron into fine powder in a jar/tube that you can throw to the
    // ground"). Metal Former REFINE: iron_ingot -> iron_powder x2; crafting: 4 powder + glass bottle
    // -> iron_sand_jar. Throwing the jar lays IRON_SAND_LAYER over a 3x3 patch (IronSandJarEntity).
    // Textures are vanilla gunpowder.png / experience_bottle.png luminance-remapped to a dark iron
    // palette (cork pixels kept), same "reskin real vanilla art" approach as IMAG_PHASE_LIQUID_BUCKET.
    public static final DeferredItem<Item> IRON_POWDER = simple("iron_powder");
    public static final DeferredItem<IronSandJarItem> IRON_SAND_JAR =
            ITEMS.register("iron_sand_jar", () -> new IronSandJarItem(new Item.Properties().stacksTo(16)));
    // Creative/testing convenience only (no recipe) -- survival gets layers from the jar.
    public static final DeferredItem<BlockItem> IRON_SAND_LAYER = blockItem("iron_sand_layer", ModBlocks.IRON_SAND_LAYER);

    // Block items
    public static final DeferredItem<BlockItem> CRYSTAL_ORE = blockItem("crystal_ore", ModBlocks.CRYSTAL_ORE);
    public static final DeferredItem<BlockItem> RESO_ORE = blockItem("reso_ore", ModBlocks.RESO_ORE);
    public static final DeferredItem<BlockItem> IMAGSIL_ORE = blockItem("imagsil_ore", ModBlocks.IMAGSIL_ORE);
    // Academy City building set
    public static final DeferredItem<BlockItem> CITY_CONCRETE = blockItem("city_concrete", ModBlocks.CITY_CONCRETE);
    public static final DeferredItem<BlockItem> CITY_CONCRETE_GREY = blockItem("city_concrete_grey", ModBlocks.CITY_CONCRETE_GREY);
    public static final DeferredItem<BlockItem> CITY_CONCRETE_STAIRS = blockItem("city_concrete_stairs", ModBlocks.CITY_CONCRETE_STAIRS);
    public static final DeferredItem<BlockItem> CRACKED_CITY_CONCRETE = blockItem("cracked_city_concrete", ModBlocks.CRACKED_CITY_CONCRETE);
    public static final DeferredItem<BlockItem> MOSSY_CITY_CONCRETE = blockItem("mossy_city_concrete", ModBlocks.MOSSY_CITY_CONCRETE);
    public static final DeferredItem<BlockItem> CONCRETE_PANEL = blockItem("concrete_panel", ModBlocks.CONCRETE_PANEL);
    public static final DeferredItem<BlockItem> STEEL_BEAM = blockItem("steel_beam", ModBlocks.STEEL_BEAM);
    public static final DeferredItem<BlockItem> STEEL_GIRDER = blockItem("steel_girder", ModBlocks.STEEL_GIRDER);
    public static final DeferredItem<BlockItem> STEEL_FLOOR_PLATE = blockItem("steel_floor_plate", ModBlocks.STEEL_FLOOR_PLATE);
    public static final DeferredItem<BlockItem> WINDOW_GLASS = blockItem("window_glass", ModBlocks.WINDOW_GLASS);
    public static final DeferredItem<BlockItem> ASPHALT = blockItem("asphalt", ModBlocks.ASPHALT);
    public static final DeferredItem<BlockItem> ROAD_PAINT = blockItem("road_paint", ModBlocks.ROAD_PAINT);
    public static final DeferredItem<BlockItem> SIDEWALK_TILES = blockItem("sidewalk_tiles", ModBlocks.SIDEWALK_TILES);
    public static final DeferredItem<BlockItem> LIGHT_PANEL = blockItem("light_panel", ModBlocks.LIGHT_PANEL);
    public static final DeferredItem<BlockItem> STREET_LAMP_POST = blockItem("street_lamp_post", ModBlocks.STREET_LAMP_POST);
    public static final DeferredItem<BlockItem> STREET_LAMP = blockItem("street_lamp", ModBlocks.STREET_LAMP);
    public static final DeferredItem<BlockItem> WALL_CLOCK = blockItem("wall_clock", ModBlocks.WALL_CLOCK);
    public static final DeferredItem<BlockItem> BLACKBOARD = blockItem("blackboard", ModBlocks.BLACKBOARD);
    public static final DeferredItem<BlockItem> SCHOOL_DESK = blockItem("school_desk", ModBlocks.SCHOOL_DESK);
    public static final DeferredItem<BlockItem> SCHOOL_CHAIR = blockItem("school_chair", ModBlocks.SCHOOL_CHAIR);
    public static final DeferredItem<BlockItem> YELLOW_FLOOR_MARKING = blockItem("yellow_floor_marking", ModBlocks.YELLOW_FLOOR_MARKING);
    public static final DeferredItem<BlockItem> WHITE_FLOOR_MARKING = blockItem("white_floor_marking", ModBlocks.WHITE_FLOOR_MARKING);
    public static final DeferredItem<BlockItem> LARGE_POT = blockItem("large_pot", ModBlocks.LARGE_POT);
    public static final DeferredItem<BlockItem> PLANTER = blockItem("planter", ModBlocks.PLANTER);
    public static final DeferredItem<BlockItem> CURTAIN = blockItem("curtain", ModBlocks.CURTAIN);
    public static final DeferredItem<BlockItem> COMPUTER = blockItem("computer", ModBlocks.COMPUTER);
    public static final DeferredItem<BlockItem> DISPLAY_SHELF = blockItem("display_shelf", ModBlocks.DISPLAY_SHELF);
    public static final DeferredItem<BlockItem> NETWORK_TERMINAL = blockItem("network_terminal", ModBlocks.NETWORK_TERMINAL);
    // Contract (Phase 4a) quest items.
    public static final DeferredItem<Item> RESEARCH_DATA = simple("research_data");
    /** Dark Side initiation proof (SCHOOL / GROUP jobs): only in working-city chests, so getting one is theft. */
    public static final DeferredItem<Item> CLASSIFIED_FILE = ITEMS.registerSimpleItem("classified_file",
            new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    // Camera links (Teleporter Asport / Cameras app, user 2026-12-01).
    public static final DeferredItem<PersonalCameraItem> PERSONAL_CAMERA = ITEMS.registerItem("personal_camera",
            PersonalCameraItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<CameraHackingToolItem> CAMERA_HACKING_TOOL = ITEMS.registerItem("camera_hacking_tool",
            CameraHackingToolItem::new, new Item.Properties().durability(32).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    public static final DeferredItem<Item> SEALED_PACKAGE = ITEMS.register("sealed_package",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    // Phase 5b vending machine drinks / snack.
    public static final DeferredItem<Item> COCONUT_CIDER = ITEMS.register("coconut_cider", () -> new VendingDrinkItem(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.3f).alwaysEdible()
                    .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 1200, 0), 1f).build()), 0f));
    public static final DeferredItem<Item> STRAWBERRY_ODEN = ITEMS.register("strawberry_oden", () -> new VendingDrinkItem(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(6).saturationModifier(0.6f).alwaysEdible()
                    .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.CONFUSION, 100, 0), 0.5f).build()), 0f));
    public static final DeferredItem<Item> BLACK_BEAN_CIDER = ITEMS.register("black_bean_cider", () -> new VendingDrinkItem(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.2f).alwaysEdible().build()), 0.3f));
    public static final DeferredItem<Item> ACADEMY_ENERGY = ITEMS.register("academy_energy", () -> new VendingDrinkItem(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(0.1f).alwaysEdible()
                    .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DIG_SPEED, 1800, 0), 1f).build()), 0f));
    public static final DeferredItem<Item> MELON_BREAD = ITEMS.register("melon_bread", () -> new Item(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(5).saturationModifier(0.6f).build())));
    public static final DeferredItem<BlockItem> VENDING_MACHINE = ITEMS.register("vending_machine",
            () -> new net.minecraft.world.item.DoubleHighBlockItem(ModBlocks.VENDING_MACHINE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> SECURITY_GATE = blockItem("security_gate", ModBlocks.SECURITY_GATE);
    public static final DeferredItem<BlockItem> SCREENING_DEVICE = blockItem("screening_device", ModBlocks.SCREENING_DEVICE);
    public static final DeferredItem<BlockItem> GLASS_DOOR = blockItem("glass_door", ModBlocks.GLASS_DOOR);
    public static final DeferredItem<BlockItem> BARBED_WIRE = blockItem("barbed_wire", ModBlocks.BARBED_WIRE);
    public static final DeferredItem<BlockItem> CONSTRAINT_METAL = blockItem("constraint_metal", ModBlocks.CONSTRAINT_METAL);
    public static final DeferredItem<BlockItem> MACHINE_FRAME = blockItem("machine_frame", ModBlocks.MACHINE_FRAME);
    public static final DeferredItem<BlockItem> METAL_FORMER = blockItem("metal_former", ModBlocks.METAL_FORMER);
    public static final DeferredItem<BlockItem> ABILITY_DEVELOPER = blockItem("ability_developer", ModBlocks.ABILITY_DEVELOPER);
    public static final DeferredItem<BlockItem> ABILITY_DEVELOPER_ADVANCED = blockItem("ability_developer_advanced", ModBlocks.ABILITY_DEVELOPER_ADVANCED);
    public static final DeferredItem<BlockItem> MATRIX = blockItem("matrix", ModBlocks.MATRIX);
    public static final DeferredItem<BlockItem> NODE_BASIC = blockItem("node_basic", ModBlocks.NODE_BASIC);
    public static final DeferredItem<BlockItem> NODE_STANDARD = blockItem("node_standard", ModBlocks.NODE_STANDARD);
    public static final DeferredItem<BlockItem> NODE_ADVANCED = blockItem("node_advanced", ModBlocks.NODE_ADVANCED);
    public static final DeferredItem<BlockItem> CAT_ENGINE = blockItem("cat_engine", ModBlocks.CAT_ENGINE);
    public static final DeferredItem<BlockItem> IMAG_FUSOR = blockItem("imag_fusor", ModBlocks.IMAG_FUSOR);
    public static final DeferredItem<BlockItem> CLONING_TANK = blockItem("cloning_tank", ModBlocks.CLONING_TANK);
    public static final DeferredItem<BlockItem> CLONING_TANK_ADVANCED = blockItem("cloning_tank_advanced", ModBlocks.CLONING_TANK_ADVANCED);

    // Radio Noise cloning chain (new content, 2026-11-11): syringe -> blood sample, plus the tank's
    // two new costly components.
    public static final DeferredItem<SyringeItem> SYRINGE =
            ITEMS.register("syringe", () -> new SyringeItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BloodSampleItem> BLOOD_SAMPLE =
            ITEMS.register("blood_sample", () -> new BloodSampleItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> BIO_CULTURE_CELL = simple("bio_culture_cell");
    public static final DeferredItem<BlockItem> FABRICATOR = blockItem("fabricator", ModBlocks.FABRICATOR);
    public static final DeferredItem<BlockItem> SUPERCOMPUTER_CORE = blockItem("supercomputer_core", ModBlocks.SUPERCOMPUTER_CORE);
    public static final DeferredItem<BlockItem> SERVER_RACK = blockItem("server_rack", ModBlocks.SERVER_RACK);
    public static final DeferredItem<BlockItem> COOLING_UNIT = blockItem("cooling_unit", ModBlocks.COOLING_UNIT);
    public static final DeferredItem<ChokerItem> VECTOR_CHOKER = ITEMS.registerItem("vector_choker", ChokerItem::new, new Item.Properties());
    public static final DeferredItem<SchematicItem> SCHEMATIC =
            ITEMS.register("schematic", () -> new SchematicItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> NEURAL_IMPRINT_CHIP = simple("neural_imprint_chip");
    public static final DeferredItem<BlockItem> PHASE_GEN = blockItem("phase_gen", ModBlocks.PHASE_GEN);
    public static final DeferredItem<BlockItem> SOLAR_GEN = blockItem("solar_gen", ModBlocks.SOLAR_GEN);
    public static final DeferredItem<BlockItem> WINDGEN_PILLAR = blockItem("windgen_pillar", ModBlocks.WINDGEN_PILLAR);
    public static final DeferredItem<BlockItem> WINDGEN_BASE = blockItem("windgen_base", ModBlocks.WINDGEN_BASE);
    public static final DeferredItem<BlockItem> WINDGEN_MAIN = blockItem("windgen_main", ModBlocks.WINDGEN_MAIN);

    // cn.academy.ACItems' windgen_fan: maxStackSize(1), maxDamage(100) -- ported as durability(100)
    // for the real item-bar visual only; nothing in the original ever actually damages this item
    // (no wear-on-use logic exists in TileWindGenMain), so no decay logic here either, a deliberate
    // scope cut matching what the original shipped, not an omission.
    public static final DeferredItem<Item> WINDGEN_FAN =
            ITEMS.register("windgen_fan", () -> new Item(new Item.Properties().stacksTo(1).durability(100)));

    // Consumable, one-time-use item that permanently unlocks the Data Terminal UI (keybind-opened,
    // see client.KeyBindings/client.screen.TerminalScreen) on the player who uses it.
    public static final DeferredItem<DataTerminalItem> TERMINAL_INSTALLER =
            ITEMS.register("terminal_installer", () -> new DataTerminalItem(new Item.Properties()));

    // Recipe-graph prerequisites for the three app installers below (cn.academy's own
    // info_component/resonance_component).
    public static final DeferredItem<Item> INFO_COMPONENT = simple("info_component");
    public static final DeferredItem<Item> RESONANCE_COMPONENT = simple("resonance_component");

    // Recipe-graph prerequisites for the Portable Ability Developer (cn.academy's
    // energy_unit/brain_component/energy_convert_component, see default.recipe lines 97/190/201) --
    // energy_unit only gets the crystal_low-tier recipe. The original's crystal_normal/crystal_pure
    // variants (default.recipe lines 103/109) just crafted a bigger STACK of energy_unit (count 2/4)
    // for the same recipe shape; this port's EnergyUnitItem is stacksTo(1) (it carries a per-stack
    // ENERGY component, see EnergyItemBase), so an oversized stack from those variants would be
    // invalid state rather than "more energy" -- skipped rather than ported broken.
    public static final DeferredItem<EnergyUnitItem> ENERGY_UNIT =
            ITEMS.register("energy_unit", () -> new EnergyUnitItem(new Item.Properties()));
    public static final DeferredItem<Item> BRAIN_COMPONENT = simple("brain_component");
    public static final DeferredItem<Item> ENERGY_CONVERT_COMPONENT = simple("energy_convert_component");

    public static final DeferredItem<DeveloperPortableItem> DEVELOPER_PORTABLE =
            ITEMS.register("developer_portable", () -> new DeveloperPortableItem(new Item.Properties()));

    // cn.academy.item.ItemInductionFactor's 4 category subtypes, one item per
    // ability.vanilla.VanillaCategories constant (see InductionFactorItem's class doc for why this
    // port uses 4 items instead of 4 damage values). Rare dungeon loot (see loot table injection),
    // no crafting recipe -- matches the original, which never gave these one either.
    public static final DeferredItem<InductionFactorItem> FACTOR_ELECTROMASTER = ITEMS.register(
            "factor_electromaster", () -> new InductionFactorItem(VanillaCategories.ELECTROMASTER, new Item.Properties()));
    public static final DeferredItem<InductionFactorItem> FACTOR_MELTDOWNER = ITEMS.register(
            "factor_meltdowner", () -> new InductionFactorItem(VanillaCategories.MELTDOWNER, new Item.Properties()));
    public static final DeferredItem<InductionFactorItem> FACTOR_TELEPORTER = ITEMS.register(
            "factor_teleporter", () -> new InductionFactorItem(VanillaCategories.TELEPORTER, new Item.Properties()));
    public static final DeferredItem<InductionFactorItem> FACTOR_VECMANIP = ITEMS.register(
            "factor_vecmanip", () -> new InductionFactorItem(VanillaCategories.VECMANIP, new Item.Properties()));

    /** All 4 {@link InductionFactorItem}s, for the creative tab / reset-action inventory scan. */
    public static final List<DeferredItem<InductionFactorItem>> INDUCTION_FACTORS =
            List.of(FACTOR_ELECTROMASTER, FACTOR_MELTDOWNER, FACTOR_TELEPORTER, FACTOR_VECMANIP);

    // cn.academy.item.ItemMagneticCoil -- see MagneticCoilItem's class doc.
    public static final DeferredItem<MagneticCoilItem> MAGNETIC_COIL =
            ITEMS.register("magnetic_coil", () -> new MagneticCoilItem(new Item.Properties()));

    // Consumable Data Terminal app installers (see ItemApp) -- each adds one app id to the
    // player's TerminalData.installedApps set, which client.screen.TerminalScreen reads to add
    // the app's tile.
    public static final DeferredItem<ItemApp> APP_SKILL_TREE =
            ITEMS.register("app_skill_tree", () -> new ItemApp("skill_tree", new Item.Properties()));
    public static final DeferredItem<ItemApp> APP_MEDIA_PLAYER =
            ITEMS.register("app_media_player", () -> new ItemApp("media_player", new Item.Properties()));
    public static final DeferredItem<ItemApp> APP_FREQ_TRANSMITTER =
            ITEMS.register("app_freq_transmitter", () -> new ItemApp("freq_transmitter", new Item.Properties()));

    // Media Player track unlocks (see item.MediaTrackItem). Track ids match sound.ModSounds'
    // media.* SoundEvents.
    public static final DeferredItem<MediaTrackItem> MEDIA_ONLY_MY_RAILGUN =
            ITEMS.register("media_only_my_railgun", () -> new MediaTrackItem("only_my_railgun", new Item.Properties()));
    public static final DeferredItem<MediaTrackItem> MEDIA_LEVEL5_JUDGELIGHT =
            ITEMS.register("media_level5_judgelight", () -> new MediaTrackItem("level5_judgelight", new Item.Properties()));
    public static final DeferredItem<MediaTrackItem> MEDIA_SISTERS_NOISE =
            ITEMS.register("media_sisters_noise", () -> new MediaTrackItem("sisters_noise", new Item.Properties()));

    // Every vanilla music disc's own id -- see MEDIA_DISCS below.
    private static final List<String> VANILLA_DISC_IDS = List.of(
            "5", "11", "13", "blocks", "cat", "chirp", "far", "mall", "mellohi", "pigstep",
            "stal", "strad", "wait", "ward", "otherside", "relic", "creator", "creator_music_box", "precipice"
    );

    // One consumable unlock item per vanilla music disc (see item.MediaTrackItem) -- the Metal
    // Former's ETCH mode (recipe/metal_former/etch_media_disc_*.json) turns the vanilla disc itself
    // into the matching item, which then unlocks that disc's own vanilla SoundEvent for Media
    // Player playback (see client.MediaPlayerState) -- entirely Mojang's own bundled audio, unlike
    // MEDIA_ONLY_MY_RAILGUN/LEVEL5_JUDGELIGHT/SISTERS_NOISE above. A plain list (not individually
    // named fields, unlike every other item here) since nothing else in code needs to name one of
    // these 19 specifically -- TerminalScreen/the creative tab both just iterate it.
    public static final List<DeferredItem<MediaTrackItem>> MEDIA_DISCS = registerMediaDiscs();

    private static List<DeferredItem<MediaTrackItem>> registerMediaDiscs() {
        List<DeferredItem<MediaTrackItem>> list = new ArrayList<>();
        for (String discId : VANILLA_DISC_IDS) {
            String trackId = "disc_" + discId;
            list.add(ITEMS.register("media_" + trackId, () -> new MediaTrackItem(trackId, new Item.Properties())));
        }
        return list;
    }

    private ModItems() {
    }

    /** Exposes every {@link EnergyItemBase} subclass's stored charge through the standard item energy capability. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, ctx) -> DEVELOPER_PORTABLE.get().createEnergyStorage(stack),
                DEVELOPER_PORTABLE.get());
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, ctx) -> ENERGY_UNIT.get().createEnergyStorage(stack),
                ENERGY_UNIT.get());
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, ctx) -> org.academycraft.academycraft.weapon.WeaponItems.STUN_GUN.get().createEnergyStorage(stack),
                org.academycraft.academycraft.weapon.WeaponItems.STUN_GUN.get());
    }

    static {
        org.academycraft.academycraft.weapon.WeaponItems.init(); // Phase 6 guns + magazines
        org.academycraft.academycraft.armor.ArmorItems.init(); // Phase 6b armour
    }

    /** Body implants (Phase 5c), one item per {@link org.academycraft.academycraft.implant.Implant}. */
    public static final java.util.Map<org.academycraft.academycraft.implant.Implant, DeferredItem<org.academycraft.academycraft.implant.ImplantItem>> IMPLANTS;

    static {
        var m = new java.util.EnumMap<org.academycraft.academycraft.implant.Implant, DeferredItem<org.academycraft.academycraft.implant.ImplantItem>>(
                org.academycraft.academycraft.implant.Implant.class);
        for (var implant : org.academycraft.academycraft.implant.Implant.values()) {
            m.put(implant, ITEMS.register(implant.itemId(), () -> new org.academycraft.academycraft.implant.ImplantItem(implant)));
        }
        IMPLANTS = java.util.Collections.unmodifiableMap(m);
    }

    public static ItemStack implant(org.academycraft.academycraft.implant.Implant implant) {
        return new ItemStack(IMPLANTS.get(implant).get());
    }

    private static DeferredItem<Item> simple(String name) {
        return ITEMS.registerSimpleItem(name);
    }

    private static DeferredItem<BlockItem> blockItem(String name, net.neoforged.neoforge.registries.DeferredBlock<? extends net.minecraft.world.level.block.Block> block) {
        return ITEMS.registerSimpleBlockItem(name, block);
    }
}
