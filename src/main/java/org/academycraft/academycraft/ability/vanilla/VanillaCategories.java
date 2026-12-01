package org.academycraft.academycraft.ability.vanilla;

import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.vanilla.electromaster.ElectromasterSkills;

/**
 * The four ability lines from the original mod. Electromaster ({@link ElectromasterSkills}) and Vector Manipulation
 * (vecmanip.VecManipSkills, user-designed Accelerator rework 2026-11-15) and Meltdowner (meltdowner.MeltdownerSkills,
 * user rework 2026-11-18) have skill trees; Teleporter remains an empty stub.
 * <p>
 * Mirrors {@code cn.academy.ability.vanilla.VanillaCategories}
 * (reference/AcademyCraft-original/src/main/java/cn/academy/ability/vanilla/VanillaCategories.java).
 */
public final class VanillaCategories {

    public static final Category ELECTROMASTER = new Category(id("electromaster"));
    public static final Category MELTDOWNER = new Category(id("meltdowner"));
    public static final Category TELEPORTER = new Category(id("teleporter"));
    public static final Category VECMANIP = new Category(id("vecmanip"));

    static {
        // Real values copied from each original Cat*.java's own setColorStyle call, not invented
        // (see Category.setColorStyle's own doc). Vecmanip's original explicitly passes alpha 0
        // (disabled) -- Category already defaults to that, so no call needed here.
        ELECTROMASTER.setColorStyle(20, 113, 208, 100);
        MELTDOWNER.setColorStyle(126, 255, 132, 80);
        TELEPORTER.setColorStyle(164, 164, 164, 145);
    }

    private VanillaCategories() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    /**
     * Registers all vanilla categories into {@link CategoryManager#INSTANCE}. Called explicitly
     * from mod setup — no reflection scanning.
     */
    public static void registerAll() {
        ElectromasterSkills.register(ELECTROMASTER);
        org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipSkills.register(VECMANIP);
        org.academycraft.academycraft.ability.vanilla.meltdowner.MeltdownerSkills.register(MELTDOWNER);
        org.academycraft.academycraft.ability.vanilla.teleporter.TeleporterSkills.register(TELEPORTER);

        CategoryManager.INSTANCE.register(ELECTROMASTER);
        CategoryManager.INSTANCE.register(MELTDOWNER);
        CategoryManager.INSTANCE.register(TELEPORTER);
        CategoryManager.INSTANCE.register(VECMANIP);
    }
}
