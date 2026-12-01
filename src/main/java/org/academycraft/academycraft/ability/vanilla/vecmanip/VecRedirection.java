package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.entity.VecWaveEntity;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Vector Manipulation L3 -- Redirection (user design 2026-11-15: "like deviation but redirects the attack toward the
 * attacker and/or other enemies"; the original's VecReflection). A toggle like Deviation, checked BEFORE it (with
 * both on, a hit is paid once, by Redirection). ALL tuning here.
 * <ul>
 *   <li>HIT of a fully analysed main kind: cancelled; {@link #reflectFactor} x the damage (0.6 -> 1.2 with exp) is
 *   sent back to the attacker, with the hit's own damage type, credited to you. From {@link #CHAIN_FROM_EXP} exp it
 *   also chains to nearby enemies at {@link #CHAIN_SHARE}. No attacker (fall, lava, a lone explosion): the hit splashes
 *   onto nearby enemies instead, or is simply negated if there are none.</li>
 *   <li>PROJECTILES of a fully analysed kind are turned around and fly back at their shooter (or where you look) at
 *   the same speed, now owned by you: at the moment they would hit you (ProjectileImpactEvent -- reliable, even for
 *   very fast bullets), and already on approach within {@link #projectileRange} (proximity scan).</li>
 *   <li>Kind not fully analysed: nothing happens, the action bar says how far its analysis is (rate-limited).</li>
 *   <li>Visual / sound = the original's: WaveEffect rings (VecWaveEntity) + vecmanip.vec_reflection.</li>
 *   <li>Re-entrancy guard: a hit dealt BY a redirection is never redirected again (thorns, two redirecting players).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecRedirection {

    public static final float HIT_CP = 15f, HIT_CP_PER_DAMAGE = 8f, HIT_OL = 4f, HIT_OL_PER_DAMAGE = 1.5f;
    public static final float PROJECTILE_CP = 20f, PROJECTILE_OL = 3f;
    public static final float UPKEEP_CP = 8f;
    public static final float CHAIN_FROM_EXP = 0.4f, CHAIN_SHARE = 0.5f;
    public static final double CHAIN_RANGE = 8, SPLASH_RANGE = 6, MAX_ATTACKER_RANGE = 32;
    private static final String REDIRECTED_TAG = "academycraft_redirected";
    private static final int NOTICE_COOLDOWN = 40;
    /** The proximity scan leaves projectiles alone while they're this close to their shooter's hitbox. */
    private static final double MUZZLE_CLEARANCE = 1.5;

    /** > 0 while a redirection is dealing its own damage. */
    private static int depth;
    private static final Map<UUID, Long> LAST_NOTICE = new HashMap<>();

    private VecRedirection() {
    }

    public static float reflectFactor(float exp) {
        return Mth.lerp(exp, 0.6f, 1.2f);
    }

    public static double projectileRange(float exp) {
        return 5 + 3 * exp;
    }

    static boolean active(ServerPlayer player) {
        return VecManip.data(player).redirection() && VecManip.learned(player, VecManip.REDIRECTION);
    }

    static float exp(ServerPlayer player) {
        return player.getData(ModAttachments.ABILITY_DATA).getSkillExp(VecManip.REDIRECTION);
    }

    /**
     * Called from VecManipEvents' incoming-damage handler (HIGH). Returns true if the hit was redirected (the caller
     * cancels it); false = not handled (Deviation may still take it).
     */
    static boolean tryRedirect(ServerPlayer player, DamageSource source, float damage, VectorKind kind) {
        if (depth > 0 || kind == null || !active(player)) {
            return false;
        }
        if (!VecManip.data(player).fullyAnalysed(kind)) {
            notAnalysed(player, kind);
            return false;
        }
        if (!VecManip.consume(player, HIT_OL + HIT_OL_PER_DAMAGE * damage, HIT_CP + HIT_CP_PER_DAMAGE * damage)) {
            breakToggle(player);
            return false;
        }
        float exp = exp(player);
        float reflected = damage * reflectFactor(exp);
        DamageSource back = new DamageSource(source.typeHolder(), player, player);
        ServerLevel level = player.serverLevel();
        Entity attacker = source.getEntity();
        Vec3 chest = player.position().add(0, player.getBbHeight() * 0.6, 0);
        depth++;
        try {
            if (attacker instanceof LivingEntity living && attacker != player && attacker.isAlive()
                    && attacker.level() == level && attacker.distanceTo(player) <= MAX_ATTACKER_RANGE && canHarm(player, living)) {
                living.hurt(back, reflected);
                wave(level, player, living.position().add(0, living.getBbHeight() * 0.6, 0).subtract(chest));
                if (exp >= CHAIN_FROM_EXP) {
                    int extra = 1 + Mth.floor((exp - CHAIN_FROM_EXP) * 5);
                    for (LivingEntity e : enemiesNear(player, living.position(), CHAIN_RANGE, extra, living)) {
                        e.hurt(back, reflected * CHAIN_SHARE);
                        VecWaveEntity.spawn(level, e.position().add(0, e.getBbHeight() * 0.6, 0),
                                e.position().subtract(living.position()));
                    }
                }
            } else {
                // No attacker to send it back to: splash the force onto enemies around you.
                int targets = 1 + Mth.floor(2 * exp);
                List<LivingEntity> around = enemiesNear(player, player.position(), SPLASH_RANGE, targets, null);
                for (LivingEntity e : around) {
                    e.hurt(back, reflected * CHAIN_SHARE);
                    wave(level, player, e.position().subtract(player.position()));
                }
                if (around.isEmpty()) {
                    Vec3 src = source.getSourcePosition();
                    wave(level, player, src == null ? player.getLookAngle() : src.subtract(chest));
                }
            }
        } finally {
            depth--;
        }
        gainExp(player, 0.002f + 0.0005f * damage);
        level.playSound(null, player.blockPosition(), ModSounds.VM_VEC_REFLECTION.get(), SoundSource.PLAYERS, 0.5f, 1.0f);
        return true;
    }

    /**
     * A projectile you redirected comes back HARDER: its damage x (1 + {@link #reflectFactor}) = x1.6 -> x2.2 with
     * mastery (user 2026-11-16: a returned stun-gun bolt did ~nothing through Anti-Skill riot gear). HIGHEST so armour
     * perks and the enforcement floor see the boosted amount.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRedirectedHit(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        Entity direct = event.getSource().getDirectEntity();
        if (direct != null && !direct.level().isClientSide && direct.getPersistentData().getBoolean(REDIRECTED_TAG)
                && event.getSource().getEntity() instanceof ServerPlayer owner) {
            event.setAmount(event.getAmount() * (1f + reflectFactor(exp(owner))));
        }
    }

    /** At impact: a projectile about to hit a redirecting player is turned around instead (cancelled impact). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile p = event.getProjectile();
        if (p.level().isClientSide || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ServerPlayer player) || p.getOwner() == player || !active(player)) {
            return;
        }
        VectorKind kind = VectorKind.ofEntity(p);
        if (kind == null) {
            return;
        }
        if (!VecManip.data(player).fullyAnalysed(kind)) {
            notAnalysed(player, kind);
            return;
        }
        if (!VecManip.consume(player, PROJECTILE_OL, PROJECTILE_CP)) {
            breakToggle(player);
            return;
        }
        turnAround(player, p);
        event.setCanceled(true);
    }

    /** Every tick while on: turns incoming projectiles of fully analysed kinds around before they arrive. */
    static void tickProjectiles(ServerPlayer player) {
        if (!active(player)) {
            return;
        }
        VecManipData d = VecManip.data(player);
        double range = projectileRange(exp(player));
        ServerLevel level = player.serverLevel();
        Vec3 centre = player.position().add(0, player.getBbHeight() / 2, 0);
        List<Projectile> incoming = level.getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(range),
                p -> p.isAlive() && p.getOwner() != player && !p.getPersistentData().getBoolean(REDIRECTED_TAG)
                        // Not while still at the muzzle: turned around inside / against its shooter it flew off behind
                        // them. Close-range shots are caught at impact instead.
                        && !(p.getOwner() != null && p.getOwner().getBoundingBox().inflate(MUZZLE_CLEARANCE).contains(p.position())));
        for (Projectile p : incoming) {
            Vec3 v = p.getDeltaMovement();
            if (v.lengthSqr() < 0.04 || v.dot(centre.subtract(p.position())) <= 0) {
                continue; // resting or flying away
            }
            VectorKind kind = VectorKind.ofEntity(p);
            if (kind == null || !d.fullyAnalysed(kind)) {
                continue; // the impact handler gives the "not analysed" notice
            }
            if (!VecManip.consume(player, PROJECTILE_OL, PROJECTILE_CP)) {
                breakToggle(player);
                return;
            }
            turnAround(player, p);
        }
    }

    /** Sends {@code p} back at its shooter (or where the player looks) at its own speed, owned by the player. */
    private static void turnAround(ServerPlayer player, Projectile p) {
        ServerLevel level = player.serverLevel();
        Vec3 v = p.getDeltaMovement();
        Entity shooter = p.getOwner();
        Vec3 target;
        if (shooter instanceof LivingEntity && shooter.isAlive() && shooter.level() == level
                && shooter.distanceTo(player) <= MAX_ATTACKER_RANGE * 1.5) {
            target = shooter.position().add(0, shooter.getBbHeight() * 0.55, 0); // body centre
        } else {
            HitResult look = RaytraceHelper.trace(player, 24);
            target = look.getLocation();
        }
        double speed = Math.max(0.6, v.length());
        // Aim above the target to make up for the drop of arrows / snowballs / pellets over the flight
        // (they used to land at the shooter's feet).
        double gravity = p instanceof org.academycraft.academycraft.weapon.BulletEntity b
                ? (b.kind() == org.academycraft.academycraft.weapon.BulletEntity.Kind.PELLET ? 0.02 : 0) : p.getGravity();
        if (gravity > 0) {
            double flightTicks = target.distanceTo(p.position()) / speed;
            target = target.add(0, 0.5 * gravity * flightTicks * flightTicks, 0);
        }
        Vec3 dir = target.subtract(p.position()).normalize();
        if (shooter instanceof LivingEntity && target.distanceTo(p.position()) < shooter.getBbWidth() / 2 + 1.5) {
            // Point blank: from where it is, the shot would start inside (or skim past) its shooter's hitbox and
            // never register. Restart it just outside the shooter, on your side, heading straight in.
            Vec3 body = shooter.position().add(0, shooter.getBbHeight() * 0.55, 0);
            Vec3 in = body.subtract(player.position().add(0, player.getBbHeight() * 0.55, 0)).normalize();
            p.setPos(body.subtract(in.scale(shooter.getBbWidth() / 2 + 0.45)));
            dir = in;
            speed = Math.max(speed, 1.0);
        }
        p.setDeltaMovement(dir.scale(speed));
        // Short-lived shots (stun gun bolts live 12 ticks, rounds 30-35) would expire on the way back: fresh lifetime.
        p.tickCount = 0;
        p.hasImpulse = true;
        p.hurtMarked = true;
        p.setOwner(player);
        p.getPersistentData().putBoolean(REDIRECTED_TAG, true);
        VecWaveEntity.spawn(level, p.position(), dir);
        level.playSound(null, p.blockPosition(), ModSounds.VM_VEC_REFLECTION.get(), SoundSource.PLAYERS, 0.5f, 1.0f);
        gainExp(player, 0.003f);
    }

    /** Wave rings half a block out from the player's chest, rippling toward {@code dir}. */
    private static void wave(ServerLevel level, ServerPlayer player, Vec3 dir) {
        Vec3 d = dir.lengthSqr() < 1e-6 ? player.getLookAngle() : dir.normalize();
        Vec3 at = player.position().add(0, 0.4 + player.getRandom().nextDouble() * 0.9, 0).add(d.scale(0.5));
        VecWaveEntity.spawn(level, at, d);
    }

    private static void notAnalysed(ServerPlayer player, VectorKind kind) {
        long now = player.level().getGameTime();
        Long last = LAST_NOTICE.get(player.getUUID());
        if (last != null && now - last < NOTICE_COOLDOWN) {
            return;
        }
        LAST_NOTICE.put(player.getUUID(), now);
        player.displayClientMessage(Component.translatable("vecmanip.academycraft.not_analysed", Component.translatable(kind.langKey()),
                String.format(Locale.ROOT, "%d", Math.round(VecManip.data(player).progress(kind) * 100))).withStyle(ChatFormatting.GOLD), true);
    }

    /** Hostile mobs (or mobs targeting the player) near {@code at}, closest first. */
    private static List<LivingEntity> enemiesNear(ServerPlayer player, Vec3 at, double range, int max, Entity exclude) {
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(range),
                        e -> e != player && e != exclude && e.isAlive() && e.distanceToSqr(at) <= range * range
                                && (e instanceof Enemy || e instanceof Mob m && m.getTarget() == player))
                .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(at))).limit(max).toList();
    }

    private static boolean canHarm(ServerPlayer player, LivingEntity target) {
        return !(target instanceof Player other) || player.canHarmPlayer(other);
    }

    private static void breakToggle(ServerPlayer player) {
        VecManip.data(player).setRedirection(false);
        player.syncData(ModAttachments.VECMANIP_DATA);
        player.displayClientMessage(Component.translatable("vecmanip.academycraft.redirection_broke").withStyle(ChatFormatting.RED), true);
    }

    static void gainExp(ServerPlayer player, float amount) {
        AbilityData ability = player.getData(ModAttachments.ABILITY_DATA);
        Skill skill = CategoryManager.INSTANCE.get(ability.getCategory()).getSkills().stream()
                .filter(s -> s.getId().equals(VecManip.REDIRECTION)).findFirst().orElse(null);
        if (skill != null) {
            ability.addSkillExp(skill, amount);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }
}
