package org.academycraft.academycraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * Port of the original's {@code MdParticleFactory} mote ({@code effects/md_particle}): a tiny green glow that drifts
 * with the velocity it was given, lives 25..55 ticks, alpha 0.3..0.6 and fades over its last 20 ticks. Full bright.
 */
public final class MdParticle extends TextureSheetParticle {

    private static final int FADE = 20;
    private final float maxAlpha;

    MdParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.friction = 0.98f;
        this.gravity = 0f;
        this.hasPhysics = false;
        this.lifetime = 25 + random.nextInt(31);
        this.quadSize = 0.05f + random.nextFloat() * 0.03f;
        this.maxAlpha = 0.3f + random.nextFloat() * 0.3f;
        this.alpha = maxAlpha;
    }

    @Override
    public void tick() {
        super.tick();
        int left = lifetime - age;
        alpha = left >= FADE ? maxAlpha : maxAlpha * Math.max(0f, left / (float) FADE);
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
            return new MdParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
