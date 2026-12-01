package org.academycraft.academycraft.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.particle.ModParticles;

/**
 * Port of the original's Mark Teleport mark ({@code EntityTPMarking} + {@code MarkRender}), shown only to the caster:
 * a player-shaped ghost (vanilla biped model, the original's {@code SimpleModelBiped}) at the landing spot, facing
 * the caster's yaw, textured with the animated {@code effects/tp_mark} sequence (7 frames, one per 2.5 ticks), drawn
 * through walls, unlit; white when the jump is valid, red (1, 0.2, 0.2) when it isn't. While valid it sheds
 * {@code tp_particle} specks (40% chance a tick, within +-1 block, 0.2..1.6 high, drifting up).
 * Driven by {@link ClientboundTpMarkerPayload} with the MARK flag (sent every tick while the key is held).
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class TpMarkClient {

    private static final int FRAMES = 7, EXPIRE_TICKS = 6;
    private static final ResourceLocation[] TEX = new ResourceLocation[FRAMES];

    static {
        for (int i = 0; i < FRAMES; i++) {
            TEX[i] = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effect/tp_mark/" + i + ".png");
        }
    }

    private static HumanoidModel<LivingEntity> model;
    private static Vec3 pos;
    private static boolean available, penetrate;
    private static long start, lastUpdate;

    private TpMarkClient() {
    }

    static void receive(ClientboundTpMarkerPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if ((p.flags() & ClientboundTpMarkerPayload.CLEAR) != 0 || mc.level == null) {
            pos = null;
            lockedSlot = -1;
            return;
        }
        long now = mc.level.getGameTime();
        if (pos == null) {
            start = now;
        }
        boolean wasPenetrate = pos != null && penetrate;
        pos = new Vec3(p.x(), p.y(), p.z());
        available = (p.flags() & ClientboundTpMarkerPayload.AVAILABLE) != 0;
        penetrate = (p.flags() & ClientboundTpMarkerPayload.PENETRATE) != 0;
        if (penetrate && !wasPenetrate && mc.player != null) {
            lockedSlot = mc.player.getInventory().selected;
        }
        lastUpdate = now;
    }

    private static HumanoidModel<LivingEntity> model() {
        if (model == null) {
            ModelPart root = LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0f), 64, 32).bakeRoot();
            model = new HumanoidModel<>(root);
        }
        return model;
    }

    /** Hotbar slot held when Penetrate's mark appeared: kept while the mark is up (the wheel moves the mark). */
    private static int lockedSlot = -1;

    private static void sendScroll(int dir) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new org.academycraft.academycraft.network.ServerboundTpInputPayload(
                org.academycraft.academycraft.network.ServerboundTpInputPayload.SCROLL, dir, ""));
    }

    /** Penetrate Teleport: while its mark is shown the mouse wheel moves the mark instead of the hotbar (original). */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST, receiveCanceled = true)
    public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || !penetrate || mc.screen != null || event.getScrollDeltaY() == 0) {
            return;
        }
        sendScroll(event.getScrollDeltaY() > 0 ? 1 : -1);
        event.setCanceled(true);
    }

    /**
     * Backup for the wheel: if the hotbar slot changed anyway while Penetrate's mark is up, that change WAS a wheel step
     * (vanilla: wheel up = previous slot) -- turn it into a mark step and put the held slot back.
     */
    private static void guardHotbar(Minecraft mc) {
        if (!penetrate || lockedSlot < 0 || mc.player == null) {
            return;
        }
        int sel = mc.player.getInventory().selected;
        if (sel != lockedSlot) {
            int diff = Math.floorMod(sel - lockedSlot, 9); // 1..8: steps to the right
            sendScroll(diff <= 4 ? -1 : 1);                 // right = wheel down = closer
            mc.player.getInventory().selected = lockedSlot;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || mc.level == null || mc.isPaused()) {
            return;
        }
        if (mc.level.getGameTime() - lastUpdate > EXPIRE_TICKS) {
            pos = null;
            lockedSlot = -1;
            return;
        }
        guardHotbar(mc);
        RandomSource r = mc.level.random;
        if (available && r.nextDouble() < 0.4) {
            mc.level.addParticle(ModParticles.TP.get(), pos.x + r.nextDouble() * 2 - 1, pos.y + 0.2 + r.nextDouble() * 1.4,
                    pos.z + r.nextDouble() * 2 - 1, r.nextDouble() * 0.06 - 0.03, r.nextDouble() * 0.05, r.nextDouble() * 0.06 - 0.03);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // AFTER_TRANSLUCENT_BLOCKS: after the translucent pass (window glass never paints over the mark) with the normal
        // camera transform -- AFTER_LEVEL (tried 2026-12-01) put the mark off the cursor, worst looking up / down.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || pos == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        int frame = (int) (((mc.level.getGameTime() - start) + pt) / 2.5f) % FRAMES;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(pos.x - cam.x, pos.y - cam.y + 1.5, pos.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180f - mc.player.getViewYRot(pt)));
        pose.scale(-1f, -1f, 1f);
        HumanoidModel<LivingEntity> m = model();
        m.young = false;
        m.crouching = false;
        m.riding = false;
        m.setAllVisible(true);
        int color = available ? 0xFFFFFFFF : 0xFFFF3333;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = Ghost.of(TEX[frame]);
        m.renderToBuffer(pose, buffers.getBuffer(type), 0xF000F0, OverlayTexture.NO_OVERLAY, color);
        buffers.endBatch(type);
        pose.popPose();
    }

    /** RenderType subclass only to reach the protected state shards: translucent, unlit, no depth test, no cull. */
    private static final class Ghost extends RenderType {
        private static final Map<ResourceLocation, RenderType> CACHE = new HashMap<>();

        static RenderType of(ResourceLocation tex) {
            return CACHE.computeIfAbsent(tex, t -> create(Academycraft.MODID + "_tp_mark", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 256, false, true,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .setOverlayState(OVERLAY)
                            .createCompositeState(false)));
        }

        private Ghost(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling,
                      boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
