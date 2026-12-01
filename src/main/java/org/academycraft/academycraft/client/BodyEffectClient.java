package org.academycraft.academycraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.render.arc.ArcGeometry;
import org.academycraft.academycraft.client.render.arc.ArcPatterns;
import org.academycraft.academycraft.network.ClientboundBodyEffectPayload;
import org.academycraft.academycraft.sound.ModSounds;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Client side of the Body Electric body effects (Body Stimulation, Ion Sheath, Rampage Dress), driven by
 * {@link ClientboundBodyEffectPayload}: per entity, which effects are on, one quiet continuous loop sound
 * per effect, and crackling arcs.
 * <p>
 * Arcs are a port of the original's {@code EntityIntensifyEffect} ({@code EntitySurroundArc} of
 * {@code ArcType.THIN} sub-arcs): on activation the head-to-feet sweep (3-4 arcs on a ring at heights
 * 2, 1.8, 1.5, 1, 0.5, 0, -0.1 over ticks 0-8), then (new) a steady trickle while active. Each
 * {@link SubArc} behaves like the original's: random 3-axis rotation, swaps template, flickers, dies after
 * ~life ticks, drawn at 0.3 scale with the real {@code line_segment.png}. Each kind has its own rate,
 * radius and tint (Ion Sheath = sparse, wider bluish shell; Rampage = dense, hot white). In first person,
 * arcs above chest height are skipped so they don't cover the view.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class BodyEffectClient {

    public enum Kind {
        // ambientChance, rMin, rMax, sweep, r, g, b, loop sound, volume (self), volume (others), pitch
        STIMULATION(0.55, 0.45, 0.6, true, 255, 255, 255, ModSounds.EM_INTENSIFY_LOOP::get, 0.25f, 0.35f, 1.0f),
        ION_SHEATH(0.35, 0.72, 0.8, false, 150, 200, 255, ModSounds.EM_LF_LOOP::get, 0.2f, 0.3f, 1.0f),
        RAMPAGE(0.9, 0.4, 0.55, true, 255, 240, 220, ModSounds.EM_INTENSIFY_LOOP::get, 0.3f, 0.4f, 1.35f),
        // Culmination of the three: dense arcs from skin out to the shell radius, white-blue.
        HEAVENLY(1.6, 0.4, 0.8, true, 225, 235, 255, ModSounds.EM_INTENSIFY_LOOP::get, 0.32f, 0.45f, 1.6f),
        // State only (FOV/awareness gate): no arcs, no sound.
        BRAIN(0, 0, 0, false, 255, 255, 255, null, 0f, 0f, 1f);

        final double ambientChance, rMin, rMax;
        final boolean sweep;
        final int r, g, b;
        final Supplier<SoundEvent> sound;
        final float selfVolume, otherVolume, pitch;

        Kind(double ambientChance, double rMin, double rMax, boolean sweep, int r, int g, int b,
             Supplier<SoundEvent> sound, float selfVolume, float otherVolume, float pitch) {
            this.ambientChance = ambientChance;
            this.rMin = rMin;
            this.rMax = rMax;
            this.sweep = sweep;
            this.r = r;
            this.g = g;
            this.b = b;
            this.sound = sound;
            this.selfVolume = selfVolume;
            this.otherVolume = otherVolume;
            this.pitch = pitch;
        }

        static Kind byId(int id) {
            Kind[] values = values();
            return id >= 0 && id < values.length ? values[id] : null;
        }
    }

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/arc/line_segment.png");
    private static final double SCALE = 0.3;
    private static final double[][] SWEEP = {{2, 0}, {1.8, 1}, {1.5, 3}, {1, 4}, {0.5, 6}, {0, 7}, {-0.1, 8}};

    private static final Random RAND = new Random();
    private static final Map<Integer, EntityState> STATES = new HashMap<>();

    private static final class Effect {
        int age;
        Loop loop;
    }

    private static final class EntityState {
        final Map<Kind, Effect> active = new EnumMap<>(Kind.class);
        final List<SubArc> arcs = new ArrayList<>();
    }

    private static final class SubArc {
        final Vec3 offset;
        final Quaternionf rot;
        final Kind kind;
        final int life;
        int template;
        int tick;
        boolean draw = true;

        SubArc(Kind kind, Vec3 offset, int life) {
            this.kind = kind;
            this.offset = offset;
            this.life = life;
            this.rot = new Quaternionf().rotateXYZ(RAND.nextFloat() * Mth.TWO_PI, RAND.nextFloat() * Mth.TWO_PI,
                    RAND.nextFloat() * Mth.TWO_PI);
            this.template = RAND.nextInt(ArcPatterns.thin().length);
        }

        /** frameRate 0.6 / switchRate 0.7, as set by the original EntitySurroundArc. */
        boolean tick() {
            if (RAND.nextDouble() < 0.5 * 0.6) {
                template = RAND.nextInt(ArcPatterns.thin().length);
            }
            if (RAND.nextDouble() < 0.9) {
                tick++;
            }
            if (draw) {
                if (RAND.nextDouble() < 0.4 * 0.7) {
                    draw = false;
                }
            } else if (RAND.nextDouble() < 0.3 * 0.7) {
                draw = true;
            }
            return tick >= life;
        }
    }

    private BodyEffectClient() {
    }

    /** Whether {@code entityId} currently has {@code kind} on (client view). */
    public static boolean isActive(int entityId, Kind kind) {
        EntityState state = STATES.get(entityId);
        return state != null && state.active.containsKey(kind);
    }

    public static void handle(ClientboundBodyEffectPayload payload) {
        Kind kind = Kind.byId(payload.kind());
        Minecraft mc = Minecraft.getInstance();
        if (kind == null || mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.entityId());
        int id = payload.entityId();
        switch (payload.action()) {
            case ClientboundBodyEffectPayload.ACTION_ON -> {
                if (entity == null) {
                    return;
                }
                EntityState state = STATES.computeIfAbsent(id, k -> new EntityState());
                Effect effect = state.active.computeIfAbsent(kind, k -> new Effect());
                if (kind.sound != null && (effect.loop == null || effect.loop.isStopped() || !mc.getSoundManager().isActive(effect.loop))) {
                    effect.loop = new Loop(entity, kind, entity == mc.player);
                    mc.getSoundManager().play(effect.loop);
                }
            }
            case ClientboundBodyEffectPayload.ACTION_OFF -> {
                EntityState state = STATES.get(id);
                if (state != null) {
                    Effect effect = state.active.remove(kind);
                    if (effect != null && effect.loop != null) {
                        effect.loop.requestStop();
                    }
                }
            }
            case ClientboundBodyEffectPayload.ACTION_BURST -> {
                if (entity == null) {
                    return;
                }
                burst(STATES.computeIfAbsent(id, k -> new EntityState()), kind, entity, payload.dx(), payload.dz());
            }
            default -> {
            }
        }
    }

    private static void burst(EntityState state, Kind kind, Entity entity, double dx, double dz) {
        double len = Math.sqrt(dx * dx + dz * dz);
        double baseAngle = len < 1e-4 ? RAND.nextDouble() * Math.PI * 2 : Math.atan2(dx, dz);
        for (int i = 0; i < 7; i++) {
            double theta = baseAngle + (RAND.nextDouble() - 0.5) * 1.6;
            double r = kind.rMax + RAND.nextDouble() * 0.05;
            double y = (0.2 + RAND.nextDouble() * 0.7) * entity.getBbHeight();
            state.arcs.add(new SubArc(kind, new Vec3(r * Math.sin(theta), y, r * Math.cos(theta)), 4 + RAND.nextInt(3)));
        }
    }

    private static void ring(EntityState state, Kind kind, double height) {
        int gen = 3 + RAND.nextInt(2);
        for (int i = 0; i < gen; i++) {
            double r = kind.rMin + RAND.nextDouble() * (kind.rMax - kind.rMin);
            double theta = RAND.nextDouble() * Math.PI * 2;
            state.arcs.add(new SubArc(kind, new Vec3(r * Math.sin(theta), height, r * Math.cos(theta)), 3));
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STATES.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        Iterator<Map.Entry<Integer, EntityState>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, EntityState> e = it.next();
            EntityState state = e.getValue();
            Entity entity = mc.level.getEntity(e.getKey());
            if (entity == null || !entity.isAlive()) {
                for (Effect effect : state.active.values()) {
                    if (effect.loop != null) {
                        effect.loop.requestStop();
                    }
                }
                it.remove();
                continue;
            }
            state.arcs.removeIf(SubArc::tick);
            double height = entity.getBbHeight();
            for (Map.Entry<Kind, Effect> ke : state.active.entrySet()) {
                Kind kind = ke.getKey();
                Effect effect = ke.getValue();
                if (kind.sweep) {
                    for (double[] step : SWEEP) {
                        if (effect.age == (int) step[1]) {
                            ring(state, kind, step[0] / 2.0 * height);
                        }
                    }
                }
                // ambientChance > 1 = that many arcs per tick on average.
                for (double chance = kind.ambientChance; effect.age > 8 && chance > 0; chance -= 1) {
                    if (RAND.nextDouble() >= chance) {
                        break;
                    }
                    double r = kind.rMin + RAND.nextDouble() * (kind.rMax - kind.rMin);
                    double theta = RAND.nextDouble() * Math.PI * 2;
                    double y = RAND.nextDouble() * height;
                    state.arcs.add(new SubArc(kind, new Vec3(r * Math.sin(theta), y, r * Math.cos(theta)), 3 + RAND.nextInt(3)));
                }
                effect.age++;
            }
            if (state.active.isEmpty() && state.arcs.isEmpty()) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || STATES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucentEmissive(TEXTURE);
        VertexConsumer buffer = buffers.getBuffer(type);
        ArcGeometry.Arc[] templates = ArcPatterns.thin();

        for (Map.Entry<Integer, EntityState> e : STATES.entrySet()) {
            Entity entity = mc.level.getEntity(e.getKey());
            if (entity == null) {
                continue;
            }
            boolean self = firstPerson && entity == mc.getCameraEntity();
            Vec3 base = entity.getPosition(partial);
            for (SubArc arc : e.getValue().arcs) {
                if (!arc.draw || (self && arc.offset.y > entity.getEyeHeight() - 0.7)) {
                    continue;
                }
                ArcGeometry.Arc geo = templates[arc.template];
                pose.pushPose();
                pose.translate(base.x + arc.offset.x - cam.x, base.y + arc.offset.y - cam.y, base.z + arc.offset.z - cam.z);
                pose.mulPose(arc.rot);
                pose.scale((float) SCALE, (float) SCALE, (float) SCALE);
                pose.translate(-geo.length / 2, 0, 0);
                drawArc(buffer, pose.last().pose(), geo, arc.kind);
                pose.popPose();
            }
        }
        buffers.endBatch(type);
    }

    private static void drawArc(VertexConsumer buffer, Matrix4f mat, ArcGeometry.Arc geo, Kind kind) {
        for (ArcGeometry.Segment s : geo.segments) {
            Vec3 segDir = s.end().subtract(s.start());
            Vec3 cross = segDir.cross(new Vec3(0, 0, 1));
            cross = cross.lengthSqr() < 1.0e-6 ? new Vec3(0, 1, 0) : cross.normalize();
            int a = Math.round(Mth.clamp((float) s.alpha(), 0f, 1f) * 255);
            vertex(buffer, mat, s.start().add(cross.scale(s.startWidth())), 0, 0, a, kind);
            vertex(buffer, mat, s.start().subtract(cross.scale(s.startWidth())), 0, 1, a, kind);
            vertex(buffer, mat, s.end().subtract(cross.scale(s.endWidth())), 1, 1, a, kind);
            vertex(buffer, mat, s.end().add(cross.scale(s.endWidth())), 1, 0, a, kind);
        }
    }

    private static void vertex(VertexConsumer buffer, Matrix4f mat, Vec3 p, float u, float v, int alpha, Kind kind) {
        buffer.addVertex(mat, (float) p.x, (float) p.y, (float) p.z)
                .setColor(kind.r, kind.g, kind.b, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0, 1, 0);
    }

    /** Continuous quiet loop following the entity (same pattern as {@link CurrentChargingSoundInstance}). */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final Entity entity;

        Loop(Entity entity, Kind kind, boolean self) {
            super(kind.sound.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.entity = entity;
            this.looping = true;
            this.delay = 0;
            this.volume = self ? kind.selfVolume : kind.otherVolume;
            this.pitch = kind.pitch;
            this.x = entity.getX();
            this.y = entity.getY() + 1.0;
            this.z = entity.getZ();
        }

        @Override
        public void tick() {
            if (!entity.isAlive() || entity.isRemoved()) {
                stop();
                return;
            }
            this.x = entity.getX();
            this.y = entity.getY() + 1.0;
            this.z = entity.getZ();
        }

        void requestStop() {
            stop();
        }
    }
}
