package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.RailgunBeamEntity;
import org.joml.Matrix4f;

/**
 * Port of the original's {@code RendererRayComposite} as configured by {@code EntityRailgunFX.RailgunRender}:
 * <ul>
 *   <li>a camera-facing glow board in three pieces ({@code effects/railgun/blend_in}, {@code tile},
 *   {@code blend_out} -- the real ported textures), width 1.1, start/end fix -0.3/+0.3;</li>
 *   <li>an inner core cylinder (241,240,222,200), radius 0.09, and an outer one (236,170,93,60),
 *   radius 0.13, drawn additively ({@link RenderType#lightning()}, the modern stand-in for the
 *   original's untextured blended {@code ShaderNotex} cylinders).</li>
 * </ul>
 * The glow board is billboarded around the beam axis per endpoint ({@code cross(dir, point - camera)}),
 * which is the original's {@code drawBoard}. For the shooter in first person the start point is nudged
 * down/right like the original's {@code ViewOptimize.fix}, otherwise the beam would leave exactly from
 * the eye and be seen edge-on (invisible).
 */
public final class RailgunBeamRenderer extends EntityRenderer<RailgunBeamEntity> {

    private static final ResourceLocation BLEND_IN = tex("blend_in");
    private static final ResourceLocation TILE = tex("tile");
    private static final ResourceLocation BLEND_OUT = tex("blend_out");

    private static final double GLOW_WIDTH = 1.1;
    private static final double START_FIX = -0.3, END_FIX = 0.3;
    private static final double CORE_RADIUS = 0.09, OUTER_RADIUS = 0.13;
    private static final int CYLINDER_SIDES = 10;
    private static final double VIEW_FIX_RIGHT = 0.28, VIEW_FIX_DOWN = 0.22;

    public RailgunBeamRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/railgun/" + name + ".png");
    }

    @Override
    public boolean shouldRender(RailgunBeamEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(RailgunBeamEntity entity) {
        return TILE;
    }

    @Override
    public void render(RailgunBeamEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float alpha = entity.getAlpha(partialTick);
        float widthFactor = entity.getWidthFactor(partialTick);
        double length = entity.getLength() * entity.getGrowth(partialTick);
        if (alpha <= 0.01f || widthFactor <= 0.01f || length < 0.05) {
            return;
        }
        Vec3 origin = entity.position();
        Vec3 dir = entity.getBeamDirection();
        Vec3 worldUp = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = dir.cross(worldUp).normalize();
        Vec3 up = right.cross(dir).normalize();

        // Local space = relative to the entity's render origin (the pose stack is already there).
        Vec3 start = Vec3.ZERO;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == entity.getOwnerId() && mc.options.getCameraType().isFirstPerson()) {
            start = right.scale(VIEW_FIX_RIGHT).subtract(up.scale(VIEW_FIX_DOWN));
        }
        Vec3 end = dir.scale(length);
        Vec3 axis = end.subtract(start);
        double axisLen = axis.length();
        Vec3 look = axis.scale(1.0 / axisLen);
        Vec3 cam = entityRenderDispatcher.camera.getPosition().subtract(origin);

        Matrix4f mat = poseStack.last().pose();
        int a = Math.round(255 * alpha);

        // --- Glow board: blend_in / tile / blend_out ---
        double halfWidth = GLOW_WIDTH * 0.5 * widthFactor;
        Vec3 gStart = start.add(look.scale(START_FIX));
        Vec3 gEnd = end.add(look.scale(END_FIX));
        double gLen = gStart.distanceTo(gEnd);
        double cap = Math.min(GLOW_WIDTH, gLen * 0.5);
        Vec3 mid1 = gStart.add(look.scale(cap));
        Vec3 mid2 = gEnd.subtract(look.scale(cap));
        board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BLEND_IN)), mat, gStart, mid1, look, cam, halfWidth, a);
        board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TILE)), mat, mid1, mid2, look, cam, halfWidth, a);
        board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BLEND_OUT)), mat, mid2, gEnd, look, cam, halfWidth, a);

        // --- Core cylinders (additive) ---
        Vec3 cRight = look.cross(Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 cUp = cRight.cross(look).normalize();
        VertexConsumer additive = bufferSource.getBuffer(RenderType.lightning());
        cylinder(additive, mat, start, end, cRight, cUp, OUTER_RADIUS * widthFactor, 236, 170, 93, Math.round(60 * alpha));
        cylinder(additive, mat, start, end, cRight, cUp, CORE_RADIUS * widthFactor, 241, 240, 222, Math.round(200 * alpha));
    }

    static void board(VertexConsumer buf, Matrix4f mat, Vec3 from, Vec3 to, Vec3 look, Vec3 cam,
                              double halfWidth, int alpha) {
        Vec3 s0 = side(from, look, cam).scale(halfWidth);
        Vec3 s1 = side(to, look, cam).scale(halfWidth);
        Vec3 p0 = from.add(s0), p1 = from.subtract(s0), p2 = to.subtract(s1), p3 = to.add(s1);
        // Both windings, so culling state never matters.
        glowVertex(buf, mat, p0, 0, 0, alpha);
        glowVertex(buf, mat, p1, 0, 1, alpha);
        glowVertex(buf, mat, p2, 1, 1, alpha);
        glowVertex(buf, mat, p3, 1, 0, alpha);
        glowVertex(buf, mat, p3, 1, 0, alpha);
        glowVertex(buf, mat, p2, 1, 1, alpha);
        glowVertex(buf, mat, p1, 0, 1, alpha);
        glowVertex(buf, mat, p0, 0, 0, alpha);
    }

    /** Perpendicular to both the beam and the line of sight at {@code point} -- billboards around the axis. */
    private static Vec3 side(Vec3 point, Vec3 look, Vec3 cam) {
        Vec3 s = look.cross(point.subtract(cam));
        if (s.lengthSqr() < 1.0E-8) {
            s = look.cross(Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
        }
        return s.normalize();
    }

    private static void glowVertex(VertexConsumer buf, Matrix4f mat, Vec3 p, float u, float v, int alpha) {
        buf.addVertex(mat, (float) p.x, (float) p.y, (float) p.z)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(0, 1, 0);
    }

    static void cylinder(VertexConsumer buf, Matrix4f mat, Vec3 from, Vec3 to, Vec3 right, Vec3 up,
                                 double radius, int r, int g, int b, int a) {
        if (a <= 0 || radius <= 0) {
            return;
        }
        for (int i = 0; i < CYLINDER_SIDES; i++) {
            double t0 = Mth.TWO_PI * i / CYLINDER_SIDES, t1 = Mth.TWO_PI * (i + 1) / CYLINDER_SIDES;
            Vec3 o0 = right.scale(Math.cos(t0) * radius).add(up.scale(Math.sin(t0) * radius));
            Vec3 o1 = right.scale(Math.cos(t1) * radius).add(up.scale(Math.sin(t1) * radius));
            Vec3 a0 = from.add(o0), a1 = from.add(o1), b1 = to.add(o1), b0 = to.add(o0);
            colorVertex(buf, mat, a0, r, g, b, a);
            colorVertex(buf, mat, b0, r, g, b, a);
            colorVertex(buf, mat, b1, r, g, b, a);
            colorVertex(buf, mat, a1, r, g, b, a);
            colorVertex(buf, mat, a1, r, g, b, a);
            colorVertex(buf, mat, b1, r, g, b, a);
            colorVertex(buf, mat, b0, r, g, b, a);
            colorVertex(buf, mat, a0, r, g, b, a);
        }
    }

    private static void colorVertex(VertexConsumer buf, Matrix4f mat, Vec3 p, int r, int g, int b, int a) {
        buf.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }
}
