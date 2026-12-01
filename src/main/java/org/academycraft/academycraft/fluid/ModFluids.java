package org.academycraft.academycraft.fluid;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.ModBlocks;

/**
 * The Imag Phase Liquid fluid itself (source + flowing pair), mirrors
 * {@code cn.academy.block.block.ACFluids.fluidImagProj} + {@code BlockImagPhase}. No bucket item --
 * the original never had one either; the only container is {@code item.MatterUnitItem} (see that
 * class for the fill/empty interaction, the "recover with the empty unit" behavior).
 * <p>
 * Registration order note: {@link Registries#FLUID}'s {@code RegisterEvent} fires before
 * {@link Registries#BLOCK}'s (see vanilla's own {@code BuiltInRegistries} declaration order), so
 * {@link ModBlocks#IMAG_PHASE_LIQUID} referencing {@link #IMAG_PHASE_LIQUID_SOURCE} via a lazy
 * {@code ::get} supplier (not eagerly) is safe -- the fluid is always registered first.
 */
public final class ModFluids {

    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Academycraft.MODID);

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> IMAG_PHASE_LIQUID_SOURCE =
            FLUIDS.register("imag_phase_liquid", () -> new BaseFlowingFluid.Source(properties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> IMAG_PHASE_LIQUID_FLOWING =
            FLUIDS.register("imag_phase_liquid_flowing", () -> new BaseFlowingFluid.Flowing(properties()));

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(ModFluidTypes.IMAG_PHASE_LIQUID::get, IMAG_PHASE_LIQUID_SOURCE::get, IMAG_PHASE_LIQUID_FLOWING::get)
                .block(ModBlocks.IMAG_PHASE_LIQUID::get)
                .explosionResistance(100f)
                .tickRate(5)
                .levelDecreasePerBlock(1)
                .slopeFindDistance(4);
    }

    private ModFluids() {
    }
}
