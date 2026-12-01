package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.academycraft.academycraft.entity.MagManipEntity;

/**
 * Renders {@link MagManipEntity} as its real carried block, not a custom model -- copied from
 * vanilla's own {@code FallingBlockRenderer} (same {@code BlockRenderDispatcher.tesselateBlock} call,
 * same "skip drawing the ghost the instant a real block already occupies that cell" guard), since
 * that renderer is hardcoded to {@code FallingBlockEntity} and can't be reused directly for a
 * different entity class (see {@link MagManipEntity}'s own doc for why this port doesn't just extend
 * {@code FallingBlockEntity} itself).
 */
public final class MagManipEntityRenderer extends EntityRenderer<MagManipEntity> {

    private final BlockRenderDispatcher dispatcher;

    public MagManipEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.dispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(MagManipEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight) {
        var column = entity.getColumn();
        for (int i = 0; i < column.size(); i++) {
        BlockState state = column.get(i);
        if (state.getRenderShape() == RenderShape.MODEL) {
            Level level = entity.level();
            BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() + i + 0.5, entity.getZ());
            if (column.size() > 1 || state != level.getBlockState(pos)) {
                poseStack.pushPose();
                poseStack.translate(-0.5, i, -0.5);
                var model = dispatcher.getBlockModel(state);
                long seed = state.getSeed(pos);
                for (var renderType : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
                    dispatcher.getModelRenderer().tesselateBlock(level, model, state, pos, poseStack,
                            bufferSource.getBuffer(RenderTypeHelper.getMovingBlockRenderType(renderType)),
                            false, RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, renderType);
                }
                poseStack.popPose();
            }
        }
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MagManipEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
