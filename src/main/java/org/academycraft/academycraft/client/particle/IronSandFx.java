package org.academycraft.academycraft.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.network.ClientboundIronSandFxPayload;

/**
 * Client-side builders for the iron sand look from the reference footage (Railgun, "Misaka fights
 * Touma", ~2:08-3:26): black, grainy ribbons that whip through the air in curves, and sand lifting off
 * the ground around the user. Everything is made of densely overlapping {@link IronSandParticle}s.
 */
public final class IronSandFx {

    /** Particles per block of stream length, and the clamp on the total. */
    private static final double STREAM_DENSITY = 9;
    private static final int STREAM_MIN = 14, STREAM_MAX = 140;
    /** Ticks for a stream's leading edge to travel from source to target. */
    private static final float STREAM_TRAVEL_TICKS = 6f;

    private static final int AURA_COUNT = 16;
    private static final double AURA_MIN_Y = 0.1, AURA_MAX_Y = 2.4;

    private IronSandFx() {
    }

    public static void handle(ClientboundIronSandFxPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        SpriteSet sprites = IronSandParticle.sprites();
        if (level == null || sprites == null) {
            return;
        }
        RandomSource random = RandomSource.create(payload.seed());
        if (payload.kind() == ClientboundIronSandFxPayload.STREAM) {
            stream(level, sprites, random, payload.from(), payload.to());
        } else if (payload.kind() == ClientboundIronSandFxPayload.AURA) {
            aura(level, sprites, random, payload.from());
        }
    }

    /** A quadratic-Bezier ribbon bowing up and to one side, thickest mid-way, growing from {@code from} to {@code to}. */
    private static void stream(ClientLevel level, SpriteSet sprites, RandomSource random, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < 0.1) {
            return;
        }
        Vec3 side = delta.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 control = from.add(delta.scale(0.5))
                .add(0, length * 0.3 + 0.4, 0)
                .add(side.scale((random.nextDouble() - 0.5) * length * 0.7));
        int count = Mth.clamp((int) (length * STREAM_DENSITY), STREAM_MIN, STREAM_MAX);
        for (int i = 0; i <= count; i++) {
            double t = (double) i / count;
            Vec3 p = bezier(from, control, to, t);
            Vec3 tangent = bezierTangent(from, control, to, t).normalize();
            double thickness = 0.06 + 0.16 * Math.sin(Math.PI * t);
            Vec3 jitter = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(thickness);
            Vec3 pos = p.add(jitter);
            Vec3 vel = tangent.scale(0.04 + random.nextDouble() * 0.03);
            int delay = (int) (t * STREAM_TRAVEL_TICKS);
            float size = (float) (0.1 + 0.12 * Math.sin(Math.PI * t) + random.nextDouble() * 0.06);
            add(level, sprites, pos, vel, size, 8 + random.nextInt(8), delay);
        }
    }

    /** Sand hovering and spiralling around {@code center} at every height from the feet to above the head. */
    private static void aura(ClientLevel level, SpriteSet sprites, RandomSource random, Vec3 center) {
        for (int i = 0; i < AURA_COUNT; i++) {
            double theta = random.nextDouble() * Mth.TWO_PI;
            double radius = 1.3 + random.nextDouble() * 0.7;
            Vec3 pos = center.add(Math.cos(theta) * radius, AURA_MIN_Y + random.nextDouble() * (AURA_MAX_Y - AURA_MIN_Y),
                    Math.sin(theta) * radius);
            // Tangential swirl + a gentle drift up or down.
            Vec3 vel = new Vec3(-Math.sin(theta), 0, Math.cos(theta)).scale(0.12)
                    .add(0, (random.nextDouble() - 0.4) * 0.04, 0);
            add(level, sprites, pos, vel, (float) (0.12 + random.nextDouble() * 0.14), 16 + random.nextInt(10), random.nextInt(4));
        }
    }

    private static void add(ClientLevel level, SpriteSet sprites, Vec3 pos, Vec3 vel, float size, int life, int delay) {
        Minecraft.getInstance().particleEngine.add(
                new IronSandParticle(level, pos.x, pos.y, pos.z, vel.x, vel.y, vel.z, sprites, size, life, delay));
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, double t) {
        double u = 1 - t;
        return a.scale(u * u).add(b.scale(2 * u * t)).add(c.scale(t * t));
    }

    private static Vec3 bezierTangent(Vec3 a, Vec3 b, Vec3 c, double t) {
        return b.subtract(a).scale(2 * (1 - t)).add(c.subtract(b).scale(2 * t));
    }
}
