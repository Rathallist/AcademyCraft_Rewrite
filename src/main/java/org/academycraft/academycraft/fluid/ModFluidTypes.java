package org.academycraft.academycraft.fluid;

import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.academycraft.academycraft.Academycraft;

/**
 * {@link FluidType}s -- the gameplay-facing half of a fluid (density/viscosity/light level/sounds),
 * separate from the actual {@link net.minecraft.world.level.material.Fluid} registration in
 * {@link ModFluids} and the client-only texture/tint wiring in
 * {@code client.ClientFluidExtensions}. This project's first custom fluid.
 */
public final class ModFluidTypes {

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Academycraft.MODID);

    // Mirrors cn.academy.block.block.ACFluids' fluidImagProj: luminosity 8, viscosity 6000. The
    // original's density (7000, later force-overridden to 1 in the same file -- unclear why, not
    // chased) isn't worth reproducing exactly; 7000 (heavier than water, matching "a strange dense
    // liquid") is used as a straightforward real value instead.
    public static final DeferredHolder<FluidType, FluidType> IMAG_PHASE_LIQUID = FLUID_TYPES.register("imag_phase_liquid",
            () -> new FluidType(FluidType.Properties.create()
                    .lightLevel(8)
                    .density(7000)
                    .viscosity(6000)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));

    private ModFluidTypes() {
    }
}
