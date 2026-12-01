package org.academycraft.academycraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundCloneVisionPayload;

import java.util.List;
import java.util.OptionalDouble;

/**
 * Radio Noise shared vision: outlines (through walls) of hostile mobs near your clones in red, and the
 * clones themselves in cyan. Fed by {@link ClientboundCloneVisionPayload} every half second; marks
 * expire if no update arrives (e.g. you forgot Radio Noise or left the dimension).
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class CloneVisionRenderer {

    private static final int EXPIRE_TICKS = 30;

    private static List<ClientboundCloneVisionPayload.Mark> marks = List.of();
    private static long receivedAt;

    /** Lines drawn without depth testing, so they show through walls. */
    private static final RenderType LINES_THROUGH_WALLS = NoDepthLines.TYPE;

    /** Shared no-depth line type (also Brain Modding's awareness outlines). Flush with depth test off. */
    static RenderType linesThroughWalls() {
        return LINES_THROUGH_WALLS;
    }

    private CloneVisionRenderer() {
    }

    public static void handle(ClientboundCloneVisionPayload payload) {
        marks = payload.marks();
        Minecraft mc = Minecraft.getInstance();
        receivedAt = mc.level == null ? 0 : mc.level.getGameTime();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || marks.isEmpty() || mc.level.getGameTime() - receivedAt > EXPIRE_TICKS) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(LINES_THROUGH_WALLS);
        for (ClientboundCloneVisionPayload.Mark m : marks) {
            AABB box = new AABB(m.minX(), m.minY(), m.minZ(), m.maxX(), m.maxY(), m.maxZ()).inflate(0.05);
            if (m.hostile()) {
                LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.25f, 0.2f, 0.9f);
            } else {
                LevelRenderer.renderLineBox(pose, lines, box, 0.3f, 0.95f, 1.0f, 0.7f);
            }
        }
        // Vanilla's NO_DEPTH_TEST shard ("always") never touches GL state -- it assumes depth testing is
        // already off, which it isn't at this stage. Turn it off ourselves for the flush.
        RenderSystem.disableDepthTest();
        buffers.endBatch(LINES_THROUGH_WALLS);
        RenderSystem.enableDepthTest();
        pose.popPose();
    }

    /** RenderType subclass only to reach the protected state shards for a no-depth-test line type. */
    private static final class NoDepthLines extends RenderType {
        static final RenderType TYPE = create(Academycraft.MODID + "_lines_through_walls",
                DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(2.0)))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(MAIN_TARGET)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .createCompositeState(false));

        private NoDepthLines(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling,
                             boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
