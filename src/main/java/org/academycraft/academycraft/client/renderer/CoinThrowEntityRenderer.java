package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.CoinThrowEntity;
import org.joml.Matrix4f;

/**
 * Mirrors {@code cn.academy.client.render.entity.RendererCoinThrowing}: a small flat coin,
 * genuinely double-sided (the front/back textures are 2 separate opposite-winding quads relying on
 * ordinary backface culling, not a single {@code NoCull} quad -- unlike
 * {@code CatEngineBlockEntityRenderer}'s billboard, a coin's whole visual point is that spinning it
 * shows a different face). Spin is a clean continuous rotation rather than the original's literal
 * {@code (GameTimer.getTime()*1000 % 150) * 360/300} formula, which saw-tooths 0-180° and resets
 * every 150ms instead of actually completing rotations -- reads as a period-cycling artifact of the
 * original's math rather than an intentional effect, not worth reproducing exactly.
 */
public class CoinThrowEntityRenderer extends EntityRenderer<CoinThrowEntity> {

    private static final ResourceLocation FRONT =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/item/coin_front.png");
    private static final ResourceLocation BACK =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/item/coin_back.png");

    private static final float HALF_SIZE = 0.15f;
    private static final double SPIN_DEGREES_PER_SEC = 240.0;
    private static final double WOBBLE_DEGREES_PER_SEC = 170.0;

    public CoinThrowEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(CoinThrowEntity entity) {
        return FRONT;
    }

    @Override
    public void render(CoinThrowEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();

        double time = (entity.tickCount + partialTick) / 20.0;
        // A per-entity phase offset (from the entity id) so multiple coins tossed at once don't
        // spin in lockstep.
        double phase = entity.getId() * 37.0;
        float spin = (float) ((time * SPIN_DEGREES_PER_SEC + phase) % 360.0);
        float wobble = (float) ((time * WOBBLE_DEGREES_PER_SEC + phase * 1.7) % 360.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(wobble));

        Matrix4f mat = poseStack.last().pose();
        VertexConsumer frontBuffer = bufferSource.getBuffer(RenderType.entityCutout(FRONT));
        frontQuad(frontBuffer, mat, packedLight);
        VertexConsumer backBuffer = bufferSource.getBuffer(RenderType.entityCutout(BACK));
        backQuad(backBuffer, mat, packedLight);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    // CCW as seen from +Z -- the face visible looking from +Z toward the origin.
    private static void frontQuad(VertexConsumer buffer, Matrix4f mat, int packedLight) {
        vertex(buffer, mat, -HALF_SIZE, -HALF_SIZE, 0, 0, 1, 0, 0, 1, packedLight);
        vertex(buffer, mat, HALF_SIZE, -HALF_SIZE, 0, 1, 1, 0, 0, 1, packedLight);
        vertex(buffer, mat, HALF_SIZE, HALF_SIZE, 0, 1, 0, 0, 0, 1, packedLight);
        vertex(buffer, mat, -HALF_SIZE, HALF_SIZE, 0, 0, 0, 0, 0, 1, packedLight);
    }

    // Same plane, reversed winding + opposite normal -- the face visible looking from -Z.
    private static void backQuad(VertexConsumer buffer, Matrix4f mat, int packedLight) {
        vertex(buffer, mat, -HALF_SIZE, -HALF_SIZE, 0, 0, 1, 0, 0, -1, packedLight);
        vertex(buffer, mat, -HALF_SIZE, HALF_SIZE, 0, 0, 0, 0, 0, -1, packedLight);
        vertex(buffer, mat, HALF_SIZE, HALF_SIZE, 0, 1, 0, 0, 0, -1, packedLight);
        vertex(buffer, mat, HALF_SIZE, -HALF_SIZE, 0, 1, 1, 0, 0, -1, packedLight);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f mat, float x, float y, float z, float u, float v,
                                float nx, float ny, float nz, int packedLight) {
        buffer.addVertex(mat, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(nx, ny, nz);
    }
}
