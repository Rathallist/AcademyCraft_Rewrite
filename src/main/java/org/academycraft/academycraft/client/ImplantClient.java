package org.academycraft.academycraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;
import org.academycraft.academycraft.entity.robot.RobotEntity;
import org.academycraft.academycraft.implant.Implant;

/**
 * Threat Scanner implant (Phase 5c): through-wall outlines within {@link Implant#SCANNER_RANGE} -- hostile mobs and
 * hostile robots in red/orange, city surveillance (security robots, cameras) in cyan. Client-side from the synced
 * implant data; goes dark while the implants are disrupted. Same see-through line pass as Brain Modding's.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class ImplantClient {

    private ImplantClient() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null
                || !player.getData(ModAttachments.IMPLANT_DATA).active(Implant.THREAT_SCANNER, mc.level.getGameTime())) {
            return;
        }
        int r = Implant.SCANNER_RANGE;
        var targets = mc.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                e -> e != player && e.isAlive() && e.distanceToSqr(player) <= r * r
                        && (e instanceof Enemy || e instanceof CityRobotEntity));
        if (targets.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = CloneVisionRenderer.linesThroughWalls();
        var lines = buffers.getBuffer(type);
        for (Entity e : targets) {
            Vec3 lerped = e.getPosition(partial).subtract(e.position());
            AABB box = e.getBoundingBox().move(lerped).inflate(0.05);
            if (e instanceof CityRobotEntity) {
                LevelRenderer.renderLineBox(pose, lines, box, 0.3f, 0.9f, 1.0f, 0.8f);
            } else if (e instanceof RobotEntity) {
                LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.45f, 0.1f, 0.85f);
            } else {
                LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.2f, 0.2f, 0.75f);
            }
        }
        RenderSystem.disableDepthTest();
        buffers.endBatch(type);
        RenderSystem.enableDepthTest();
        pose.popPose();
    }
}
