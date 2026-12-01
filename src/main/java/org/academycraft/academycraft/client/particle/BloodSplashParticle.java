package org.academycraft.academycraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * Port of the original's Flesh Ripping blood splash ({@code effects/blood_splash} 0-9, grey art tinted red): a splat that plays its 10
 * frames once (2 ticks each) at a random size 0.5..0.8 blocks, barely drifting.
 */
public final class BloodSplashParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    BloodSplashParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites, boolean oil) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.friction = 0.8f;
        this.gravity = 0f;
        this.hasPhysics = false;
        this.lifetime = 20;
        this.quadSize = (0.5f + random.nextFloat() * 0.3f) / 2f;
        this.roll = this.oRoll = random.nextFloat() * (float) (Math.PI * 2);
        if (oil) {
            setColor(0.16f, 0.13f, 0.09f); // robots: engine oil
        } else {
            setColor(1f, 0.05f, 0.05f); // the frames are grey: the original tinted them blood red at draw time
        }
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        setSpriteFromAge(sprites);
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
            return new BloodSplashParticle(level, x, y, z, xd, yd, zd, sprites, false);
        }
    }

    /** Same splash in engine oil (Flesh Ripping on a robot). */
    public static final class OilProvider implements ParticleProvider<SimpleParticleType> {

        private final SpriteSet sprites;

        public OilProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new BloodSplashParticle(level, x, y, z, xd, yd, zd, sprites, true);
        }
    }
}
