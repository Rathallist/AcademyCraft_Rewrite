package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Vector Manipulation L5 -- Kinetic Energy Manipulation (Earth) runtime (user design: "gather the kinetic power of the
 * Earth's rotation; the next attack is absurdly powerful, mass-destruction damage behind the target in a large cone").
 * Once gathered (skill.KineticEarthSkill) the caster stays CHARGED for {@link #CHARGED_TICKS}; the next melee hit adds
 * {@link #PUNCH_DAMAGE} (+ exp) to the blow and releases a {@link Blast}: a shock front running {@link #BLAST_SPEED}
 * blocks / tick from the target AWAY from the caster in a {@link #HALF_ANGLE} degree cone, {@link #RANGE} (+ exp) long,
 * blowing the ground apart (explosions that never hurt the caster) and hurling everything in it. Losing the
 * supercomputer link while charged dissipates the charge. ALL tuning here.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecKinetic {

    public static final int CHARGED_TICKS = 300;
    public static final float PUNCH_DAMAGE = 60f, PUNCH_DAMAGE_EXP = 60f, CONE_DAMAGE = 40f, CONE_DAMAGE_EXP = 40f;
    public static final double RANGE = 24, RANGE_EXP = 16, HALF_ANGLE = 25, BLAST_SPEED = 2, STEP = 3;
    public static final float POWER = 4f, POWER_EXP = 1.5f;
    /** Cooldown once spent (or dissipated). */
    public static final float COOLDOWN_MIN = 600f, COOLDOWN_MAX = 1200f;

    private record Charge(long until, float exp) {
    }

    private static final Map<UUID, Charge> CHARGED = new HashMap<>();
    private static final List<Blast> BLASTS = new ArrayList<>();

    private VecKinetic() {
    }

    private static final net.minecraft.resources.ResourceLocation ROOT_SPEED = VecManip.skillId("kinetic_root_speed"),
            ROOT_JUMP = VecManip.skillId("kinetic_root_jump");

    /**
     * Rooted in place while gathering (user 2026-11-17): own transient modifiers -- speed x0, jump 0 -- so nothing
     * else's modifiers are touched; removed when the gather ends (or on logout / from the safety check in {@link #tick}).
     */
    public static void root(ServerPlayer player, boolean on) {
        var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        var jump = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
        if (on) {
            if (speed != null && speed.getModifier(ROOT_SPEED) == null) {
                speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ROOT_SPEED, -1.0,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            if (jump != null && jump.getModifier(ROOT_JUMP) == null) {
                jump.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ROOT_JUMP, -1.0,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            player.setSprinting(false);
            var v = player.getDeltaMovement();
            if (v.x != 0 || v.z != 0) {
                player.setDeltaMovement(0, Math.min(v.y, 0), 0);
                player.hurtMarked = true;
            }
        } else {
            if (speed != null) {
                speed.removeModifier(ROOT_SPEED);
            }
            if (jump != null) {
                jump.removeModifier(ROOT_JUMP);
            }
        }
    }

    public static boolean isCharged(ServerPlayer player) {
        return CHARGED.containsKey(player.getUUID());
    }

    public static void charge(ServerPlayer player, float exp) {
        CHARGED.put(player.getUUID(), new Charge(player.level().getGameTime() + CHARGED_TICKS, exp));
        player.displayClientMessage(Component.translatable("vecmanip.academycraft.kinetic_charged").withStyle(ChatFormatting.GOLD), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 0.5f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.6f, 0.6f);
    }

    /** Gathering visuals: dust and ground debris spiralling in from all around. */
    public static void gatherTick(ServerPlayer player, float progress, int tick) {
        ServerLevel level = player.serverLevel();
        var below = level.getBlockState(player.blockPosition().below());
        for (int i = 0; i < 5; i++) {
            double a = tick * 0.35 + i * Math.PI * 2 / 5;
            double r = 6 * (1 - ((tick * 0.08 + i * 0.2) % 1));
            double x = player.getX() + Math.cos(a) * r, z = player.getZ() + Math.sin(a) * r;
            double y = player.getY() + 0.2 + (6 - r) * 0.18;
            level.sendParticles(ParticleTypes.CLOUD, x, y, z, 1, 0, 0, 0, 0);
            if (!below.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), x, y, z, 1, 0, 0, 0, 0);
            }
        }
        if (tick % 10 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.DEEPSLATE_STEP, SoundSource.PLAYERS, 0.8f, 0.4f + progress);
        }
    }

    /** Per-player tick: aura while charged, expiry, link loss. */
    public static void tick(ServerPlayer player) {
        if (player.tickCount % 20 == 0 && !org.academycraft.academycraft.ability.ChannelTracker.isChanneling(player.getUUID())) {
            root(player, false); // safety: never leave a player rooted after the gather
        }
        Charge c = CHARGED.get(player.getUUID());
        if (c == null) {
            return;
        }
        if (player.level().getGameTime() > c.until || !VecLink.isLinked(player)) {
            CHARGED.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.kinetic_lost").withStyle(ChatFormatting.GRAY), true);
            KineticCooldown.set(player, c.exp);
            return;
        }
        if (player.tickCount % 2 == 0) {
            Vec3 hand = player.position().add(0, 1.0, 0).add(player.getLookAngle().scale(0.4));
            player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 2, 0.25, 0.25, 0.25, 0.02);
            player.serverLevel().sendParticles(ParticleTypes.CRIT, hand.x, hand.y, hand.z, 1, 0.3, 0.3, 0.3, 0.05);
        }
        if (player.tickCount % 30 == 0) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f, 0.6f);
        }
    }

    /** The next melee blow spends the charge. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getSource().getDirectEntity() != player
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK)) {
            return;
        }
        Charge c = CHARGED.remove(player.getUUID());
        if (c == null) {
            return;
        }
        LivingEntity target = event.getEntity();
        event.setAmount(event.getAmount() + PUNCH_DAMAGE + PUNCH_DAMAGE_EXP * c.exp);
        Vec3 dir = target.position().subtract(player.position());
        dir = new Vec3(dir.x, 0, dir.z);
        dir = dir.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : dir.normalize();
        target.setDeltaMovement(dir.x * 3.5, 0.9, dir.z * 3.5);
        target.hurtMarked = true;
        BLASTS.add(new Blast(player, target, dir, c.exp));
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.FLASH, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.SONIC_BOOM, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
        // First strike: anime impact frame for everyone nearby + the aberration sting (user 2026-11-17).
        org.academycraft.academycraft.network.ClientboundImpactFramePayload frame =
                new org.academycraft.academycraft.network.ClientboundImpactFramePayload(target.getX(), target.getY(0.5), target.getZ());
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(target) < 64 * 64) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(viewer, frame);
            }
        }
        level.playSound(null, target.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_KINETIC_IMPACT.get(),
                SoundSource.PLAYERS, 3.0f, 1.0f);
        level.playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.0f, 0.6f);
        level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.0f, 0.5f);
        KineticCooldown.set(player, c.exp);
        KineticCooldown.exp(player);
    }

    /** The cone of destruction behind the target. */
    static final class Blast {
        final ServerLevel level;
        final UUID caster, target;
        final Vec3 origin, dir, side;
        final double range, tanHalf;
        final float exp;
        final Set<UUID> hit = new HashSet<>();
        double reached;
        double nextStep = 3;

        Blast(ServerPlayer player, LivingEntity target, Vec3 dir, float exp) {
            this.level = player.serverLevel();
            this.caster = player.getUUID();
            this.target = target.getUUID();
            this.origin = target.position();
            this.dir = dir;
            this.side = new Vec3(-dir.z, 0, dir.x);
            this.range = RANGE + RANGE_EXP * exp;
            this.tanHalf = Math.tan(Math.toRadians(HALF_ANGLE));
            this.exp = exp;
        }

        boolean tick() {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(caster);
            double from = reached;
            reached = Math.min(range, reached + BLAST_SPEED);
            // Ground blown apart in steps; the explosions never touch the caster.
            while (nextStep <= reached) {
                double hw = nextStep * tanHalf;
                int n = 1 + (int) (hw / 5);
                for (int i = 0; i < n; i++) {
                    double s = n == 1 ? 0 : -hw + 2 * hw * i / (n - 1);
                    Vec3 p = origin.add(dir.scale(nextStep)).add(side.scale(s));
                    BlockPos top = VecGround.surface(level, (int) Math.floor(p.x), (int) Math.floor(p.z), (int) Math.floor(origin.y), 4, 6);
                    double y = top == null ? p.y : top.getY() + 1;
                    level.explode(player, player == null ? null : player.damageSources().explosion(player, player),
                            new SparingCalculator(caster), p.x, y, p.z, POWER + POWER_EXP * exp, false, Level.ExplosionInteraction.TNT);
                }
                nextStep += STEP;
            }
            if (player != null) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(reached + 2, 6, reached + 2),
                        e -> !hit.contains(e.getUUID()) && !e.getUUID().equals(target) && VecGround.canHit(player, e))) {
                    Vec3 rel = e.position().subtract(origin);
                    double along = rel.dot(dir);
                    if (along < -1 || along > reached || Math.abs(rel.dot(side)) > Math.max(1.5, along * tanHalf + 1.5)
                            || Math.abs(rel.y) > 6) {
                        continue;
                    }
                    hit.add(e.getUUID());
                    e.invulnerableTime = 0;
                    e.hurt(player.damageSources().playerAttack(player), CONE_DAMAGE + CONE_DAMAGE_EXP * exp);
                    e.setDeltaMovement(dir.x * 2.5, 0.8, dir.z * 2.5);
                    e.hurtMarked = true;
                }
            }
            Vec3 front = origin.add(dir.scale(reached));
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, front.x, front.y + 1, front.z, 1, reached * tanHalf * 0.5, 0.5, reached * tanHalf * 0.5, 0);
            return reached < range;
        }
    }

    /** Explosion rules for the blast: everything but the caster. */
    static final class SparingCalculator extends ExplosionDamageCalculator {
        final UUID caster;

        SparingCalculator(UUID caster) {
            this.caster = caster;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return !entity.getUUID().equals(caster) && super.shouldDamageEntity(explosion, entity);
        }
    }

    /** Cooldown + exp live with the skill object (looked up by id). */
    static final class KineticCooldown {
        @Nullable
        static org.academycraft.academycraft.ability.Skill skill(ServerPlayer player) {
            var ability = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            var category = ability.hasCategory()
                    ? org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory()) : null;
            return category == null ? null
                    : category.getSkills().stream().filter(s -> s.getId().equals(VecManip.KINETIC)).findFirst().orElse(null);
        }

        static void set(ServerPlayer player, float exp) {
            int cooldown = Math.round(COOLDOWN_MAX + (COOLDOWN_MIN - COOLDOWN_MAX) * exp);
            org.academycraft.academycraft.ability.CooldownTracker.setCooldown(player.getUUID(), VecManip.KINETIC, player.level().getGameTime(), cooldown);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    org.academycraft.academycraft.network.ClientboundSkillCooldownPayload.scaled(player.getUUID(), VecManip.KINETIC, cooldown));
        }

        static void exp(ServerPlayer player) {
            var s = skill(player);
            if (s != null) {
                player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA).addSkillExp(s, 0.01f);
                player.syncData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel server) || BLASTS.isEmpty()) {
            return;
        }
        List<Blast> done = new ArrayList<>();
        for (Blast b : new ArrayList<>(BLASTS)) {
            if (b.level == server && !b.tick()) {
                done.add(b);
            }
        }
        BLASTS.removeAll(done);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CHARGED.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer p) {
            root(p, false);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CHARGED.clear();
        BLASTS.clear();
    }
}
