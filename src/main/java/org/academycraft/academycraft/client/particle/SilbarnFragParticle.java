package org.academycraft.academycraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * A shard of a shattered Silicon Barn -- the original's {@code entities/silbarn_frag} particle: size 0.1, gravity
 * 0.03 / tick, tumbling (the original spun yaw/pitch; a camera-facing particle can only roll, so it spins fast).
 */
public final class SilbarnFragParticle extends TextureSheetParticle {

    private final float spin;

    SilbarnFragParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.gravity = 0.6f; // vanilla scales by 0.04 -> 0.024 / tick, the original's 0.03 after drag
        this.friction = 0.96f;
        this.hasPhysics = true;
        this.lifetime = 20 + random.nextInt(15);
        this.quadSize = 0.05f;
        this.roll = random.nextFloat() * 6.283f;
        this.oRoll = roll;
        this.spin = (random.nextBoolean() ? 1 : -1) * (0.3f + random.nextFloat() * 0.4f);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += spin;
        if (lifetime - age < 6) {
            alpha = (lifetime - age) / 6f;
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {

        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new SilbarnFragParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
