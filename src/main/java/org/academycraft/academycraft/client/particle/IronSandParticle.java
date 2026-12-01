package org.academycraft.academycraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

/**
 * One soft, dark, grainy puff of iron sand (the original's {@code effects/ironsand/0-4} sprites).
 * Packed densely these read as the black, smoky sand ribbons from the reference footage (see
 * {@link IronSandFx}). Optional {@code delay}: the particle stays invisible and still for that many
 * ticks first, which is how a stream "grows" from its source toward its target.
 */
public final class IronSandParticle extends TextureSheetParticle {

    @Nullable
    private static SpriteSet sprites;

    private final int delay;
    private final float maxAlpha;
    private final float spin;

    IronSandParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                     SpriteSet spriteSet, float size, int life, int delay) {
        super(level, x, y, z);
        pickSprite(spriteSet);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.delay = delay;
        this.lifetime = life + delay;
        this.quadSize = size;
        this.friction = 0.9f;
        this.gravity = 0f;
        this.hasPhysics = false;
        float shade = 0.5f + random.nextFloat() * 0.3f;
        setColor(shade, shade, shade * 1.04f);
        this.maxAlpha = 0.95f + random.nextFloat() * 0.05f;
        this.alpha = 0f;
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
        this.spin = (random.nextFloat() - 0.5f) * 0.35f;
    }

    @Nullable
    static SpriteSet sprites() {
        return sprites;
    }

    @Override
    public void tick() {
        if (age < delay) {
            age++;
            xo = x;
            yo = y;
            zo = z;
            return;
        }
        super.tick();
        oRoll = roll;
        roll += spin;
        int visibleAge = age - delay;
        int visibleLife = lifetime - delay;
        float fadeIn = Math.min(1f, visibleAge / 3f);
        float fadeOut = Math.min(1f, (visibleLife - visibleAge) / 6f);
        alpha = maxAlpha * Math.max(0f, Math.min(fadeIn, fadeOut));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** Provider for {@code academycraft:iron_sand} spawned the normal way (commands, {@code sendParticles}, {@code addParticle}). */
    public static final class Provider implements ParticleProvider<SimpleParticleType> {

        private final SpriteSet spriteSet;

        public Provider(SpriteSet spriteSet) {
            this.spriteSet = spriteSet;
            IronSandParticle.sprites = spriteSet;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            float size = 0.12f + level.random.nextFloat() * 0.18f;
            return new IronSandParticle(level, x, y, z, xd, yd, zd, spriteSet, size, 14 + level.random.nextInt(10), 0);
        }
    }
}
