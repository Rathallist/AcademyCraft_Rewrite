package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundPlasmaPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Vector Manipulation L5 -- Plasma Sphere runtime: a port of the original PlasmaCannon. While charging, the air
 * {@link #HEIGHT} blocks above the caster is compressed into a plasma ball fed by a tornado; released once fully
 * charged, it flies at {@link #SPEED} blocks / tick to the point the caster looked at (up to {@link #AIM_RANGE}) and
 * detonates on arrival, on touching anything solid, or after {@link #MAX_FLIGHT} ticks: 80..150 damage to everything
 * within {@link #BLAST_RADIUS} + an explosion of power 12..15 (original values). Visuals = the ORIGINAL effects on the
 * client (client.PlasmaClient: plasma_body metaball shader + TornadoEffect(12, 8, 1, 0.3)), fed by a
 * ClientboundPlasmaPayload every tick to players within {@link #VIEW_RANGE}. ALL tuning here; keys in
 * skill.PlasmaSphereSkill.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecPlasma {

    public static final double HEIGHT = 15, SPEED = 1, AIM_RANGE = 100, BLAST_RADIUS = 10;
    public static final int MAX_FLIGHT = 240;
    public static final float DAMAGE_MIN = 80f, DAMAGE_MAX = 150f, POWER_MIN = 12f, POWER_MAX = 15f;
    /** The ball is synced to players this close. */
    public static final double VIEW_RANGE = 256;

    private static final Map<UUID, Integer> CHARGING = new HashMap<>();
    private static final List<Ball> FLYING = new ArrayList<>();
    private static int nextId = 1;

    private VecPlasma() {
    }

    public static Vec3 chargePos(ServerPlayer player) {
        return player.position().add(0, HEIGHT, 0);
    }

    private static void sync(ServerLevel level, int id, Vec3 pos, int state) {
        ClientboundPlasmaPayload msg = new ClientboundPlasmaPayload(id, pos.x, pos.y, pos.z, state);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(pos) < VIEW_RANGE * VIEW_RANGE) {
                PacketDistributor.sendToPlayer(viewer, msg);
            }
        }
    }

    /** One tick of charging: the ball sits {@link #HEIGHT} above the caster. */
    public static void chargeTick(ServerPlayer player) {
        int id = CHARGING.computeIfAbsent(player.getUUID(), u -> nextId++);
        sync(player.serverLevel(), id, chargePos(player), ClientboundPlasmaPayload.CHARGING);
    }

    /** Charge abandoned (released early, out of CP, link lost): the ball fades out. */
    public static void cancel(ServerPlayer player) {
        Integer id = CHARGING.remove(player.getUUID());
        if (id != null) {
            sync(player.serverLevel(), id, chargePos(player), ClientboundPlasmaPayload.GONE);
        }
    }

    /** Release: the ball heads for where the caster looks. */
    public static void fire(ServerPlayer player, float exp) {
        Integer id = CHARGING.remove(player.getUUID());
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        HitResult hit = org.academycraft.academycraft.ability.RaytraceHelper.trace(player, AIM_RANGE);
        Vec3 dest = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(AIM_RANGE)) : hit.getLocation();
        FLYING.add(new Ball(player, id != null ? id : nextId++, chargePos(player), dest, exp));
    }

    static final class Ball {
        final ServerLevel level;
        final UUID caster;
        final int id;
        final Vec3 dest;
        final float exp;
        Vec3 pos;
        int age;

        Ball(ServerPlayer player, int id, Vec3 from, Vec3 dest, float exp) {
            this.level = player.serverLevel();
            this.caster = player.getUUID();
            this.id = id;
            this.pos = from;
            this.dest = dest;
            this.exp = exp;
        }

        boolean tick() {
            age++;
            Vec3 delta = dest.subtract(pos);
            Vec3 next = delta.length() < SPEED ? dest : pos.add(delta.normalize().scale(SPEED));
            HitResult block = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            boolean blocked = block.getType() != HitResult.Type.MISS;
            pos = blocked ? block.getLocation() : next;
            if (age % 20 == 1) {
                level.playSound(null, pos.x, pos.y, pos.z, ModSounds.VM_PLASMA_CANNON.get(), SoundSource.PLAYERS, 2.0f, 1.0f);
            }
            if (blocked || pos.distanceTo(dest) < 1.5 || age >= MAX_FLIGHT) {
                sync(level, id, pos, ClientboundPlasmaPayload.GONE);
                explode();
                return false;
            }
            sync(level, id, pos, ClientboundPlasmaPayload.FLYING);
            return true;
        }

        private void explode() {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(caster);
            float dmg = DAMAGE_MIN + (DAMAGE_MAX - DAMAGE_MIN) * exp;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(BLAST_RADIUS),
                    e -> e.isAlive() && e.position().distanceTo(pos) <= BLAST_RADIUS && (player == null || VecGround.canHit(player, e)))) {
                e.invulnerableTime = 0;
                e.hurt(player != null ? player.damageSources().playerAttack(player) : level.damageSources().magic(), dmg);
            }
            level.explode(player, pos.x, pos.y, pos.z, POWER_MIN + (POWER_MAX - POWER_MIN) * exp, false, Level.ExplosionInteraction.TNT);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel server) || FLYING.isEmpty()) {
            return;
        }
        // Copy: an explosion can kill a player whose death handling touches this list.
        List<Ball> done = new ArrayList<>();
        for (Ball b : new ArrayList<>(FLYING)) {
            if (b.level == server && !b.tick()) {
                done.add(b);
            }
        }
        FLYING.removeAll(done);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CHARGING.clear();
        FLYING.clear();
    }
}
