package org.academycraft.academycraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Draws a wireframe box around every position {@link ClientOreHighlights} currently has active --
 * the visual half of Electric Sense (see {@code ability.vanilla.electromaster.skill.
 * ElectricSenseSkill}), which does the actual server-side scan. Uses the same {@code
 * LevelRenderer.renderLineBox} vanilla already uses for the block-breaking outline, just at
 * arbitrary positions instead of the block the player is looking at.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class OreHighlightRenderer {

    private OreHighlightRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        var active = ClientOreHighlights.getActive(mc.level.getGameTime());
        if (active.isEmpty()) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        var lineBuffer = bufferSource.getBuffer(RenderType.lines());
        for (BlockPos pos : active) {
            AABB box = new AABB(pos).inflate(0.02);
            LevelRenderer.renderLineBox(poseStack, lineBuffer, box, 1.0f, 0.85f, 0.2f, 0.8f);
        }
        bufferSource.endBatch(RenderType.lines());

        poseStack.popPose();
    }
}
