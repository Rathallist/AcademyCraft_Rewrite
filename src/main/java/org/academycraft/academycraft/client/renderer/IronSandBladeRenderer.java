package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.IronSandBladeEntity;
import org.joml.Matrix4f;

/**
 * Draws an {@link IronSandBladeEntity} as Misaka's iron sand sword from the reference footage: a long,
 * black, serrated blade whose grainy texture ({@code textures/entity/iron_sand_blade.png}) constantly
 * scrolls along its length -- the "chainsaw made by vibrating the iron sand" -- with a slight tremor.
 * Geometry is two crossed double-sided planes (so it reads from every angle) tapering to a point,
 * pointed along the entity's yaw/pitch (its movement direction). Grains also shed off it as particles
 * (see {@link IronSandBladeEntity#tick}).
 */
public final class IronSandBladeRenderer extends EntityRenderer<IronSandBladeEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/iron_sand_blade.png");

    /** Blade extents along its forward axis (blocks): back end, where the taper starts, the tip. */
    private static final float BACK = -0.6f, TAPER = 0.8f, TIP = 1.15f;
    private static final float HALF_WIDTH = 0.09f;
    /** Blocks of blade length covered by one repeat of the 16x64 texture (keeps grains square). */
    private static final float TEXTURE_REPEAT_LENGTH = HALF_WIDTH * 2 * 4;
    /** Texture repeats per tick the grains crawl along the blade. */
    private static final float SCROLL_SPEED = 0.35f;
    private static final float TREMOR = 0.012f;

    public IronSandBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(IronSandBladeEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        float time = entity.tickCount + partialTick;
        poseStack.translate(Mth.sin(time * 5.3f) * TREMOR, entity.getBbHeight() * 0.5 + Mth.cos(time * 6.1f) * TREMOR, 0);
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        // Local +Z is now the movement direction.
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        float scroll = -(time * SCROLL_SPEED) % 1f;

        VertexConsumer buf = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        Matrix4f mat = poseStack.last().pose();
        // Plane spanning X (flat of the blade) and plane spanning Y (edge-on cross), both along Z.
        plane(buf, mat, packedLight, scroll, 1, 0);
        plane(buf, mat, packedLight, scroll, 0, 1);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    /** One tapered blade plane; (ax, ay) picks the width axis (X or Y). */
    private static void plane(VertexConsumer buf, Matrix4f mat, int light, float scroll, float ax, float ay) {
        float w = HALF_WIDTH;
        float vBack = BACK / TEXTURE_REPEAT_LENGTH + scroll;
        float vTaper = TAPER / TEXTURE_REPEAT_LENGTH + scroll;
        float vTip = TIP / TEXTURE_REPEAT_LENGTH + scroll;
        // Body
        vertex(buf, mat, -w * ax, -w * ay, BACK, 0f, vBack, light, ax, ay);
        vertex(buf, mat, w * ax, w * ay, BACK, 1f, vBack, light, ax, ay);
        vertex(buf, mat, w * ax, w * ay, TAPER, 1f, vTaper, light, ax, ay);
        vertex(buf, mat, -w * ax, -w * ay, TAPER, 0f, vTaper, light, ax, ay);
        // Tip (degenerate quad = triangle)
        vertex(buf, mat, -w * ax, -w * ay, TAPER, 0f, vTaper, light, ax, ay);
        vertex(buf, mat, w * ax, w * ay, TAPER, 1f, vTaper, light, ax, ay);
        vertex(buf, mat, 0, 0, TIP, 0.5f, vTip, light, ax, ay);
        vertex(buf, mat, 0, 0, TIP, 0.5f, vTip, light, ax, ay);
    }

    private static void vertex(VertexConsumer buf, Matrix4f mat, float x, float y, float z, float u, float v,
                               int light, float ax, float ay) {
        // Normal perpendicular to the plane: plane along X -> normal Y, plane along Y -> normal X.
        buf.addVertex(mat, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(ay, ax, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(IronSandBladeEntity entity) {
        return TEXTURE;
    }
}
