package org.academycraft.academycraft.particle;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

public final class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, Academycraft.MODID);

    // A dark, grainy iron sand puff -- textures are the original's own effects/ironsand/0-4
    // (cn.academy.client.render.misc.IronSandParticles). Client side: client.particle.IronSandParticle.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> IRON_SAND =
            PARTICLE_TYPES.register("iron_sand", () -> new SimpleParticleType(false));

    // The original's green electron mote (effects/md_particle, cn.academy.client.render.particle.MdParticleFactory):
    // drifting, fading, full-bright. Client side: client.particle.MdParticle.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MD =
            PARTICLE_TYPES.register("md", () -> new SimpleParticleType(true));

    // Silicon Barn shards (original entities/silbarn_frag): tumbling, falling. Client: client.particle.SilbarnFragParticle.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SILBARN_FRAG =
            PARTICLE_TYPES.register("silbarn_frag", () -> new SimpleParticleType(false));

    // The original's teleport speck (effects/tp_particle, cn.academy.client.render.misc.TPParticleFactory): white,
    // size 0.1-0.2, alpha 0.6-0.8, fades after 20 ticks over 20. Client side: client.particle.TpParticle.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> TP =
            PARTICLE_TYPES.register("tp", () -> new SimpleParticleType(true));

    // The original's blood splash (effects/blood_splash 0-9), Flesh Ripping: a 10-frame splat that plays once.
    // Client side: client.particle.BloodSplashParticle.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLOOD_SPLASH =
            PARTICLE_TYPES.register("blood_splash", () -> new SimpleParticleType(false));

    // Robots ripped by Flesh Ripping (user 2026-12-01): the blood splash frames tinted engine-oil black.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> OIL_SPLASH =
            PARTICLE_TYPES.register("oil_splash", () -> new SimpleParticleType(false));

    private ModParticles() {
    }
}
