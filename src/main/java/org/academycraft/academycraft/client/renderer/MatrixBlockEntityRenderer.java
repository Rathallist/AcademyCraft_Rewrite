package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.entity.MatrixBlockEntity;

/**
 * Mirrors {@code cn.academy.client.render.block.RenderMatrix.drawShields} verbatim: the static
 * baked model (registered with {@code "visibility": {"Shield": false}} in {@code matrix.json})
 * covers {@code drawBase} (Main+Core), and this renders the 3 animated Shield instances the
 * original draws on top -- only when {@link MatrixBlockEntity#isWorking()} (its own
 * {@code plateCount == 3 && getCoreLevel() > 0} check is the literal port of RenderMatrix's own
 * gate on {@code plateCount}).
 * <p>
 * Transform order for the bob+spin is copied 1:1 from the original's GL11 calls ({@code
 * glTranslated} then {@code glRotated}, applied directly with no recentering translate) -- the
 * original never translates to a pivot before rotating because in ITS coordinate space the
 * rotation axis (0,0,0) already sits at the model's true center: {@code matrix.obj}'s Core-center
 * vertex is exactly {@code (0,0,0)} there. This project's copy of {@code matrix.obj} was ported
 * with every vertex shifted by {@code (+1, 0, +1)} (confirmed by diffing that same vertex, which
 * sits at {@code (1,0,1)} here) -- almost certainly to move the model's origin corner to match
 * where NeoForge's OBJ loader expects a block's local origin, instead of the original's
 * MilkShape-centered convention. That shift is invisible for the static Main/Core parts (the whole
 * model moved together), but the animation's rotation pivot has to be translated by the same
 * amount, or the shields sweep around the wrong point instead of orbiting the core.
 */
public class MatrixBlockEntityRenderer implements BlockEntityRenderer<MatrixBlockEntity> {

    private static final ModelResourceLocation SHIELD_MODEL =
            ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "block/matrix_shield"));

    // RenderMatrix.drawShields's own constants, unconverted (rotation is degrees/sec via
    // glRotated, the bob's sine argument is radians via Math.sin -- kept as two different units
    // exactly like the original, not normalized to one).
    private static final int PLATE_COUNT = 3;
    private static final double DTHETA = 360.0 / PLATE_COUNT;
    private static final double SPIN_DEGREES_PER_SEC = 50.0;
    private static final double FLOAT_HEIGHT = 0.1;
    private static final double BOB_SPEED = 1.111;
    private static final double BOB_PHASE_OFFSET = 40.0;

    // The porting-time (+1, 0, +1) vertex shift documented above, undone around the rotation only.
    private static final double PIVOT_X = 1.0;
    private static final double PIVOT_Z = 1.0;

    public MatrixBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(MatrixBlockEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (!entity.isWorking() || entity.getLevel() == null) {
            return;
        }

        BakedModel model = Minecraft.getInstance().getModelManager().getModel(SHIELD_MODEL);
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.solid());
        var modelRenderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();

        // GameTimer.getTime() (continuous wall-clock seconds in the original) -> the modern
        // equivalent for a smooth, interpolated per-frame animation: ticks elapsed since world
        // start, plus the current partial tick, converted to seconds.
        double time = (entity.getLevel().getGameTime() + partialTick) / 20.0;
        double phase = (time * SPIN_DEGREES_PER_SEC) % 360.0;

        for (int i = 0; i < PLATE_COUNT; i++) {
            poseStack.pushPose();
            // T(pivot) * T(bob) * R * T(-pivot): recenters the shifted model to the origin the
            // original math assumes, applies the identical bob+spin, then shifts back so the
            // result still lines up with the (already-shifted) static Main/Core geometry.
            poseStack.translate(PIVOT_X, 0, PIVOT_Z);
            poseStack.translate(0, FLOAT_HEIGHT * Math.sin(time * BOB_SPEED + BOB_PHASE_OFFSET * i), 0);
            poseStack.mulPose(Axis.YP.rotationDegrees((float) (phase + DTHETA * i)));
            poseStack.translate(-PIVOT_X, 0, -PIVOT_Z);
            modelRenderer.renderModel(poseStack.last(), buffer, null, model, 1f, 1f, 1f, packedLight, packedOverlay);
            poseStack.popPose();
        }
    }
}
