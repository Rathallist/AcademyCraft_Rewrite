package org.academycraft.academycraft;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.item.SchematicItem;

/**
 * AcademyCraft's creative tabs (user request 2026-11-14), in order: building blocks, machines, components,
 * raw materials, spawn eggs, tools & weapons, miscellaneous (the "sort later" bucket). New content: add it to
 * the matching list below.
 */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Academycraft.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> BUILDING = tab("building_blocks", CreativeModeTabs.SPAWN_EGGS,
            () -> new ItemStack(ModItems.CITY_CONCRETE.get()), (p, out) -> {
                out.accept(ModItems.CITY_CONCRETE);
                out.accept(ModItems.CITY_CONCRETE_GREY);
                out.accept(ModItems.CITY_CONCRETE_STAIRS);
                out.accept(ModItems.CRACKED_CITY_CONCRETE);
                out.accept(ModItems.MOSSY_CITY_CONCRETE);
                out.accept(ModItems.CONCRETE_PANEL);
                out.accept(ModItems.STEEL_BEAM);
                out.accept(ModItems.STEEL_GIRDER);
                out.accept(ModItems.STEEL_FLOOR_PLATE);
                out.accept(ModItems.WINDOW_GLASS);
                out.accept(ModItems.ASPHALT);
                out.accept(ModItems.ROAD_PAINT);
                out.accept(ModItems.SIDEWALK_TILES);
                out.accept(ModItems.LIGHT_PANEL);
                out.accept(ModItems.STREET_LAMP_POST);
                out.accept(ModItems.STREET_LAMP);
                out.accept(ModItems.WALL_CLOCK);
                out.accept(ModItems.BLACKBOARD);
                out.accept(ModItems.SCHOOL_DESK);
                out.accept(ModItems.SCHOOL_CHAIR);
                out.accept(ModItems.YELLOW_FLOOR_MARKING);
                out.accept(ModItems.WHITE_FLOOR_MARKING);
                out.accept(ModItems.LARGE_POT);
                out.accept(ModItems.PLANTER);
                out.accept(ModItems.CURTAIN);
                out.accept(ModItems.COMPUTER);
                out.accept(ModItems.DISPLAY_SHELF);
                out.accept(ModItems.NETWORK_TERMINAL);
                out.accept(ModItems.SECURITY_GATE);
                out.accept(ModItems.GLASS_DOOR);
                out.accept(ModItems.BARBED_WIRE);
            });

    // The id "academycraft_tab" is kept for the main (machines) tab.
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MACHINES = tab("academycraft_tab", "machines", BUILDING.getKey().location(),
            () -> new ItemStack(ModBlocks.ABILITY_DEVELOPER.get()), (p, out) -> {
                out.accept(ModItems.MACHINE_FRAME);
                out.accept(ModItems.ABILITY_DEVELOPER);
                out.accept(ModItems.ABILITY_DEVELOPER_ADVANCED);
                out.accept(ModItems.SCREENING_DEVICE);
                out.accept(ModItems.METAL_FORMER);
                out.accept(ModItems.IMAG_FUSOR);
                out.accept(ModItems.FABRICATOR);
                out.accept(ModItems.SUPERCOMPUTER_CORE);
                out.accept(ModItems.SERVER_RACK);
                out.accept(ModItems.COOLING_UNIT);
                out.accept(ModItems.VECTOR_CHOKER);
                out.accept(ModItems.CLONING_TANK);
                out.accept(ModItems.CLONING_TANK_ADVANCED);
                out.accept(ModItems.MATRIX);
                out.accept(ModItems.NODE_BASIC);
                out.accept(ModItems.NODE_STANDARD);
                out.accept(ModItems.NODE_ADVANCED);
                out.accept(ModItems.CAT_ENGINE);
                out.accept(ModItems.PHASE_GEN);
                out.accept(ModItems.SOLAR_GEN);
                out.accept(ModItems.WINDGEN_BASE);
                out.accept(ModItems.WINDGEN_PILLAR);
                out.accept(ModItems.WINDGEN_MAIN);
            });

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> COMPONENTS = tab("components", MACHINES.getKey().location(),
            () -> new ItemStack(ModItems.CALC_CHIP.get()), (p, out) -> {
                out.accept(ModItems.CONSTRAINT_PLATE);
                out.accept(ModItems.REINFORCED_IRON_PLATE);
                out.accept(ModItems.IMAG_SILICON_WAFER);
                out.accept(ModItems.IMAG_SILICON_PIECE);
                out.accept(ModItems.DATA_CHIP);
                out.accept(ModItems.CALC_CHIP);
                out.accept(ModItems.MATRIX_CORE);
                out.accept(ModItems.MATRIX_CORE_2);
                out.accept(ModItems.MATRIX_CORE_3);
                out.accept(ModItems.INFO_COMPONENT);
                out.accept(ModItems.RESONANCE_COMPONENT);
                out.accept(ModItems.BRAIN_COMPONENT);
                out.accept(ModItems.ENERGY_CONVERT_COMPONENT);
                out.accept(ModItems.ENERGY_UNIT);
                out.accept(fullyCharged(ModItems.ENERGY_UNIT.get()));
                out.accept(ModItems.WINDGEN_FAN);
                out.accept(ModItems.SERVO_MOTOR);
                out.accept(ModItems.CIRCUIT_BOARD);
                out.accept(ModItems.ROBOT_CORE);
                ModItems.IMPLANTS.values().forEach(out::accept);
                out.accept(ModItems.BIO_CULTURE_CELL);
                out.accept(ModItems.NEURAL_IMPRINT_CHIP);
            });

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MATERIALS = tab("raw_materials", COMPONENTS.getKey().location(),
            () -> new ItemStack(ModItems.CRYSTAL_LOW.get()), (p, out) -> {
                out.accept(ModItems.CRYSTAL_ORE);
                out.accept(ModItems.RESO_ORE);
                out.accept(ModItems.IMAGSIL_ORE);
                out.accept(ModItems.CONSTRAINT_METAL);
                out.accept(ModItems.CRYSTAL_LOW);
                out.accept(ModItems.CRYSTAL_NORMAL);
                out.accept(ModItems.CRYSTAL_PURE);
                out.accept(ModItems.RESO_CRYSTAL);
                out.accept(ModItems.RAW_IMAG_SILICON);
                out.accept(ModItems.IMAG_SILICON_INGOT);
                out.accept(ModItems.RAW_CONSTRAINT_METAL);
                out.accept(ModItems.CONSTRAINT_INGOT);
                out.accept(ModItems.IRON_POWDER);
                out.accept(ModItems.ROBOT_SCRAP);
                out.accept(ModItems.BLOOD_SAMPLE);
                out.accept(ModItems.MATTER_UNIT);
                out.accept(filledMatterUnit());
                out.accept(ModItems.IMAG_PHASE_LIQUID_BUCKET);
            });

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> EGGS = tab("spawn_eggs", MATERIALS.getKey().location(),
            () -> new ItemStack(ModItems.CITY_SECURITY_ROBOT_SPAWN_EGG.get()), (p, out) -> {
                out.accept(ModItems.CITY_SECURITY_ROBOT_SPAWN_EGG);
                out.accept(ModItems.CLEANING_ROBOT_SPAWN_EGG);
                out.accept(ModItems.SECURITY_CAMERA_SPAWN_EGG);
                out.accept(ModItems.STUDENT_SPAWN_EGG);
                out.accept(ModItems.JUDGMENT_SPAWN_EGG);
                out.accept(ModItems.ANTI_SKILL_SPAWN_EGG);
                out.accept(ModItems.ESPER_HUNTER_SPAWN_EGG);
                out.accept(ModItems.MISSION_GIVER_SPAWN_EGG);
                out.accept(ModItems.DESK_CLERK_SPAWN_EGG);
                out.accept(ModItems.SECURITY_BOT_SPAWN_EGG);
                out.accept(ModItems.SECURITY_GUNNER_SPAWN_EGG);
                out.accept(ModItems.PATROL_DRONE_SPAWN_EGG);
                out.accept(ModItems.SENTRY_TURRET_SPAWN_EGG);
                out.accept(ModItems.HEAVY_MECH_SPAWN_EGG);
            });

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TOOLS = tab("tools_weapons", EGGS.getKey().location(),
            () -> new ItemStack(ModItems.DEVELOPER_PORTABLE.get()), (p, out) -> {
                out.accept(ModItems.DEVELOPER_PORTABLE);
                out.accept(fullyCharged(ModItems.DEVELOPER_PORTABLE.get()));
                out.accept(ModItems.TERMINAL_INSTALLER);
                out.accept(ModItems.MAGNETIC_COIL);
                ModItems.INDUCTION_FACTORS.forEach(out::accept);
                out.accept(ModItems.COIN);
                out.accept(ModItems.NEEDLE);
                out.accept(ModItems.SILBARN);
                out.accept(ModItems.IRON_SAND_JAR);
                out.accept(ModItems.SYRINGE);
                out.accept(ModItems.PERSONAL_CAMERA);
                out.accept(ModItems.CAMERA_HACKING_TOOL);
                // Phase 6 weapons + armour (user 2026-11-15: in Tools & Weapons, not Components)
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.PISTOL);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.ASSAULT_RIFLE);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.SHOTGUN);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.STUN_GUN);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.PISTOL_MAGAZINE);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.RIFLE_MAGAZINE);
                out.accept(org.academycraft.academycraft.weapon.WeaponItems.SHOTGUN_SHELLS);
                org.academycraft.academycraft.armor.ArmorItems.pieces().forEach(out::accept);
                out.accept(org.academycraft.academycraft.armor.ArmorItems.JUDGMENT_ARMBAND);
            });

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MISC = tab("misc", TOOLS.getKey().location(),
            () -> SchematicItem.of(SchematicItem.KNOWN.get(0)), (p, out) -> {
                for (ResourceLocation schematic : SchematicItem.KNOWN) {
                    out.accept(SchematicItem.of(schematic));
                }
                out.accept(ModItems.APP_SKILL_TREE);
                out.accept(ModItems.APP_MEDIA_PLAYER);
                out.accept(ModItems.APP_FREQ_TRANSMITTER);
                out.accept(ModItems.MEDIA_ONLY_MY_RAILGUN);
                out.accept(ModItems.MEDIA_LEVEL5_JUDGELIGHT);
                out.accept(ModItems.MEDIA_SISTERS_NOISE);
                ModItems.MEDIA_DISCS.forEach(out::accept);
                out.accept(ModItems.IRON_SAND_LAYER);
                out.accept(ModItems.RESEARCH_DATA);
                out.accept(ModItems.CLASSIFIED_FILE);
                out.accept(ModItems.SEALED_PACKAGE);
                out.accept(ModItems.VENDING_MACHINE);
                out.accept(ModItems.COCONUT_CIDER);
                out.accept(ModItems.BLACK_BEAN_CIDER);
                out.accept(ModItems.ACADEMY_ENERGY);
                out.accept(ModItems.STRAWBERRY_ODEN);
                out.accept(ModItems.MELON_BREAD);
            });

    private static DeferredHolder<CreativeModeTab, CreativeModeTab> tab(String id, Object after, Supplier<ItemStack> icon,
                                                                       CreativeModeTab.DisplayItemsGenerator items) {
        return tab(id, id, after, icon, items);
    }

    private static DeferredHolder<CreativeModeTab, CreativeModeTab> tab(String id, String langKey, Object after, Supplier<ItemStack> icon,
                                                                       CreativeModeTab.DisplayItemsGenerator items) {
        return TABS.register(id, () -> {
            CreativeModeTab.Builder b = CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.academycraft." + langKey))
                    .icon(icon)
                    .displayItems(items);
            if (after instanceof net.minecraft.resources.ResourceKey<?> key) {
                b.withTabsBefore(key.location());
            } else {
                b.withTabsBefore((ResourceLocation) after);
            }
            return b.build();
        });
    }

    /** Mirrors {@code ItemEnergyBase.getSubItems}: both an empty and a fully-charged stack of every energy item. */
    private static ItemStack fullyCharged(org.academycraft.academycraft.item.EnergyItemBase item) {
        ItemStack stack = new ItemStack(item);
        item.setEnergy(stack, item.getCapacity());
        return stack;
    }

    /** Same "show both the empty and full state" precedent as {@link #fullyCharged}. */
    private static ItemStack filledMatterUnit() {
        ItemStack stack = new ItemStack(ModItems.MATTER_UNIT.get());
        stack.set(org.academycraft.academycraft.item.ModDataComponents.MATTER_MATERIAL.get(),
                org.academycraft.academycraft.item.MatterUnitItem.IMAG_PHASE_LIQUID_ID);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(1));
        return stack;
    }

    private ModCreativeTabs() {
    }
}
