package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.entity.CurrentWingEntity;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws Current Wing's wings: on each side of the owner's back, a fan of {@link #BONES} feather-like
 * lightning bolts (white core, cyan glow, additive -- {@link RenderType#lightning()}) plus fainter arcs
 * linking neighbouring feather tips like a membrane. The bolt shapes re-roll every
 * {@link #FLICKER_TICKS} ticks so the wings crackle; the feathers flap gently, and grow out from the
 * shoulders while the wings form. Re-anchored every frame to the owner's interpolated position and
 * body yaw, so they never lag behind.
 */
public final class CurrentWingRenderer extends EntityRenderer<CurrentWingEntity> {

    /** Per feather: elevation angle (deg, 0 = straight out sideways, + = up) and length (blocks). */
    private static final float[][] BONES = {{68, 1.25f}, {42, 1.75f}, {18, 2.05f}, {-6, 1.8f}, {-30, 1.35f}};
    /** How far the feathers sweep backwards (z component before normalising). */
    private static final float SWEEP_BACK = 0.55f;
    private static final float SHOULDER_HEIGHT = 1.32f, SHOULDER_HEIGHT_CROUCH = 1.05f;
    private static final float ROOT_SPREAD = 0.12f, ROOT_BACK = 0.24f;
    private static final int FLICKER_TICKS = 2;
    private static final int POINTS_PER_BOLT = 7;
    private static final float JITTER = 0.07f;
    private static final float CORE_WIDTH = 0.035f, GLOW_WIDTH = 0.13f;
    private static final float FLAP_DEGREES = 7f, FLAP_SPEED = 0.18f;

    public CurrentWingRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(CurrentWingEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(CurrentWingEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(CurrentWingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        Entity owner = entity.getOwner();
        if (owner == null) {
            return;
        }
        if (entity.getStyle() == CurrentWingEntity.STYLE_VECTOR) {
            StormWingRender.render(entity, owner, partialTick, poseStack, bufferSource); // Vector Manipulation Flight
            return;
        }
        float growth = entity.getGrowth(partialTick);
        if (growth <= 0.02f) {
            return;
        }
        poseStack.pushPose();
        Vec3 anchor = owner.getPosition(partialTick);
        Vec3 here = entity.getPosition(partialTick);
        float shoulder = owner.isCrouching() ? SHOULDER_HEIGHT_CROUCH : SHOULDER_HEIGHT;
        poseStack.translate(anchor.x - here.x, anchor.y - here.y + shoulder, anchor.z - here.z);
        float bodyYaw = owner instanceof LivingEntity living
                ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot) : owner.getYRot();
        // Same frame as the player model: local +Z = behind the owner.
        poseStack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));

        Matrix4f mat = poseStack.last().pose();
        VertexConsumer buf = bufferSource.getBuffer(RenderType.lightning());
        float time = entity.tickCount + partialTick;
        // Large odd multiplier: consecutive java.util.Random seeds give correlated first draws.
        Random random = new Random((entity.getId() * 31L + entity.tickCount / FLICKER_TICKS) * 0x9E3779B97F4A7C15L);
        int glowAlpha = Math.round(110 * growth), coreAlpha = Math.round(230 * growth);

        for (int side = -1; side <= 1; side += 2) {
            Vec3 root = new Vec3(side * ROOT_SPREAD, 0, ROOT_BACK);
            List<Vec3> tips = new ArrayList<>();
            for (int i = 0; i < BONES.length; i++) {
                double elevation = Math.toRadians(BONES[i][0] + Math.sin(time * FLAP_SPEED + i * 0.4) * FLAP_DEGREES);
                double length = BONES[i][1] * growth;
                Vec3 dir = new Vec3(side * Math.cos(elevation), Math.sin(elevation), SWEEP_BACK).normalize();
                Vec3 tip = root.add(dir.scale(length));
                tips.add(tip);
                List<Vec3> bolt = bolt(root, tip, random, JITTER * (float) length);
                strip(buf, mat, bolt, GLOW_WIDTH, 129, 249, 255, glowAlpha);
                strip(buf, mat, bolt, CORE_WIDTH, 255, 255, 255, coreAlpha);
                if (random.nextFloat() < 0.5f) {
                    // A short side branch off the feather.
                    Vec3 from = bolt.get(2 + random.nextInt(POINTS_PER_BOLT - 3));
                    Vec3 to = from.add((random.nextDouble() - 0.5) * 0.5, (random.nextDouble() - 0.3) * 0.5, random.nextDouble() * 0.3);
                    List<Vec3> branch = bolt(from, to, random, 0.05f);
                    strip(buf, mat, branch, GLOW_WIDTH * 0.6f, 129, 249, 255, glowAlpha / 2);
                    strip(buf, mat, branch, CORE_WIDTH * 0.7f, 220, 252, 255, coreAlpha / 2);
                }
            }
            // Membrane: faint arcs between neighbouring feather tips.
            for (int i = 0; i + 1 < tips.size(); i++) {
                Vec3 a = tips.get(i).lerp(root, 0.12), b = tips.get(i + 1).lerp(root, 0.12);
                strip(buf, mat, bolt(a, b, random, 0.06f), GLOW_WIDTH * 0.5f, 129, 249, 255, glowAlpha / 2);
            }
        }
        poseStack.popPose();
    }

    private static List<Vec3> bolt(Vec3 from, Vec3 to, Random random, float jitter) {
        List<Vec3> points = new ArrayList<>(POINTS_PER_BOLT);
        for (int i = 0; i < POINTS_PER_BOLT; i++) {
            double t = (double) i / (POINTS_PER_BOLT - 1);
            Vec3 p = from.lerp(to, t);
            if (i > 0 && i < POINTS_PER_BOLT - 1) {
                p = p.add((random.nextDouble() - 0.5) * 2 * jitter, (random.nextDouble() - 0.5) * 2 * jitter,
                        (random.nextDouble() - 0.5) * 2 * jitter);
            }
            points.add(p);
        }
        return points;
    }

    /** A polyline as two crossed ribbons per segment (readable from any angle, both windings). */
    private static void strip(VertexConsumer buf, Matrix4f mat, List<Vec3> points, float width, int r, int g, int b, int a) {
        if (a <= 0) {
            return;
        }
        float h = width * 0.5f;
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 p0 = points.get(i), p1 = points.get(i + 1);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1.0E-8) {
                continue;
            }
            Vec3 n1 = seg.cross(new Vec3(0, 1, 0));
            if (n1.lengthSqr() < 1.0E-6) {
                n1 = seg.cross(new Vec3(1, 0, 0));
            }
            n1 = n1.normalize();
            Vec3 n2 = seg.cross(n1).normalize();
            quad(buf, mat, p0, p1, n1.scale(h), r, g, b, a);
            quad(buf, mat, p0, p1, n2.scale(h), r, g, b, a);
        }
    }

    private static void quad(VertexConsumer buf, Matrix4f mat, Vec3 p0, Vec3 p1, Vec3 off, int r, int g, int b, int a) {
        Vec3 a0 = p0.add(off), a1 = p0.subtract(off), b1 = p1.subtract(off), b0 = p1.add(off);
        v(buf, mat, a0, r, g, b, a);
        v(buf, mat, a1, r, g, b, a);
        v(buf, mat, b1, r, g, b, a);
        v(buf, mat, b0, r, g, b, a);
        v(buf, mat, b0, r, g, b, a);
        v(buf, mat, b1, r, g, b, a);
        v(buf, mat, a1, r, g, b, a);
        v(buf, mat, a0, r, g, b, a);
    }

    private static void v(VertexConsumer buf, Matrix4f mat, Vec3 p, int r, int g, int b, int a) {
        buf.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }
}
