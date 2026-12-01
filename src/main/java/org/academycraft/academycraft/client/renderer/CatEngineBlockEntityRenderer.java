package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.entity.CatEngineBlockEntity;
import org.joml.Matrix4f;

/**
 * Mirrors {@code cn.academy.client.render.block.RenderCatEngine} verbatim: the block itself is
 * invisible (see {@code CatEngineBlock.getRenderShape}) -- everything drawn here is a single
 * double-sided flat quad textured with the cat sprite, billboarded to always face the camera
 * around the Y axis, then tumbling around its own horizontal axis at a speed driven by how much
 * energy it's currently supplying ({@link CatEngineBlockEntity#getGenerationRate()}, the port's
 * analog of the original's demand-driven {@code TileCatEngine.thisTickGen}).
 * <p>
 * The accumulated tumble angle is intrusive render state stored directly on the block entity
 * ({@code clientRotation}/{@code lastRenderMillis}) rather than computed from a pure function of
 * time, because the original does the same: the spin *rate* itself changes over time with
 * generation, so it has to be integrated frame-to-frame exactly like {@code TileCatEngine.rotation}
 * was in the original TESR.
 */
public class CatEngineBlockEntityRenderer implements BlockEntityRenderer<CatEngineBlockEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/block/cat_engine.png");

    // RenderCatEngine's own constants, unconverted -- bobHeight/bobSpeed operate on wall-clock
    // seconds via Math.sin, tumbleSpeed operates on wall-clock milliseconds, exactly like the
    // original mixed both units rather than normalizing to one.
    private static final double BOB_HEIGHT = 0.03;
    private static final double BOB_SPEED = 0.006;
    private static final double TUMBLE_SPEED = 1e-2;

    public CatEngineBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(CatEngineBlockEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        long nowMillis = System.currentTimeMillis();
        if (entity.lastRenderMillis != 0) {
            entity.clientRotation += (nowMillis - entity.lastRenderMillis) * entity.getGenerationRate() * TUMBLE_SPEED;
            entity.clientRotation %= 360;
        }
        entity.lastRenderMillis = nowMillis;

        double nowSeconds = nowMillis / 1000.0;
        double bob = BOB_HEIGHT * Math.sin(nowSeconds * BOB_SPEED);

        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double relX = (entity.getBlockPos().getX() + 0.5) - camPos.x;
        double relZ = (entity.getBlockPos().getZ() + 0.5) - camPos.z;
        double yaw = Math.toDegrees(Math.atan2(relX, relZ));

        poseStack.pushPose();
        poseStack.translate(0.5, bob, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees((float) (yaw + 180)));
        poseStack.translate(0, 0.5, 0);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) entity.clientRotation));
        poseStack.translate(-0.5, -0.5, 0);

        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        Matrix4f mat = poseStack.last().pose();
        quad(buffer, mat, packedLight, packedOverlay);

        poseStack.popPose();
    }

    private static void quad(VertexConsumer buffer, Matrix4f mat, int packedLight, int packedOverlay) {
        vertex(buffer, mat, 0, 0, 0, 0, 0, packedLight, packedOverlay);
        vertex(buffer, mat, 1, 0, 0, 1, 0, packedLight, packedOverlay);
        vertex(buffer, mat, 1, 1, 0, 1, 1, packedLight, packedOverlay);
        vertex(buffer, mat, 0, 1, 0, 0, 1, packedLight, packedOverlay);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f mat, float x, float y, float z, float u, float v, int packedLight, int packedOverlay) {
        buffer.addVertex(mat, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(0, 0, 1);
    }
}
