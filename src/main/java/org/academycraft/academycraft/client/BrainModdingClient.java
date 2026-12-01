package org.academycraft.academycraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.BrainModData;

/**
 * Client half of Brain Modding's {@link BrainModData.Module#WIDER_FOV} module (user: "both"): camera FOV
 * widened, plus through-wall outlines on hostile mobs around the player (purely client-side -- the client
 * already knows every tracked mob nearby). Both scale with the skill's exp, read from the synced
 * {@code AbilityData}. Active state comes from {@link BodyEffectClient} (kind BRAIN).
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class BrainModdingClient {

    private static final net.minecraft.resources.ResourceLocation SKILL_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "brain_modding");
    private static final float FOV_MIN_EXP = 10f, FOV_MAX_EXP = 20f;
    private static final float RADIUS_MIN_EXP = 16f, RADIUS_MAX_EXP = 24f;

    private BrainModdingClient() {
    }

    private static boolean fovOn(LocalPlayer player) {
        return player != null && BodyEffectClient.isActive(player.getId(), BodyEffectClient.Kind.BRAIN)
                && player.getData(ModAttachments.BRAIN_MOD_DATA).has(BrainModData.Module.WIDER_FOV);
    }

    private static float exp(LocalPlayer player) {
        return player.getData(ModAttachments.ABILITY_DATA).getSkillExp(SKILL_ID);
    }

    /**
     * Pain Reduction's "no damage effect" (like Tensura's Pain Resistance, which cancels
     * {@code GameRenderer.bobHurt} via a mixin -- this project has no mixins): vanilla's hurt camera
     * shake and red hurt tint both read {@code hurtTime}, set client-side by the hurt-animation packet,
     * so zeroing it every frame while the module is on removes both.
     */
    @SubscribeEvent
    public static void onRenderFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.hurtTime > 0
                && BodyEffectClient.isActive(player.getId(), BodyEffectClient.Kind.BRAIN)
                && player.getData(ModAttachments.BRAIN_MOD_DATA).has(BrainModData.Module.PAIN_REDUCTION)) {
            player.hurtTime = 0;
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.usedConfiguredFov() || !fovOn(player)) {
            return;
        }
        event.setFOV(event.getFOV() + Mth.lerp(exp(player), FOV_MIN_EXP, FOV_MAX_EXP));
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || !fovOn(player)) {
            return;
        }
        float radius = Mth.lerp(exp(player), RADIUS_MIN_EXP, RADIUS_MAX_EXP);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var mobs = mc.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e instanceof Enemy && e.isAlive() && e.distanceToSqr(player) <= radius * radius);
        if (mobs.isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = CloneVisionRenderer.linesThroughWalls();
        var lines = buffers.getBuffer(type);
        for (LivingEntity mob : mobs) {
            Vec3 lerped = mob.getPosition(partial).subtract(mob.position());
            AABB box = mob.getBoundingBox().move(lerped).inflate(0.05);
            LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.65f, 0.2f, 0.75f);
        }
        RenderSystem.disableDepthTest();
        buffers.endBatch(type);
        RenderSystem.enableDepthTest();
        pose.popPose();
    }
}
