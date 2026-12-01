package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Random;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;

/**
 * Port of the original vecmanip TornadoEffect + TornadoRenderer: a stack of wobbling, spinning rings textured with
 * effects/tornado_ring (draw with RenderType.entityTranslucentEmissive({@link #TEXTURE})). Rings are generated from a
 * seeded Random so they stay stable frame to frame. Used by Flight's storm wings (ht 2, sz 0.16, dscale 2) and Plasma
 * Sphere's charging tornado (ht 12, sz 8, density 1, dscale 0.3).
 */
public final class TornadoRender {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/vecmanip/tornado_ring.png");
    private static final int DIVIDE = 40, DIV = 20;
    private static final float[] SIN = new float[DIV], COS = new float[DIV];

    static {
        for (int i = 0; i < DIV; i++) {
            double rad = i / (double) DIV * Math.PI * 2;
            SIN[i] = (float) Math.sin(rad);
            COS[i] = (float) Math.cos(rad);
        }
    }

    private TornadoRender() {
    }

    /** One TornadoEffect(ht, sz, density, dscale) at the pose origin, growing upward; {@code gameTime} in original time units. */
    public static void draw(VertexConsumer vc, PoseStack.Pose pose, Random rng, double gameTime, float alpha,
                            double ht, double sz, double density, double dscale) {
        double timeOffset = rng.nextDouble() * 20;
        double time = gameTime - timeOffset;
        double step = ht / DIVIDE;
        double accum = 0;
        int a = Math.round(Mth.clamp(alpha, 0, 1) * 255);
        while (accum < ht) {
            accum += step * (1.0 + rng.nextGaussian() * 0.2);
            if (rng.nextDouble() < density) {
                ring(vc, pose, accum, step * (1.8 + rng.nextDouble() * 0.4), rng.nextDouble() * 360, 0.9 + rng.nextDouble() * 0.3,
                        time, a, ht, sz, dscale);
                if (rng.nextDouble() < 0.35) {
                    ring(vc, pose, accum, step * (1.8 + rng.nextDouble() * 0.4), rng.nextDouble() * 360, 1.2 + rng.nextDouble() * 0.5,
                            time, a, ht, sz, dscale);
                }
            }
        }
    }

    private static void ring(VertexConsumer vc, PoseStack.Pose pose, double y, double w, double phase, double sizeScale,
                             double time, int a, double ht, double sz, double dscale) {
        double ny = y / ht;
        double spread = 0.3 + Math.pow(ny * 2, 1.4);
        double t = time * 0.1;
        double dx = noise(ny, t, 0) * spread * sz * dscale;
        double dz = noise(ny, t, 1) * spread * sz * dscale;
        double r = ((0.5 + 0.3 * noise(ny, 0.2 * time, 2)) + 0.5 * Math.pow(1.5 * ny, 2) + noise(ny, 0, 3)) * sz * sizeScale;
        double rot = 0.1 * (1 + 0.5 * ny) * time + phase;
        float y0 = (float) (y + w / 2), y1 = (float) (y - w / 2);
        float uStep = 1f / DIV;
        for (int i = 0; i < DIV; i++) {
            int j = (i + 1) % DIV;
            float x0 = (float) (SIN[i] * r + dx), z0 = (float) (COS[i] * r + dz);
            float x1 = (float) (SIN[j] * r + dx), z1 = (float) (COS[j] * r + dz);
            float u0 = (float) (uStep * i - rot), u1 = u0 + uStep;
            vertex(vc, pose, x0, y0, z0, u0, 0, a, SIN[i], COS[i]);
            vertex(vc, pose, x0, y1, z0, u0, 1, a, SIN[i], COS[i]);
            vertex(vc, pose, x1, y1, z1, u1, 1, a, SIN[j], COS[j]);
            vertex(vc, pose, x1, y0, z1, u1, 0, a, SIN[j], COS[j]);
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int a,
                               float nx, float nz) {
        vc.addVertex(pose, x, y, z).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, 0, nz);
    }

    /** Smooth pseudo-noise in about [-0.5, 0.5] (stands in for lambdalib's Perlin noise). */
    private static double noise(double a, double b, int seed) {
        double s = seed * 17.31;
        return 0.25 * Math.sin(a * 7.3 + b * 1.9 + s) + 0.15 * Math.sin(a * 13.1 - b * 3.7 + s * 1.7)
                + 0.1 * Math.sin(a * 3.1 + b * 5.3 - s * 0.6);
    }
}
