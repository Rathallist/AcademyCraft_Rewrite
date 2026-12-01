package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.entity.ImagPhaseLiquidBlockEntity;
import org.joml.Matrix4f;

/**
 * Real port of {@code cn.academy.client.render.block.RenderImagPhaseLiquid} -- the "see the liquid
 * through walls" effect the user pointed out was missing. Not a particle system (the original never
 * had one for this -- {@code BlockImagPhase} even has a stale
 * {@code TODO Implement particle and fog effect} comment): it's 3 flat, alpha-blended, tiled
 * star-sprite quads floating inside the fluid's volume, drawn with depth testing disabled so they
 * render through solid blocks, faded out by distance from the camera. Every constant below (alpha
 * falloff, layer heights/scroll speeds/UV window size, the height>0.5 gate on the third layer) is
 * copied exactly from the original's {@code render}/{@code drawLayer}.
 * <p>
 * The original reached into {@code BlockFluidRenderer}'s private {@code getFluidHeight} via
 * reflection to get the same blended fluid height its own vanilla-fluid mesh uses; the modern
 * equivalent is public: {@link FluidState#getHeight(net.minecraft.world.level.BlockGetter, BlockPos)}.
 * <p>
 * Manual immediate-mode draw (like the original) rather than going through a
 * {@link MultiBufferSource}/{@code RenderType}, specifically because the depth-test-disabled state
 * has to actually be in effect at the moment this draw call is issued -- a {@code RenderType}
 * submitted through the batched buffer-source system doesn't flush (and therefore doesn't apply its
 * GL state) synchronously with this method, so toggling depth test around it here wouldn't do
 * anything.
 */
public final class ImagPhaseLiquidRenderer implements BlockEntityRenderer<ImagPhaseLiquidBlockEntity> {

    private static final ResourceLocation[] LAYER_TEXTURES = {
            tex("effects/imag_proj_liquid/0.png"),
            tex("effects/imag_proj_liquid/1.png"),
            tex("effects/imag_proj_liquid/2.png"),
    };

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/" + path);
    }

    public ImagPhaseLiquidRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ImagPhaseLiquidBlockEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = entity.getLevel();
        if (level == null) {
            return;
        }
        BlockPos pos = entity.getBlockPos();

        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = pos.getX() + 0.5 - camPos.x, dy = pos.getY() + 0.5 - camPos.y, dz = pos.getZ() + 0.5 - camPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        double alpha = 1.0 / (1.0 + 0.2 * Math.sqrt(distSq));
        if (alpha < 0.1) {
            return;
        }

        FluidState fluidState = level.getFluidState(pos);
        double ht = 1.2 * Math.sqrt(fluidState.getHeight(level, pos));
        double time = System.currentTimeMillis() / 1000.0;
        int argb = (int) Math.round(alpha * 255) << 24 | 0xFFFFFF;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        poseStack.pushPose();
        drawLayer(poseStack, LAYER_TEXTURES[0], -0.3 * ht, 0.3, 0.2, 0.7, time, argb);
        drawLayer(poseStack, LAYER_TEXTURES[1], 0.35 * ht, 0.3, 0.05, 0.7, time, argb);
        if (ht > 0.5) {
            drawLayer(poseStack, LAYER_TEXTURES[2], 0.7 * ht, 0.1, 0.25, 0.7, time, argb);
        }
        poseStack.popPose();

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private static void drawLayer(PoseStack poseStack, ResourceLocation texture, double height, double vx, double vz, double density, double time, int argb) {
        double du = (time * vx) % 1.0;
        double dv = (time * vz) % 1.0;

        RenderSystem.setShaderTexture(0, texture);
        Matrix4f mat = poseStack.last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buffer.addVertex(mat, 0f, (float) height, 0f).setUv((float) du, (float) dv).setColor(argb);
        buffer.addVertex(mat, 1f, (float) height, 0f).setUv((float) (du + density), (float) dv).setColor(argb);
        buffer.addVertex(mat, 1f, (float) height, 1f).setUv((float) (du + density), (float) (dv + density)).setColor(argb);
        buffer.addVertex(mat, 0f, (float) height, 1f).setUv((float) du, (float) (dv + density)).setColor(argb);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
