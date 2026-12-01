package org.academycraft.academycraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.joml.Matrix4f;

/**
 * Port of the original's {@code RenderMarker} (Threatening Teleport's target marker): an L-shaped bracket at each of
 * the 8 corners of the target's box (or a 0.5 box at the drop point), full bright, bobbing 0.05 blocks with
 * sin(time / 400 ms). Colours from {@code TTContextC}: normal (186,186,186) / threatening (186,178,35). The original
 * alphas (186 / 42) are kept for normal, raised for the yellow one, which was nearly invisible.
 * <p>Two independent markers: the AIM one (Threatening / Replace's current target) and the LOCKED one (Replace's
 * first target, {@link ClientboundTpMarkerPayload#LOCK}, drawn in the original's yellow with a steady alpha).
 * Each expires on its own if the server stops refreshing it (lost key-up, logout...).
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class TpMarkerClient {

    private static final int EXPIRE_TICKS = 6;
    private static ClientboundTpMarkerPayload marker, locked;
    private static long lastUpdate, lastLocked;

    private TpMarkerClient() {
    }

    public static void receive(ClientboundTpMarkerPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if ((p.flags() & ClientboundTpMarkerPayload.MARK) != 0) {
            TpMarkClient.receive(p);
            return;
        }
        long now = mc.level == null ? 0 : mc.level.getGameTime();
        boolean lock = (p.flags() & ClientboundTpMarkerPayload.LOCK) != 0;
        if ((p.flags() & ClientboundTpMarkerPayload.CLEAR) != 0) {
            if (lock) {
                locked = null;
            } else {
                marker = null;
                locked = null;
            }
            return;
        }
        if (lock) {
            locked = p;
            lastLocked = now;
        } else {
            marker = p;
            lastUpdate = now;
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (marker == null && locked == null)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            marker = locked = null;
            return;
        }
        long now = mc.level.getGameTime();
        if (marker != null && now - lastUpdate > EXPIRE_TICKS) {
            marker = null;
        }
        if (locked != null && now - lastLocked > EXPIRE_TICKS) {
            locked = null;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double bob = 0.05 * Math.sin(System.currentTimeMillis() / 400.0);
        pose.pushPose();
        pose.translate(-cam.x, -cam.y + bob, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (locked != null) {
            draw(mc, pose, lines, locked, pt, 186 / 255f, 178 / 255f, 35 / 255f, 1f);
        }
        if (marker != null && (locked == null || marker.targetId() < 0 || marker.targetId() != locked.targetId())) {
            boolean threat = (marker.flags() & ClientboundTpMarkerPayload.THREAT) != 0;
            if ((marker.flags() & ClientboundTpMarkerPayload.RED) != 0) {
                draw(mc, pose, lines, marker, pt, (threat ? 185 : 74) / 255f, (threat ? 25 : 74) / 255f, (threat ? 25 : 74) / 255f,
                        (threat ? 180 : 160) / 255f);
            } else {
                draw(mc, pose, lines, marker, pt, 186 / 255f, (threat ? 178 : 186) / 255f, (threat ? 35 : 186) / 255f,
                        threat ? 0.85f : 186 / 255f);
            }
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    private static void draw(Minecraft mc, PoseStack pose, VertexConsumer lines, ClientboundTpMarkerPayload m, float pt,
                             float r, float g, float b, float a) {
        AABB box;
        if ((m.flags() & ClientboundTpMarkerPayload.CUBE) != 0) {
            // Matter Annihilation: full wireframe cube (targetId = edge length) plus the corner brackets.
            double h = m.targetId() / 2.0;
            box = new AABB(m.x() - h, m.y() - h, m.z() - h, m.x() + h, m.y() + h, m.z() + h).inflate(0.02);
            boolean ready = (m.flags() & ClientboundTpMarkerPayload.READY) != 0;
            float decay = ((m.flags() >> ClientboundTpMarkerPayload.DECAY_SHIFT) & 15) / 15f;
            if (ready) { // fully charged: red, flickering harder as it breaks down
                r = 0.9f;
                g = 0.12f;
                b = 0.12f;
                a = 0.9f - 0.5f * decay * (float) Math.abs(Math.sin(System.currentTimeMillis() / (90.0 - 60 * decay)));
            }
            Matrix4f mat0 = pose.last().pose();
            java.util.Random rnd = new java.util.Random(System.currentTimeMillis() / 80);
            for (int i = 0; i < 4; i++) {
                double x = (i & 1) == 0 ? box.minX : box.maxX, z = (i & 2) == 0 ? box.minZ : box.maxZ;
                edge(lines, pose, mat0, x, box.minY, z, x, box.maxY, z, r, g, b, a * 0.6f, decay, rnd);
                double y = (i & 1) == 0 ? box.minY : box.maxY;
                double zz = (i & 2) == 0 ? box.minZ : box.maxZ, xx = (i & 2) == 0 ? box.minX : box.maxX;
                edge(lines, pose, mat0, box.minX, y, zz, box.maxX, y, zz, r, g, b, a * 0.6f, decay, rnd);
                edge(lines, pose, mat0, xx, y, box.minZ, xx, y, box.maxZ, r, g, b, a * 0.6f, decay, rnd);
            }
        } else {
        Entity target = m.targetId() >= 0 ? mc.level.getEntity(m.targetId()) : null;
        if (target != null) {
            Vec3 pos = target.getPosition(pt);
            box = target.getBoundingBox().move(pos.subtract(target.position())).inflate(0.05);
        } else {
            box = new AABB(m.x() - 0.25, m.y() - 0.25, m.z() - 0.25, m.x() + 0.25, m.y() + 0.25, m.z() + 0.25);
        }
        }
        Matrix4f mat = pose.last().pose();
        double lx = box.getXsize() * 0.25, ly = box.getYsize() * 0.25, lz = box.getZsize() * 0.25;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX;
            double y = (i & 2) == 0 ? box.minY : box.maxY;
            double z = (i & 4) == 0 ? box.minZ : box.maxZ;
            double sx = (i & 1) == 0 ? 1 : -1, sy = (i & 2) == 0 ? 1 : -1, sz = (i & 4) == 0 ? 1 : -1;
            seg(lines, pose, mat, x, y, z, x + sx * lx, y, z, r, g, b, a);
            seg(lines, pose, mat, x, y, z, x, y + sy * ly, z, r, g, b, a);
            seg(lines, pose, mat, x, y, z, x, y, z + sz * lz, r, g, b, a);
        }
    }

    /**
     * A cube edge in 8 pieces; with {@code decay} > 0 pieces drop out and the rest shake -- the cube breaking down.
     */
    private static void edge(VertexConsumer vc, PoseStack pose, Matrix4f m, double x0, double y0, double z0,
                             double x1, double y1, double z1, float r, float g, float b, float a, float decay, java.util.Random rnd) {
        int n = 8;
        for (int k = 0; k < n; k++) {
            if (decay > 0 && rnd.nextFloat() < decay * 0.6f) {
                continue;
            }
            double t0 = k / (double) n, t1 = (k + 1) / (double) n;
            double j = decay * 0.12;
            double jx = (rnd.nextDouble() - 0.5) * j, jy = (rnd.nextDouble() - 0.5) * j, jz = (rnd.nextDouble() - 0.5) * j;
            seg(vc, pose, m, x0 + (x1 - x0) * t0 + jx, y0 + (y1 - y0) * t0 + jy, z0 + (z1 - z0) * t0 + jz,
                    x0 + (x1 - x0) * t1 + jx, y0 + (y1 - y0) * t1 + jy, z0 + (z1 - z0) * t1 + jz, r, g, b, a);
        }
    }

    private static void seg(VertexConsumer vc, PoseStack pose, Matrix4f m, double x0, double y0, double z0,
                            double x1, double y1, double z1, float r, float g, float b, float a) {
        float nx = (float) (x1 - x0), ny = (float) (y1 - y0), nz = (float) (z1 - z0);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-6f) {
            return;
        }
        nx /= len;
        ny /= len;
        nz /= len;
        vc.addVertex(m, (float) x0, (float) y0, (float) z0).setColor(r, g, b, a).setNormal(pose.last(), nx, ny, nz);
        vc.addVertex(m, (float) x1, (float) y1, (float) z1).setColor(r, g, b, a).setNormal(pose.last(), nx, ny, nz);
    }
}
