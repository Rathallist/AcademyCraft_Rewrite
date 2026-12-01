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
import org.academycraft.academycraft.block.WindGenMainBlock;
import org.academycraft.academycraft.block.entity.WindGenMainBlockEntity;
import org.joml.Vector3f;

/**
 * Mirrors {@code cn.academy.client.render.block.RenderWindGenMain}'s fan half only -- the rotor
 * body itself is a normal baked {@code RenderShape.MODEL} block (this port's {@code WindGenMainBlock}
 * has a real OBJ blockstate model, unlike the original's fully-custom {@code RenderBlockMulti}), so
 * this renderer only draws the separate fan model, standalone-registered like {@code matrix_shield}
 * (see {@code Academycraft.ClientModEvents.registerModels}), on top when a fan is installed.
 * <p>
 * Real mount offset {@code (0, 0.5, 0.82)} from {@code RenderWindGenMain.drawAtOrigin} is expressed
 * in the ORIGINAL's centered body frame ({@code x,z} in {@code [-0.5, 0.5]}) -- this port's own
 * {@code windgen_main.obj} was shifted {@code +0.5} on X/Z to the corner-based convention every OBJ
 * in this project uses (see {@link WindGenMainBlock}'s class doc), so the hub sits at world-local
 * {@code (0.5, 0.5, 1.32)} here (not {@code (0, 0.5, 0.82)} -- that would bury it inside the housing
 * at the block's west edge). Since the block's own model rotates around its CENTER {@code (0.5,*,0.5)}
 * (standard blockstate {@code "y"} pivot), not the corner origin, the mount is expressed as a
 * center-relative offset ({@code (0, 0.82)} on X/Z -- numerically unchanged by the corner shift,
 * since {@code 0+0.5-0.5=0} and {@code 0.82+0.5-0.5=0.82}) and rotated the same way, THEN added back
 * to the center. Rotation axis {@code (0,0,-1)} needs no center term (a direction, not a position).
 * Both rotated per the block's stored {@link WindGenMainBlock#FACING} using the exact same {@link
 * WindGenMainBlock#rotateXZ} helper the block's own part-placement/obstacle-check use, rather than a
 * hand-derived {@code Axis.YP}/{@code YN} sign guess -- at {@code turns=0} this reduces to exactly
 * {@code Axis.ZN} (mathematically identical to {@code Axis.of((0,0,-1))}), so the unrotated case's
 * spin is unchanged, only the mount POSITION moved to the correct nose of the housing.
 * <p>
 * Spin phase is derived from continuous world time
 * ({@code (gameTime+partialTick)/20 * 60deg}), same simplification {@link MatrixBlockEntityRenderer}
 * already uses -- no per-tick state to save/sync beyond the {@code fanInstalled}/{@code noObstacle}
 * booleans that gate whether it spins at all.
 */
public class WindGenMainBlockEntityRenderer implements BlockEntityRenderer<WindGenMainBlockEntity> {

    private static final ModelResourceLocation FAN_MODEL =
            ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "block/windgen_fan"));

    // Reference (SOUTH-facing) CENTER-RELATIVE mount offset and spin axis, rotated per FACING at
    // render time then re-added to the block's center (0.5, MOUNT_Y, 0.5).
    private static final double CENTER = 0.5;
    private static final float MOUNT_DX = 0, MOUNT_Y = 0.5f, MOUNT_DZ = 0.82f;
    private static final float AXIS_X = 0, AXIS_Z = -1;
    private static final double SPIN_DEGREES_PER_SEC = 60.0;

    public WindGenMainBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    /**
     * Wind generators are skyline landmarks (city turbines sit 30+ blocks up): render the fan as far as the
     * terrain itself is rendered instead of vanilla's 64-block block-entity default. Cheap -- one baked model
     * per generator; a simplified far-LOD can be added here later if it ever shows up in profiling.
     */
    @Override
    public int getViewDistance() {
        return Math.max(64, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + 16);
    }

    /** The rotor is much bigger than its 1-block anchor: don't let the anchor's own culling hide it. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(WindGenMainBlockEntity entity) {
        return new net.minecraft.world.phys.AABB(entity.getBlockPos()).inflate(8); // blades reach ~7.2 blocks from the hub
    }

    @Override
    public void render(WindGenMainBlockEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (!entity.isFanInstalled() || !entity.isNoObstacle() || entity.getLevel() == null) {
            return;
        }

        BakedModel model = Minecraft.getInstance().getModelManager().getModel(FAN_MODEL);
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.solid());
        var modelRenderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();

        double time = (entity.getLevel().getGameTime() + partialTick) / 20.0;
        double phase = (time * SPIN_DEGREES_PER_SEC) % 360.0;

        int turns = WindGenMainBlock.turnsFor(entity.getBlockState().getValue(WindGenMainBlock.FACING));
        int[] mountXZ = WindGenMainBlock.rotateXZ(Math.round(MOUNT_DX * 100), Math.round(MOUNT_DZ * 100), turns);
        int[] axisXZ = WindGenMainBlock.rotateXZ(Math.round(AXIS_X), Math.round(AXIS_Z), turns);

        poseStack.pushPose();
        poseStack.translate(CENTER + mountXZ[0] / 100.0, MOUNT_Y, CENTER + mountXZ[1] / 100.0);
        poseStack.mulPose(Axis.of(new Vector3f(axisXZ[0], 0, axisXZ[1])).rotationDegrees((float) phase));
        modelRenderer.renderModel(poseStack.last(), buffer, null, model, 1f, 1f, 1f, packedLight, packedOverlay);
        poseStack.popPose();
    }
}
