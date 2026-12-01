package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import org.academycraft.academycraft.entity.CurrentWingEntity;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Client side of Vector Manipulation Flight's effect (port of the original StormWingContextC): the looping
 * vecmanip.storm_wing sound following the flyer while the wings exist, and 12 dirt-dust particles per tick whirling
 * around them 3-8 blocks out. Called from CurrentWingEntity's client tick for STYLE_VECTOR only.
 */
public final class VecFlightClient {

    private VecFlightClient() {
    }

    public static void tick(CurrentWingEntity wings, Entity owner, boolean firstTick) {
        Minecraft mc = Minecraft.getInstance();
        if (firstTick) {
            mc.getSoundManager().play(new Loop(wings, owner));
        }
        RandomSource rng = wings.getRandom();
        float growth = wings.getGrowth(0);
        int count = Math.round(12 * growth);
        BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
        for (int i = 0; i < count; i++) {
            double theta = rng.nextDouble() * Math.PI * 2;
            double phi = (rng.nextDouble() * 2 - 1) * Math.PI;
            double r = 3 + rng.nextDouble() * 5;
            double rzx = r * Math.sin(phi);
            double cth = Math.cos(theta), sth = Math.sin(theta);
            double x = owner.getX() + rzx * cth, y = owner.getY() + r * Math.cos(phi), z = owner.getZ() + rzx * sth;
            Particle p = mc.particleEngine.createParticle(dirt, x, y, z, 0, 0, 0);
            if (p != null) {
                p.setParticleSpeed(sth * 0.7, -0.01 + rng.nextDouble() * 0.06, -cth * 0.7);
                p.scale(0.5f);
            }
        }
    }

    /** vecmanip.storm_wing, looped, following the flyer until the wings go away. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final CurrentWingEntity wings;
        private final Entity owner;

        Loop(CurrentWingEntity wings, Entity owner) {
            super(ModSounds.VM_STORM_WING.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.wings = wings;
            this.owner = owner;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.6f;
            this.x = owner.getX();
            this.y = owner.getY();
            this.z = owner.getZ();
        }

        @Override
        public void tick() {
            if (wings.isRemoved() || owner.isRemoved()) {
                stop();
                return;
            }
            x = owner.getX();
            y = owner.getY();
            z = owner.getZ();
        }
    }
}
