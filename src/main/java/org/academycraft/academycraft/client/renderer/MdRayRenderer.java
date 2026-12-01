package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.joml.Matrix4f;

/**
 * The original's {@code RendererRayComposite} as configured by {@code EntityMdRaySmall.SmallMdRayRender} /
 * {@code EntityMDRay.MDRayRender}: a camera-billboarded glow board ({@code effects/mdray(_small)/blend_in, tile,
 * blend_out}) plus an inner (216,248,216,230) and outer (106,242,106,50) additive cylinder. Widths per
 * {@link MdRayEntity.Style}. Geometry helpers shared with {@link RailgunBeamRenderer}.
 */
public final class MdRayRenderer extends EntityRenderer<MdRayEntity> {

    private static final double START_FIX = -0.3, END_FIX = 0.3;
    private static final double VIEW_FIX_RIGHT = 0.28, VIEW_FIX_DOWN = 0.22;

    public MdRayRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static ResourceLocation tex(MdRayEntity.Style style, String name) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/" + style.texture + "/" + name + ".png");
    }

    @Override
    public boolean shouldRender(MdRayEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(MdRayEntity entity) {
        return tex(entity.getStyle(), "tile");
    }

    @Override
    public void render(MdRayEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        MdRayEntity.Style style = entity.getStyle();
        float alpha = entity.getAlpha(partialTick);
        float widthFactor = entity.getWidthFactor(partialTick);
        double length = entity.getLength() * entity.getGrowth(partialTick);
        if (alpha <= 0.01f || widthFactor <= 0.01f || length < 0.05) {
            return;
        }
        Vec3 origin = entity.position();
        Vec3 dir = entity.getRayDirection();
        Vec3 worldUp = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = dir.cross(worldUp).normalize();
        Vec3 up = right.cross(dir).normalize();

        Vec3 start = Vec3.ZERO;
        Minecraft mc = Minecraft.getInstance();
        if (style.viewFix && mc.player != null && mc.player.getId() == entity.getOwnerId() && mc.options.getCameraType().isFirstPerson()) {
            start = right.scale(VIEW_FIX_RIGHT).subtract(up.scale(VIEW_FIX_DOWN));
        }
        Vec3 end = dir.scale(length);
        Vec3 axis = end.subtract(start);
        double axisLen = axis.length();
        Vec3 look = axis.scale(1.0 / axisLen);
        Vec3 cam = entityRenderDispatcher.camera.getPosition().subtract(origin);
        Matrix4f mat = poseStack.last().pose();

        // Glow board: blend_in / tile / blend_out.
        int glowA = Math.round(255 * alpha * style.glowAlpha);
        double halfWidth = style.glowWidth * 0.5 * widthFactor;
        Vec3 gStart = start.add(look.scale(START_FIX));
        Vec3 gEnd = end.add(look.scale(END_FIX));
        double gLen = gStart.distanceTo(gEnd);
        double cap = Math.min(style.glowWidth, gLen * 0.5);
        Vec3 mid1 = gStart.add(look.scale(cap));
        Vec3 mid2 = gEnd.subtract(look.scale(cap));
        RailgunBeamRenderer.board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(tex(style, "blend_in"))), mat, gStart, mid1, look, cam, halfWidth, glowA);
        RailgunBeamRenderer.board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(tex(style, "tile"))), mat, mid1, mid2, look, cam, halfWidth, glowA);
        RailgunBeamRenderer.board(bufferSource.getBuffer(RenderType.entityTranslucentEmissive(tex(style, "blend_out"))), mat, mid2, gEnd, look, cam, halfWidth, glowA);

        // Core cylinders (additive).
        Vec3 cRight = look.cross(Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 cUp = cRight.cross(look).normalize();
        VertexConsumer additive = bufferSource.getBuffer(RenderType.lightning());
        RailgunBeamRenderer.cylinder(additive, mat, start, end, cRight, cUp, style.outerRadius * widthFactor, 106, 242, 106, Math.round(50 * alpha));
        RailgunBeamRenderer.cylinder(additive, mat, start, end, cRight, cUp, style.innerRadius * widthFactor, 216, 248, 216, Math.round(230 * alpha));
    }
}
