package org.academycraft.academycraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.renderer.TornadoRender;
import org.academycraft.academycraft.network.ClientboundPlasmaPayload;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Plasma Sphere visuals = the ORIGINAL vecmanip effects, ported:
 * <ul>
 *   <li>PlasmaBodyEffect: 4 big + 4..6 small metaballs drifting on sine paths around the ball, ray-marched by the
 *   original plasma_body shader (shaders/core/plasma_body.*) on a 22-block camera-facing billboard; alpha fades in at
 *   0.3 / s, out at 1 / s, drawn squared (original values).</li>
 *   <li>The charging Tornado: TornadoEffect(12, 8, 1, 0.3) standing on the ground under the ball (raytrace down 20),
 *   alpha 0 -> 1 over 20 ticks while charging, gone over 20 ticks after release; drawn at alpha x 0.5 x 0.7.</li>
 * </ul>
 * Fed by ClientboundPlasmaPayload (server VecPlasma) every tick.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class PlasmaClient {

    private static final float BILLBOARD = 22f;
    @Nullable
    private static ShaderInstance shader;
    private static final Map<Integer, ClientBall> BALLS = new HashMap<>();

    private PlasmaClient() {
    }

    private record Trig(float amp, float speed, float dphase) {
        float phase(float time) {
            return speed * time - dphase;
        }
    }

    private record Inst(float size, Vector3f center, Trig h, Trig v) {
    }

    private static final class ClientBall {
        final List<Inst> balls = new ArrayList<>();
        final long born;
        Vec3 pos, prev;
        @Nullable
        Vec3 tornadoBase;
        int state;
        long lastUpdate;
        float alpha, tornadoAlpha;

        ClientBall(Vec3 pos, long now) {
            this.pos = pos;
            this.prev = pos;
            this.born = now;
            Random r = new Random();
            for (int i = 0; i < 4; i++) {
                balls.add(new Inst(range(r, 1, 1.5f), new Vector3f(range(r, -1.5f, 1.5f), range(r, -1.5f, 1.5f), range(r, -1.5f, 1.5f)),
                        trig(r, 1f), trig(r, 1f)));
            }
            int small = 4 + r.nextInt(3);
            for (int i = 0; i < small; i++) {
                balls.add(new Inst(range(r, 0.1f, 0.3f), new Vector3f(range(r, -3, 3), range(r, -3, 3), range(r, -3, 3)),
                        trig(r, 2.5f), trig(r, 2.5f)));
            }
        }

        private static float range(Random r, float a, float b) {
            return a + r.nextFloat() * (b - a);
        }

        private static Trig trig(Random r, float size) {
            return new Trig(range(r, 1.4f, 2f) * size, range(r, 0.5f, 0.7f), range(r, 0, (float) Math.PI * 2));
        }
    }

    public static void handle(ClientboundPlasmaPayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        Vec3 pos = new Vec3(p.x(), p.y(), p.z());
        ClientBall b = BALLS.get(p.id());
        if (b == null) {
            if (p.state() == ClientboundPlasmaPayload.GONE) {
                return;
            }
            b = new ClientBall(pos, now);
            BALLS.put(p.id(), b);
            // Tornado: on the ground under the ball (original: raytrace 20 down).
            HitResult hit = level.clip(new ClipContext(pos, pos.subtract(0, 20, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            b.tornadoBase = hit.getType() == HitResult.Type.MISS ? pos.subtract(0, 20, 0) : hit.getLocation();
        }
        b.prev = b.pos;
        b.pos = pos;
        b.state = p.state();
        b.lastUpdate = now;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            BALLS.clear();
            return;
        }
        long now = level.getGameTime();
        for (Iterator<ClientBall> it = BALLS.values().iterator(); it.hasNext(); ) {
            ClientBall b = it.next();
            boolean gone = b.state == ClientboundPlasmaPayload.GONE || now - b.lastUpdate > 10;
            if (now - b.lastUpdate > 1) {
                b.prev = b.pos; // no update this tick: stop interpolating
            }
            // Original PlasmaBodyEffect.updateAlpha: towards 1 at 0.3 / s, towards 0 at 1 / s.
            b.alpha = gone ? Math.max(0, b.alpha - 0.05f) : Math.min(1, b.alpha + 0.015f);
            // Original Tornado: in over 20 ticks while charging, out over 20 ticks afterwards.
            b.tornadoAlpha = b.state == ClientboundPlasmaPayload.CHARGING && !gone
                    ? Math.min(1, b.tornadoAlpha + 0.05f) : Math.max(0, b.tornadoAlpha - 0.05f);
            if (gone && b.alpha <= 0.001f && b.tornadoAlpha <= 0) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || BALLS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double gameTime = mc.level.getGameTime() + pt;
        PoseStack ps = event.getPoseStack();

        // Tornadoes (original TornadoRenderer, through the shared port).
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType tornadoType = RenderType.entityTranslucentEmissive(TornadoRender.TEXTURE);
        boolean anyTornado = false;
        for (Map.Entry<Integer, ClientBall> e : BALLS.entrySet()) {
            ClientBall b = e.getValue();
            if (b.tornadoAlpha <= 0 || b.tornadoBase == null) {
                continue;
            }
            ps.pushPose();
            ps.translate(b.tornadoBase.x - cam.x, b.tornadoBase.y - cam.y, b.tornadoBase.z - cam.z);
            TornadoRender.draw(buffers.getBuffer(tornadoType), ps.last(), new Random(e.getKey() * 7919L), gameTime / 20.0 * 4.0,
                    b.tornadoAlpha * 0.5f * 0.7f, 12, 8, 1, 0.3);
            ps.popPose();
            anyTornado = true;
        }
        if (anyTornado) {
            buffers.endBatch(tornadoType);
        }

        // Plasma bodies (original shader).
        if (shader == null) {
            return;
        }
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(ps.last().pose());
        Vector3f left = new Vector3f(camera.getLeftVector()).mul(BILLBOARD / 2), up = new Vector3f(camera.getUpVector()).mul(BILLBOARD / 2);
        for (ClientBall b : BALLS.values()) {
            float a = b.alpha * b.alpha;
            if (a <= 0.001f) {
                continue;
            }
            Vec3 c = b.prev.lerp(b.pos, pt).subtract(cam);
            float t = (float) ((gameTime - b.born) / 20.0);
            int n = Math.min(10, b.balls.size());
            for (int i = 0; i < 10; i++) {
                var u = shader.safeGetUniform("Ball" + i);
                if (i >= n) {
                    u.set(0f, 0f, 0f, 0f);
                    continue;
                }
                Inst in = b.balls.get(i);
                float hp = in.h.phase(t), vp = in.v.phase(t);
                Vector4f p = new Vector4f((float) c.x + in.center.x + in.h.amp * Mth.sin(hp),
                        (float) c.y + in.center.y + in.v.amp * Mth.sin(vp),
                        (float) c.z + in.center.z + in.h.amp * Mth.cos(hp), 1f);
                view.transform(p);
                u.set(p.x, p.y, -p.z, in.size);
            }
            shader.safeGetUniform("BallCount").set((float) n);
            shader.safeGetUniform("Alpha").set(a);

            RenderSystem.setShader(() -> shader);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            Matrix4f pose = ps.last().pose();
            float cx = (float) c.x, cy = (float) c.y, cz = (float) c.z;
            bb.addVertex(pose, cx + left.x + up.x, cy + left.y + up.y, cz + left.z + up.z);
            bb.addVertex(pose, cx + left.x - up.x, cy + left.y - up.y, cz + left.z - up.z);
            bb.addVertex(pose, cx - left.x - up.x, cy - left.y - up.y, cz - left.z - up.z);
            bb.addVertex(pose, cx - left.x + up.x, cy - left.y + up.y, cz - left.z + up.z);
            BufferUploader.drawWithShader(bb.buildOrThrow());
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    /** Shader registration lives on the MOD bus. */
    @EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {
        }

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "plasma_body"), DefaultVertexFormat.POSITION), s -> shader = s);
        }
    }
}
