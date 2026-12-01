package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.RippleMarkEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L4 -- Rocket Engine (user design: "mobility: high-speed movement using explosions, chance to self-harm that
 * lowers with mastery"; port of the original's {@code JetEngine}).
 * <ul>
 *   <li>HOLD: a green ripple mark (the original's, 51/255/51) shows where you'll land: the block you look at within
 *   ({@link #RANGE} + 6 x exp) x charge, the charge growing 50 % -> 100 % over {@link #FULL_CHARGE} ticks (charging
 *   sound at the start, full-charge cue at the end; user 2026-11-18).</li>
 *   <li>RELEASE (after {@link #MIN_CHARGE} ticks): an electron explosion where you stand blasts you there in
 *   {@link #TIME} ticks (steered every tick, so you arrive). Creatures you ram on the way take 7 -> 20 electron damage
 *   (original). No fall damage from the trip (and {@link #GRACE} ticks after).</li>
 *   <li>SELF-HARM: {@link #selfHarmChance} 35 % -> 3 % with exp that the blast catches you too: 6 -> 2 damage.</li>
 * </ul>
 * Original costs: 170 -> 140 CP, 60 -> 50 overload at release; cooldown 60 -> 30 ticks; exp +0.004.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class RocketEngineSkill extends Skill {

    public static final int MIN_CHARGE = 4, FULL_CHARGE = 20, TIME = 8, GRACE = 20;
    public static final double RANGE = 12;
    public static final int MARK_GREEN = 0x33FF33;

    private static final Map<UUID, RippleMarkEntity> MARKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Dash> DASHES = new ConcurrentHashMap<>();

    private static final class Dash {
        final Vec3 target;
        final float exp;
        final Set<UUID> rammed = new HashSet<>();
        int tick;

        Dash(Vec3 target, float exp) {
            this.target = target;
            this.exp = exp;
        }
    }

    public RocketEngineSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float selfHarmChance(float exp) {
        return Mth.lerp(exp, 0.35f, 0.03f);
    }

    private static double charge(int ticks) {
        return 0.5 + 0.5 * Math.min(1.0, ticks / (double) FULL_CHARGE);
    }

    private static Vec3 destination(ServerPlayer player, float exp, int ticks) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale((RANGE + 6 * exp) * charge(ticks)));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return end.subtract(0, player.getEyeHeight(), 0);
        }
        // Land against the face you looked at, feet just outside it.
        Vec3 p = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.6));
        return hit.getDirection() == net.minecraft.core.Direction.DOWN ? p.subtract(0, player.getBbHeight(), 0) : p;
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Meltdowner.ready(player, getId()) || DASHES.containsKey(player.getUUID())
                || !player.getData(ModAttachments.CP_DATA).canConsume(Mth.lerp(data.getSkillExp(getId()), 170f, 140f))) {
            return false;
        }
        RippleMarkEntity mark = RippleMarkEntity.spawn(player.level(), destination(player, data.getSkillExp(getId()), 0)).withColor(MARK_GREEN);
        player.level().addFreshEntity(mark);
        dropMark(player);
        MARKS.put(player.getUUID(), mark);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SIMPLE_CHARGE.get(),
                SoundSource.PLAYERS, 0.6f, 0.9f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        RippleMarkEntity mark = MARKS.get(player.getUUID());
        if (mark != null) {
            mark.refresh(destination(player, data.getSkillExp(getId()), elapsedTicks));
        }
        if (elapsedTicks == FULL_CHARGE) {
            Meltdowner.fullChargeCue(player);
        }
        return elapsedTicks < 200;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        dropMark(player);
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        if (elapsedTicks < MIN_CHARGE || !Meltdowner.consume(player, Mth.lerp(exp, 60f, 50f), Mth.lerp(exp, 170f, 140f))) {
            return;
        }
        Vec3 target = destination(player, exp, elapsedTicks);
        player.stopRiding();
        DASHES.put(player.getUUID(), new Dash(target, exp));

        // The blast that throws you.
        Vec3 at = player.position();
        server.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 2, 0.3, 0.2, 0.3, 0);
        Meltdowner.motes(server, at.add(0, 1, 0), 24, 0.5, 0.12);
        server.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.5f);
        server.playSound(null, at.x, at.y, at.z, ModSounds.MD_BALLSHOOT.get(), SoundSource.PLAYERS, 0.8f, 0.8f);
        if (player.getRandom().nextFloat() < selfHarmChance(exp)) {
            player.hurt(player.damageSources().explosion(player, player), Mth.lerp(exp, 6f, 2f));
            player.displayClientMessage(Component.translatable("md.academycraft.rocket_backfire").withStyle(ChatFormatting.RED), true);
        }

        data.addSkillExp(this, 0.004f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 60f, 30f)));
    }

    private static void dropMark(ServerPlayer player) {
        RippleMarkEntity old = MARKS.remove(player.getUUID());
        if (old != null) {
            old.discard();
        }
    }

    // ---------------------------------------------------------------- the dash

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Dash dash = DASHES.get(player.getUUID());
        if (dash == null) {
            return;
        }
        dash.tick++;
        player.fallDistance = 0;
        if (dash.tick > TIME) {
            if (dash.tick == TIME + 1) {
                player.setDeltaMovement(player.getDeltaMovement().scale(0.2));
                player.hurtMarked = true;
            }
            if (dash.tick > TIME + GRACE || player.onGround()) {
                DASHES.remove(player.getUUID());
            }
            return;
        }
        int remaining = TIME - dash.tick + 1;
        Vec3 vel = dash.target.subtract(player.position()).scale(1.0 / remaining);
        player.setDeltaMovement(vel);
        player.hurtMarked = true;
        if (player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, player.position().add(0, 1, 0), 6, 0.3, 0.02);
            server.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.4, player.getZ(), 2, 0.15, 0.15, 0.15, 0.01);
            float damage = Mth.lerp(dash.exp, 7f, 20f);
            for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(vel).inflate(0.4),
                    e -> e != player && e.isAlive() && !e.isSpectator() && Meltdowner.NOT_EFFECT.test(e))) {
                if (dash.rammed.add(e.getUUID())) {
                    Meltdowner.attack(player, e, damage);
                    e.knockback(0.6, -vel.x, -vel.z);
                }
            }
        }
    }

    /** No fall damage while (and shortly after) rocketing. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && DASHES.containsKey(player.getUUID())
                && event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DASHES.remove(player.getUUID());
            dropMark(player);
        }
    }
}
