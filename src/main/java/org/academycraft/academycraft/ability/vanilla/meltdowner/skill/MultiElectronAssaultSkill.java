package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdBallEntity;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L3 -- Multi Electron Assault (user design: "like the particle-wave cannon but can channel up to 5 beams
 * at once"; user answers 2026-11-18: FIVE BEAMS IN ONE SHOT, all focused on ONE target).
 * <ul>
 *   <li>HOLD: {@link #BEAMS} electron balls ({@link MdBallEntity}) gather around you; charging costs CP every tick and
 *   slows you, like the cannon.</li>
 *   <li>RELEASE (after {@link #MIN_CHARGE} -> {@link #MIN_CHARGE_MASTERED} ticks): all five balls fire a beam
 *   ({@link MdRayEntity.Style#BALL_BEAM}) that CONVERGES ON ONE TARGET (user 2026-11-18) -- the creature in front of you
 *   closest to your crosshair (within {@link #CONE} deg, {@link #RANGE} + 15 x exp blocks, clear line of sight), else
 *   the crosshair point. Damage of every beam stacks.</li>
 *   <li>Each beam: 10 -> 20 damage x the cannon's 0.8 -> 1.2 charge rate, stopped by the first block / creature.</li>
 * </ul>
 * Costs (L3 pool 2600 CP / 500 overload): 14 -> 9 CP / charge tick, 120 -> 90 overload at release; cooldown 100 -> 50
 * ticks x charge rate. Your own tamed pets are never targeted.
 */
public final class MultiElectronAssaultSkill extends Skill {

    public static final int BEAMS = 5;
    public static final int MIN_CHARGE = 20, MIN_CHARGE_MASTERED = 12, FULL_CHARGE = 40, AUTO_FIRE = 100;
    public static final double RANGE = 30, CONE = 40;

    private static final Map<UUID, List<MdBallEntity>> BALLS = new ConcurrentHashMap<>();

    public MultiElectronAssaultSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float cpPerTick(float exp) {
        return Mth.lerp(exp, 14f, 9f);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        CpData cp = player.getData(ModAttachments.CP_DATA);
        if (!Meltdowner.ready(player, getId()) || cp.isOverloaded() || !cp.canConsume(cpPerTick(data.getSkillExp(getId())) * MIN_CHARGE)) {
            return false;
        }
        drop(player);
        List<MdBallEntity> balls = new ArrayList<>();
        for (int i = 0; i < BEAMS; i++) {
            balls.add(MdBallEntity.spawn(player));
        }
        BALLS.put(player.getUUID(), balls);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_MD_CHARGE.get(),
                SoundSource.PLAYERS, 0.7f, 1.3f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        List<MdBallEntity> balls = BALLS.get(player.getUUID());
        if (balls == null || !Meltdowner.consume(player, 0f, cpPerTick(data.getSkillExp(getId())))) {
            return false;
        }
        Meltdowner.chargeSlow(player, Math.min(0.5, elapsedTicks * 0.015));
        if (elapsedTicks % 3 == 0 && player.level() instanceof ServerLevel server) {
            MdBallEntity b = balls.get(player.getRandom().nextInt(balls.size()));
            Meltdowner.motes(server, b.position(), 1, 0.15, 0.01);
        }
        return elapsedTicks < AUTO_FIRE;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        Meltdowner.chargeUnslow(player);
        List<MdBallEntity> balls = BALLS.remove(player.getUUID());
        if (balls == null || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int min = Math.round(Mth.lerp(exp, MIN_CHARGE, MIN_CHARGE_MASTERED));
        if (elapsedTicks < min || !Meltdowner.consume(player, Mth.lerp(exp, 120f, 90f), 0f)) {
            balls.forEach(MdBallEntity::discard);
            return;
        }
        float t = Mth.clamp((elapsedTicks - min) / (float) Math.max(1, FULL_CHARGE - min), 0f, 1f);
        float rate = Mth.lerp(t, 0.8f, 1.2f);
        float damage = Mth.lerp(exp, 10f, 20f) * rate;
        double range = RANGE + 15 * exp;

        List<LivingEntity> best = Meltdowner.inCone(server, player, player.getEyePosition(), player.getLookAngle(),
                range, CONE, 1);
        Vec3 focus = best.isEmpty() ? Meltdowner.lookTarget(player, range)
                : best.get(0).position().add(0, best.get(0).getBbHeight() / 2, 0);
        int hits = 0;
        for (int i = 0; i < balls.size(); i++) {
            MdBallEntity ball = balls.get(i);
            if (ball.isRemoved()) {
                continue;
            }
            Vec3 from = ball.position();
            Vec3 dir = focus.subtract(from);
            if (dir.lengthSqr() < 1.0E-4) {
                dir = player.getLookAngle();
            }
            Vec3 end = Meltdowner.clipBlocks(server, from, from.add(dir.normalize().scale(range)), player);
            LivingEntity hit = Meltdowner.firstLiving(server, player, from, end, 0.3);
            if (hit != null) {
                end = hit.getBoundingBox().clip(from, end).orElse(hit.position().add(0, hit.getBbHeight() / 2, 0));
                if (Meltdowner.volleyHit(player, hit, damage)) {
                    hits++;
                }
            }
            MdRayEntity.spawn(server, player, from, end.subtract(from), (float) from.distanceTo(end), MdRayEntity.Style.BALL_BEAM);
            Meltdowner.motes(server, end, 5, 0.2, 0.04);
            ball.fire();
        }
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_MELTDOWNER.get(), SoundSource.PLAYERS, 0.4f, 1.7f);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_RAY_SMALL.get(), SoundSource.PLAYERS, 1.0f, 0.8f);

        data.addSkillExp(this, 0.004f * rate + 0.001f * Math.min(hits, BEAMS));
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 100f, 50f) * rate));
    }

    private static void drop(ServerPlayer player) {
        List<MdBallEntity> old = BALLS.remove(player.getUUID());
        if (old != null) {
            old.forEach(MdBallEntity::discard);
        }
    }
}
