package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ChannelTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdShieldEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L2 -- Light Shield (user design: defence; "disintegrates objects (projectiles) and blocks shockwaves
 * (shock damage)"; port of the original's {@code LightShield}). HOLD to keep a spinning disc of electrons in front of
 * you ({@link MdShieldEntity}). Everything below only works on what comes from the FRONT (the original's +-60 deg).
 * <ul>
 *   <li>PROJECTILES flying at you from the front within {@link #DISINTEGRATE_RANGE} blocks are disintegrated (removed,
 *   green burst) -- on approach (per-tick scan) and, as a guarantee for very fast rounds, at impact
 *   (ProjectileImpactEvent). {@link #disintegrateCp} CP + {@link #DISINTEGRATE_OL} overload each.</li>
 *   <li>SHOCKWAVES -- explosions and sonic booms -- from the front half are blocked completely (any explosion damage
 *   whose source is in front, or has no position).</li>
 *   <li>Other hits from a creature in front are reduced by {@link #absorbDamage} (15 -> 50, original), at most once per
 *   {@link #ABSORB_INTERVAL} ticks (original).</li>
 *   <li>Creatures pushing into the shield (within 3 blocks in front) take {@link #touchDamage} electron damage (2 -> 6).</li>
 * </ul>
 * Original costs / timings: 110 -> 60 overload to raise it; 9 -> 4 CP every tick; absorbing / touching 50 -> 30 CP +
 * 5 -> 3 overload; lasts at most 120 -> 180 ticks; on release Slowness II for 5 s and a cooldown of 2x -> 1x the time it
 * was held.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class LightShieldSkill extends Skill {

    public static final int ABSORB_INTERVAL = 18;
    public static final double FRONT_HALF_ANGLE = 60, SHOCK_HALF_ANGLE = 90;
    public static final double DISINTEGRATE_RANGE = 4.5, TOUCH_RANGE = 3;
    public static final float DISINTEGRATE_OL = 2f;

    private static final class State {
        final MdShieldEntity shield;
        final float exp;
        int ticks;
        int lastAbsorb = -1000;

        State(MdShieldEntity shield, float exp) {
            this.shield = shield;
            this.exp = exp;
        }
    }

    private static final Map<UUID, State> ACTIVE = new ConcurrentHashMap<>();

    public LightShieldSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float absorbDamage(float exp) {
        return Mth.lerp(exp, 15f, 50f);
    }

    private static float touchDamage(float exp) {
        return Mth.lerp(exp, 2f, 6f);
    }

    private static float actionCp(float exp) {
        return Mth.lerp(exp, 50f, 30f);
    }

    private static float actionOl(float exp) {
        return Mth.lerp(exp, 5f, 3f);
    }

    private static float disintegrateCp(float exp) {
        return Mth.lerp(exp, 20f, 10f);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Meltdowner.ready(player, getId())) {
            return false;
        }
        float exp = data.getSkillExp(getId());
        if (!Meltdowner.consume(player, Mth.lerp(exp, 110f, 60f), 0f)) {
            return false;
        }
        stop(player);
        ACTIVE.put(player.getUUID(), new State(MdShieldEntity.spawn(player), exp));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SHIELD_STARTUP.get(),
                SoundSource.PLAYERS, 0.5f, 1.0f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        State st = ACTIVE.get(player.getUUID());
        if (st == null || !(player.level() instanceof ServerLevel server)) {
            return false;
        }
        st.ticks = elapsedTicks;
        if (elapsedTicks > Mth.lerp(st.exp, 120f, 180f) || !Meltdowner.consume(player, 0f, Mth.lerp(st.exp, 9f, 4f))) {
            return false;
        }
        Vec3 look = player.getLookAngle();
        Vec3 centre = MdShieldEntity.centre(player.position(), look);
        // Creatures pressing into the shield.
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(TOUCH_RANGE),
                e -> e != player && e.isAlive() && !e.isSpectator() && inFront(player, e.position().add(0, e.getBbHeight() / 2, 0), FRONT_HALF_ANGLE))) {
            if (e.hurtTime <= 0 && e.distanceTo(player) <= TOUCH_RANGE && Meltdowner.consume(player, actionOl(st.exp), actionCp(st.exp))) {
                Meltdowner.attack(player, e, touchDamage(st.exp));
                data.addSkillExp(this, 0.001f);
            }
        }
        // Projectiles flying in from the front.
        for (Projectile p : server.getEntitiesOfClass(Projectile.class, new AABB(centre, centre).inflate(DISINTEGRATE_RANGE),
                p -> p.isAlive() && p.getOwner() != player)) {
            Vec3 toPlayer = player.getEyePosition().subtract(p.position());
            boolean incoming = p.getDeltaMovement().lengthSqr() > 1.0E-4 && p.getDeltaMovement().dot(toPlayer) > 0;
            if (incoming && inFront(player, p.position(), FRONT_HALF_ANGLE) && disintegrate(player, st, p)) {
                data.addSkillExp(this, 0.002f);
            }
        }
        if (elapsedTicks % 3 == 0) {
            Meltdowner.motes(server, centre, 1, 0.5, 0.02);
        }
        if (elapsedTicks % 20 == 0) {
            player.syncData(ModAttachments.ABILITY_DATA);
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        State st = ACTIVE.remove(player.getUUID());
        if (st == null) {
            return;
        }
        st.shield.discard();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.max(20, Math.round(Mth.lerp(st.exp, 2f * elapsedTicks, elapsedTicks))));
    }

    /** Active shield of this player, or null (also drops stale state if the channel is gone). */
    private static State active(ServerPlayer player) {
        State st = ACTIVE.get(player.getUUID());
        if (st != null && !ChannelTracker.isChanneling(player.getUUID())) {
            stop(player);
            return null;
        }
        return st;
    }

    private static void stop(ServerPlayer player) {
        State old = ACTIVE.remove(player.getUUID());
        if (old != null) {
            old.shield.discard();
        }
    }

    /** {@code point} lies within {@code halfAngle} degrees of where the player looks (horizontal plane, like the original). */
    private static boolean inFront(ServerPlayer player, Vec3 point, double halfAngle) {
        double dx = point.x - player.getX(), dz = point.z - player.getZ();
        if (dx * dx + dz * dz < 1.0E-4) {
            return true;
        }
        double yaw = -Math.toDegrees(Math.atan2(dx, dz));
        return Math.abs(Mth.wrapDegrees(yaw - player.getYRot())) <= halfAngle;
    }

    private static boolean disintegrate(ServerPlayer player, State st, Entity thing) {
        if (!Meltdowner.consume(player, DISINTEGRATE_OL, disintegrateCp(st.exp))) {
            return false;
        }
        if (player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, thing.position(), 10, 0.15, 0.06);
            server.playSound(null, thing.getX(), thing.getY(), thing.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.8f);
        }
        thing.discard();
        return true;
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) {
            return;
        }
        State st = active(player);
        if (st == null) {
            return;
        }
        DamageSource src = event.getSource();
        // Shockwaves: blocked outright from the front half (or when they have no position at all).
        if (src.is(DamageTypeTags.IS_EXPLOSION) || src.is(DamageTypes.SONIC_BOOM)) {
            Vec3 from = src.getSourcePosition();
            if ((from == null || inFront(player, from, SHOCK_HALF_ANGLE)) && Meltdowner.consume(player, actionOl(st.exp), actionCp(st.exp))) {
                event.setCanceled(true);
                if (player.level() instanceof ServerLevel server) {
                    Meltdowner.motes(server, st.shield.position(), 16, 0.6, 0.08);
                }
                bumpExp(player);
            }
            return;
        }
        Entity direct = src.getDirectEntity();
        if (direct == null || direct == player || !inFront(player, direct.position(), FRONT_HALF_ANGLE)) {
            return;
        }
        if (direct instanceof Projectile p && p.isAlive()) {
            if (disintegrate(player, st, p)) {
                event.setCanceled(true);
                bumpExp(player);
            }
            return;
        }
        if (st.ticks - st.lastAbsorb <= ABSORB_INTERVAL) {
            return;
        }
        st.lastAbsorb = st.ticks;
        if (Meltdowner.consume(player, actionOl(st.exp), actionCp(st.exp))) {
            float left = event.getAmount() - absorbDamage(st.exp);
            if (left <= 0) {
                event.setCanceled(true);
            } else {
                event.setAmount(left);
            }
            bumpExp(player);
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile p = event.getProjectile();
        if (p.level().isClientSide || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ServerPlayer player) || p.getOwner() == player) {
            return;
        }
        State st = active(player);
        if (st != null && inFront(player, p.position(), FRONT_HALF_ANGLE) && disintegrate(player, st, p)) {
            event.setCanceled(true);
            bumpExp(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            stop(player);
        }
    }

    private static void bumpExp(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        Skill self = org.academycraft.academycraft.ability.CategoryManager.INSTANCE.findSkill(Meltdowner.LIGHT_SHIELD);
        if (self != null) {
            data.addSkillExp(self, 0.001f);
        }
    }
}
