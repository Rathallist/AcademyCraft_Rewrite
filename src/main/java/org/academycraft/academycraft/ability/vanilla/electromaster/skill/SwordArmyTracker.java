package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.electromaster.IronSandSources;
import org.academycraft.academycraft.particle.ModParticles;
import org.academycraft.academycraft.entity.IronSandBladeEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side per-player driver for {@link IronSandSwordArmySkill} -- a toggle that keeps running
 * independently of the ability key, same plain-static-map, transient, dropped-on-logout shape as
 * {@link TempestActiveTracker} (deliberately NOT a persisted attachment: blades are {@code noSave},
 * so a persisted "on" flag would come back after relog with no blades).
 * <p>
 * Each tick while active: drains CP/overload (shuts off on starvation or overload, same convention as
 * Tempest/wall-walking), drops dead/displaced blades, re-forges missing ones from
 * {@link IronSandSources} every {@link #REFORGE_INTERVAL_TICKS}, and runs each blade's tiny state
 * machine -- ORBIT (circle the caster at {@link #ORBIT_RADIUS}) until a hostile is in range, ATTACK
 * (fly at it, hit once on contact), then back to ORBIT. A blade shatters after {@link #HITS_PER_BLADE}
 * hits and gets re-forged later if sand is available.
 * <p>
 * Every number here is new content and tunable.
 */
public final class SwordArmyTracker {

    static final int BLADES_MIN_EXP = 3, BLADES_MAX_EXP = 10;
    static final int UNITS_PER_BLADE = 2;

    private static final double ORBIT_HEIGHT = 1.1;
    // Each blade hovers on its own randomized path (user feedback: less uniform than one ring).
    private static final double ORBIT_RADIUS_MIN = 1.2, ORBIT_RADIUS_MAX = 2.6;
    private static final double ORBIT_HEIGHT_MIN = 0.3, ORBIT_HEIGHT_MAX = 2.4;
    private static final double ORBIT_DEGREES_MIN = 2, ORBIT_DEGREES_MAX = 7;
    private static final double BOB_MIN = 0.1, BOB_MAX = 0.4;

    // Projectile blocking: a hostile projectile within BLOCK_WATCH_RADIUS of the caster and heading at
    // them is intercepted by the nearest free blade within BLOCK_REACH of it (the blade snaps onto it).
    private static final double BLOCK_WATCH_RADIUS = 6;
    private static final double BLOCK_REACH = 3.5;
    private static final double ORBIT_SPEED = 0.7;
    private static final double ATTACK_SPEED = 0.9;
    private static final double HIT_DISTANCE = 1.0;
    private static final double TARGET_RANGE = 8;
    private static final int HITS_PER_BLADE = 3;
    private static final int RECOVER_TICKS = 12;
    private static final int REFORGE_INTERVAL_TICKS = 20;
    private static final float DAMAGE_MIN_EXP = 6f, DAMAGE_MAX_EXP = 10f;

    private static final float PER_TICK_OVERLOAD_MIN_EXP = 1.2f, PER_TICK_OVERLOAD_MAX_EXP = 0.8f;
    private static final float PER_TICK_CP_MIN_EXP = 8f, PER_TICK_CP_MAX_EXP = 5f;

    private static final float COOLDOWN_MIN_EXP = 200f, COOLDOWN_MAX_EXP = 100f;
    private static final float EXP_PER_HIT = 0.002f;

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Blade {
        final IronSandBladeEntity entity;
        LivingEntity target;
        int hits;
        /** Ticks left back in orbit after a landed hit before this blade may pick a new target. */
        int recoverTicks;
        /** Moved this tick by a projectile block -- skip the normal orbit/attack movement. */
        boolean busy;
        // Personal hover path.
        final double radius, height, degreesPerTick, phase, bobAmplitude, bobSpeed;

        Blade(IronSandBladeEntity entity, net.minecraft.util.RandomSource random) {
            this.entity = entity;
            this.radius = Mth.nextDouble(random, ORBIT_RADIUS_MIN, ORBIT_RADIUS_MAX);
            this.height = Mth.nextDouble(random, ORBIT_HEIGHT_MIN, ORBIT_HEIGHT_MAX);
            this.degreesPerTick = Mth.nextDouble(random, ORBIT_DEGREES_MIN, ORBIT_DEGREES_MAX) * (random.nextBoolean() ? 1 : -1);
            this.phase = random.nextDouble() * 360;
            this.bobAmplitude = Mth.nextDouble(random, BOB_MIN, BOB_MAX);
            this.bobSpeed = Mth.nextDouble(random, 0.05, 0.15);
        }

        Vec3 hoverSlot(ServerPlayer player, int ticks) {
            double angle = Math.toRadians(phase + ticks * degreesPerTick);
            double y = height + Math.sin(ticks * bobSpeed + phase) * bobAmplitude;
            return player.position().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
        }
    }

    private static final class Session {
        final IronSandSwordArmySkill skill;
        final List<Blade> blades = new ArrayList<>();
        int ticks;

        Session(IronSandSwordArmySkill skill) {
            this.skill = skill;
        }
    }

    private SwordArmyTracker() {
    }

    static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    /** Blade cap for the current mastery -- re-read every tick, so blades are added as exp grows. */
    static int maxBlades(float exp) {
        return Mth.floor(Mth.lerp(exp, BLADES_MIN_EXP, BLADES_MAX_EXP + 0.999f));
    }

    /** Starts a session with {@code initialBlades} blades already paid for (sand drawn by the caller). */
    static void start(ServerPlayer player, IronSandSwordArmySkill skill, int initialBlades) {
        Session session = new Session(skill);
        for (int i = 0; i < initialBlades; i++) {
            session.blades.add(new Blade(IronSandBladeEntity.spawn(player.level(), player.position().add(0, ORBIT_HEIGHT, 0)), player.getRandom()));
        }
        ACTIVE.put(player.getUUID(), session);
    }

    /** Ends the session: shatters every blade, grants cooldown. Safe to call when not active. */
    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        for (Blade blade : session.blades) {
            shatterEffect(level, blade.entity.position());
            blade.entity.discard();
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ResourceLocation id = session.skill.getId();
        float exp = data.getSkillExp(id);
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.sword_army_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!player.isAlive()) {
            stop(player);
            return;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(session.skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, PER_TICK_OVERLOAD_MIN_EXP, PER_TICK_OVERLOAD_MAX_EXP),
                Mth.lerp(exp, PER_TICK_CP_MIN_EXP, PER_TICK_CP_MAX_EXP)) || cpData.isOverloaded()) {
            stop(player);
            return;
        }
        session.ticks++;
        ServerLevel level = player.serverLevel();

        session.blades.removeIf(b -> b.entity.isRemoved() || b.entity.level() != level);

        if (session.ticks % REFORGE_INTERVAL_TICKS == 0 && session.blades.size() < maxBlades(exp)
                && IronSandSources.draw(player, UNITS_PER_BLADE)) {
            session.blades.add(new Blade(IronSandBladeEntity.spawn(level, player.position().add(0, ORBIT_HEIGHT, 0)), player.getRandom()));
        }

        boolean expChanged = blockProjectiles(player, level, session, data);

        float damage = Mth.lerp(exp, DAMAGE_MIN_EXP, DAMAGE_MAX_EXP);
        int count = session.blades.size();
        for (int i = 0; i < count; i++) {
            Blade blade = session.blades.get(i);
            if (blade.busy || blade.entity.isRemoved()) {
                blade.busy = false;
                continue;
            }
            if (blade.target != null && (!blade.target.isAlive() || blade.target.distanceToSqr(player) > TARGET_RANGE * TARGET_RANGE * 2.25)) {
                blade.target = null;
            }
            if (blade.recoverTicks > 0) {
                blade.recoverTicks--;
            } else if (blade.target == null) {
                blade.target = pickTarget(player, session, blade);
            }
            if (blade.target != null) {
                Vec3 aim = blade.target.position().add(0, blade.target.getBbHeight() * 0.5, 0);
                double remaining = blade.entity.moveTowards(aim, ATTACK_SPEED);
                // Only a hit that actually lands (hurt() == true -- not swallowed by the victim's
                // post-hit invulnerability window) counts toward exp and blade wear. A swallowed one
                // keeps the target and simply retries next tick.
                if (remaining <= HIT_DISTANCE
                        && blade.target.hurt(org.academycraft.academycraft.ability.ModDamageTypes.magnetic(blade.entity, player), damage)) {
                    level.playSound(null, aim.x, aim.y, aim.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.6f, 1.3f);
                    data.addSkillExp(session.skill, EXP_PER_HIT);
                    expChanged = true;
                    blade.target = null;
                    blade.recoverTicks = RECOVER_TICKS;
                    if (++blade.hits >= HITS_PER_BLADE) {
                        shatterEffect(level, blade.entity.position());
                        blade.entity.discard();
                    }
                }
            } else {
                blade.entity.moveTowards(blade.hoverSlot(player, session.ticks), ORBIT_SPEED);
            }
        }
        if (expChanged) {
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    /**
     * Intercepts projectiles flying at the caster (arrows, fireballs, tridents...): the nearest blade
     * within {@link #BLOCK_REACH} snaps onto it and destroys it. Counts as one hit of blade wear and
     * grants hit exp. Returns whether exp changed.
     */
    private static boolean blockProjectiles(ServerPlayer player, ServerLevel level, Session session, AbilityData data) {
        if (session.blades.isEmpty()) {
            return false;
        }
        Vec3 center = player.position().add(0, player.getBbHeight() * 0.5, 0);
        List<Projectile> incoming = level.getEntitiesOfClass(Projectile.class,
                player.getBoundingBox().inflate(BLOCK_WATCH_RADIUS),
                p -> p.isAlive() && p.getOwner() != player && isHeadingAt(p, center));
        boolean expChanged = false;
        for (Projectile projectile : incoming) {
            Blade best = null;
            double bestDist = BLOCK_REACH * BLOCK_REACH;
            for (Blade blade : session.blades) {
                if (blade.busy || blade.entity.isRemoved()) {
                    continue;
                }
                double d = blade.entity.distanceToSqr(projectile);
                if (d <= bestDist) {
                    bestDist = d;
                    best = blade;
                }
            }
            if (best == null) {
                continue;
            }
            Vec3 at = projectile.position();
            best.entity.moveTowards(at, BLOCK_REACH);
            best.busy = true;
            best.target = null;
            best.recoverTicks = RECOVER_TICKS;
            projectile.discard();
            level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.4f);
            shatterEffect(level, at);
            data.addSkillExp(session.skill, EXP_PER_HIT);
            expChanged = true;
            if (++best.hits >= HITS_PER_BLADE) {
                best.entity.discard();
            }
        }
        return expChanged;
    }

    private static boolean isHeadingAt(Projectile projectile, Vec3 center) {
        Vec3 velocity = projectile.getDeltaMovement();
        if (velocity.lengthSqr() < 0.01) {
            return false; // Stuck arrows, resting tridents, etc.
        }
        return velocity.dot(center.subtract(projectile.position())) > 0;
    }

    /** Nearest hostile not already claimed by another blade; falls back to the nearest claimed one
     *  (so a lone mob still draws several blades), but never to one currently inside its post-hit
     *  invulnerability window ({@code invulnerableTime > 10}), where a blade would only waste trips. */
    private static LivingEntity pickTarget(ServerPlayer player, Session session, Blade self) {
        List<LivingEntity> candidates = IronSandManipulationSkill.findTargets(player, Integer.MAX_VALUE);
        LivingEntity fallback = null;
        for (LivingEntity candidate : candidates) {
            if (candidate.distanceToSqr(player) > TARGET_RANGE * TARGET_RANGE) {
                continue;
            }
            if (fallback == null && candidate.invulnerableTime <= 10) {
                fallback = candidate;
            }
            boolean claimed = false;
            for (Blade other : session.blades) {
                if (other != self && other.target == candidate) {
                    claimed = true;
                    break;
                }
            }
            if (!claimed) {
                return candidate;
            }
        }
        return fallback;
    }

    private static void shatterEffect(ServerLevel level, Vec3 pos) {
        level.sendParticles(ModParticles.IRON_SAND.get(), pos.x, pos.y + 0.2, pos.z, 16, 0.3, 0.3, 0.3, 0.04);
    }

    public static void onLogout(UUID playerId) {
        Session session = ACTIVE.remove(playerId);
        if (session != null) {
            session.blades.forEach(b -> b.entity.discard());
        }
    }
}
