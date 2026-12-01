package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.academycraft.academycraft.block.GlassDoorBlock;
import org.academycraft.academycraft.block.SlidingGateBlock;
import org.academycraft.academycraft.block.entity.SlidingGateBlockEntity;

/**
 * Animates the gate panels (they have no static model): each panel is drawn from its block model, squeezed toward
 * where it retracts.
 * <ul>
 *   <li><b>Vertical</b> (steel Security Gate): rolls up like a shutter -- every panel of a column compresses toward
 *   the column's TOP edge, so the gate never pokes out of its opening.</li>
 *   <li><b>Horizontal</b> (Glass Door): splits in the middle -- the left half compresses toward the left edge, the
 *   right half toward the right edge (rows run along X or Z, whichever has neighbours).</li>
 * </ul>
 * Fully open keeps a thin slat ({@link #MIN}) so the retracted gate stays visible.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = org.academycraft.academycraft.Academycraft.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public class SlidingGateRenderer implements BlockEntityRenderer<SlidingGateBlockEntity> {

    private static final float MIN = 0.06f;

    public SlidingGateRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static boolean same(Level level, BlockPos p, Block type) {
        return level.getBlockState(p).getBlock() == type;
    }

    @Override
    public void render(SlidingGateBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof SlidingGateBlock gate)) {
            return;
        }
        float p = be.progress(partial);
        float s = Math.max(MIN, 1f - p);
        BlockPos pos = be.getBlockPos();
        Block type = state.getBlock();
        pose.pushPose();
        if (gate.isVertical()) {
            int above = 0;
            while (above < 16 && same(level, pos.above(above + 1), type)) {
                above++;
            }
            // Panel r rows below the top: new span [top-(r+1)s, top-r s] -> shift up (r+1)(1-s), scale s.
            pose.translate(0, (above + 1) * (1 - s), 0);
            pose.scale(1, s, 1);
        } else {
            Direction.Axis axis = same(level, pos.east(), type) || same(level, pos.west(), type) ? Direction.Axis.X : Direction.Axis.Z;
            Direction pos1 = Direction.get(Direction.AxisDirection.POSITIVE, axis);
            int before = 0, after = 0;
            while (before < 16 && same(level, pos.relative(pos1.getOpposite(), before + 1), type)) {
                before++;
            }
            while (after < 16 && same(level, pos.relative(pos1, after + 1), type)) {
                after++;
            }
            int width = before + after + 1;
            int k = before;                  // index from the min edge
            boolean left = k < (width + 1) / 2;
            float offset = left ? -k * (1 - s) : (width - 1 - k + 1) * (1 - s);
            if (axis == Direction.Axis.X) {
                pose.translate(offset, 0, 0);
                pose.scale(s, 1, 1);
            } else {
                pose.translate(0, 0, offset);
                pose.scale(1, 1, s);
            }
        }
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        BlockState closed = state.setValue(SlidingGateBlock.OPEN, false);
        if (gate instanceof GlassDoorBlock) {
            // Deferred: drawn after the world's translucent layer (see onRenderLevel), so the pane blends over
            // everything behind it -- window glass AND the steel gates' cutout panels.
            PoseStack copy = new PoseStack();
            copy.last().pose().set(pose.last().pose());
            copy.last().normal().set(pose.last().normal());
            PENDING.add(new Pending(copy, closed, light, overlay));
        } else {
            dispatcher.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), closed, dispatcher.getBlockModel(closed),
                    1f, 1f, 1f, light, overlay, ModelData.EMPTY, RenderType.cutout());
        }
        pose.popPose();
    }

    private record Pending(PoseStack pose, BlockState state, int light, int overlay) {
    }

    private static final java.util.List<Pending> PENDING = new java.util.ArrayList<>();

    /**
     * Glass door panes queued by render() this frame, drawn once the world's translucent blocks are done (bug fixes
     * 2026-11-15: drawn with the block entities they hid the translucent world behind them; drawn without depth
     * writes, the steel gates' panels painted over them). Normal translucent type, depth tested + written.
     */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onRenderLevel(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || PENDING.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var dispatcher = mc.getBlockRenderer();
        var buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.translucent();
        var vc = buffers.getBuffer(type);
        for (Pending p : PENDING) {
            dispatcher.getModelRenderer().renderModel(p.pose().last(), vc, p.state(), dispatcher.getBlockModel(p.state()),
                    1f, 1f, 1f, p.light(), p.overlay(), ModelData.EMPTY, type);
        }
        PENDING.clear();
        buffers.endBatch(type);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
