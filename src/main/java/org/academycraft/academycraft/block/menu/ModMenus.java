package org.academycraft.academycraft.block.menu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Academycraft.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<MetalFormerMenu>> METAL_FORMER_MENU =
            MENUS.register("metal_former", () -> IMenuTypeExtension.create(MetalFormerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MatrixMenu>> MATRIX_MENU =
            MENUS.register("matrix", () -> IMenuTypeExtension.create(MatrixMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<NodeMenu>> NODE_MENU =
            MENUS.register("node", () -> IMenuTypeExtension.create(NodeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ImagFusorMenu>> IMAG_FUSOR_MENU =
            MENUS.register("imag_fusor", () -> IMenuTypeExtension.create(ImagFusorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CloningTankMenu>> CLONING_TANK_MENU =
            MENUS.register("cloning_tank", () -> IMenuTypeExtension.create(CloningTankMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<FabricatorMenu>> FABRICATOR_MENU =
            MENUS.register("fabricator", () -> IMenuTypeExtension.create(FabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PhaseGenMenu>> PHASE_GEN_MENU =
            MENUS.register("phase_gen", () -> IMenuTypeExtension.create(PhaseGenMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SolarGenMenu>> SOLAR_GEN_MENU =
            MENUS.register("solar_gen", () -> IMenuTypeExtension.create(SolarGenMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WindGenBaseMenu>> WINDGEN_BASE_MENU =
            MENUS.register("windgen_base", () -> IMenuTypeExtension.create(WindGenBaseMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WindGenMainMenu>> WINDGEN_MAIN_MENU =
            MENUS.register("windgen_main", () -> IMenuTypeExtension.create(WindGenMainMenu::new));

    private ModMenus() {
    }
}
