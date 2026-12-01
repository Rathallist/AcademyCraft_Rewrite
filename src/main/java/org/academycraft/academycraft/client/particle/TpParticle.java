package org.academycraft.academycraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * Port of the original's {@code TPParticleFactory} speck ({@code effects/tp_particle}): white, 0.1..0.2 blocks, alpha
 * 0.6..0.8 (153..204), drifts with the velocity it was given, holds 20 ticks then fades over 20. Full bright.
 */
public final class TpParticle extends TextureSheetParticle {

    private static final int HOLD = 20, FADE = 20;
    private final float maxAlpha;

    TpParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.friction = 1f;
        this.gravity = 0f;
        this.hasPhysics = false;
        this.lifetime = HOLD + FADE;
        this.quadSize = (0.1f + random.nextFloat() * 0.1f) / 2f;
        this.maxAlpha = (153 + random.nextInt(52)) / 255f;
        this.alpha = maxAlpha;
    }

    @Override
    public void tick() {
        super.tick();
        alpha = age < HOLD ? maxAlpha : maxAlpha * Math.max(0f, (lifetime - age) / (float) FADE);
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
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
            return new TpParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
