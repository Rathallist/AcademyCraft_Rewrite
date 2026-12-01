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
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.List;

/**
 * Meltdowner L2 -- High-Speed Particle-Wave Cannon (user design: attack, long-range beam). Built like the original
 * Meltdowner's charge-and-release ({@code MDContext}) at a smaller scale:
 * <ul>
 *   <li>HOLD to charge: {@link #cpPerTick} CP every tick, you slow down (own movement modifier, stacks with potions),
 *   green motes gather around you, the original {@code md.md_charge} sound.</li>
 *   <li>RELEASE after the minimum charge ({@link #MIN_CHARGE} -> {@link #MIN_CHARGE_MASTERED} with exp): a straight
 *   beam ({@link MdRayEntity.Style#MEDIUM}) from your eyes, {@link #RANGE} + 20 x exp blocks, PIERCING every creature on
 *   its line (radius {@link #BEAM_RADIUS}) and up to {@link #PIERCE_SOFT} soft + {@link #PIERCE_HARD} hard blocks
 *   (DESTROYED -- melted, no drops; in a city most blocks count as hard, see {@link Meltdowner#pierce}).</li>
 *   <li>Charge time scales everything by 0.8 -> 1.2 (the original's timeRate) up to {@link #FULL_CHARGE}; held
 *   {@link #AUTO_FIRE} ticks it fires by itself. Released too early = nothing fired (CP already spent on charging is lost).</li>
 * </ul>
 * Values: damage 14 -> 28 with exp, overload 70 -> 50 at release, 8 -> 5 CP / charge tick, cooldown 60 -> 30 ticks.
 */
public final class ParticleWaveCannonSkill extends Skill {

    public static final int MIN_CHARGE = 20, MIN_CHARGE_MASTERED = 12, FULL_CHARGE = 40, AUTO_FIRE = 100;
    public static final double RANGE = 40, BEAM_RADIUS = 0.6;
    /** Blocks the beam passes through (user 2026-11-18): 4 soft + 2 hard, see {@link Meltdowner#pierce}. */
    public static final int PIERCE_SOFT = 4, PIERCE_HARD = 2;

    public ParticleWaveCannonSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float cpPerTick(float exp) {
        return Mth.lerp(exp, 8f, 5f);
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
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_MD_CHARGE.get(),
                SoundSource.PLAYERS, 0.7f, 1.15f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        if (!Meltdowner.consume(player, 0f, cpPerTick(exp))) {
            return false; // out of CP: fires now if charged enough
        }
        Meltdowner.chargeSlow(player, Math.min(0.5, elapsedTicks * 0.015));
        if (player.level() instanceof ServerLevel server) {
            // The original's charge motes: around the body, drifting up.
            for (int i = 0; i < 2; i++) {
                double r = 0.7 + player.getRandom().nextDouble() * 0.3;
                double a = player.getRandom().nextDouble() * Mth.TWO_PI;
                double h = player.getRandom().nextDouble() * 1.4;
                server.sendParticles(org.academycraft.academycraft.particle.ModParticles.MD.get(),
                        player.getX() + Math.sin(a) * r, player.getY() + 0.3 + h, player.getZ() + Math.cos(a) * r,
                        0, 0, 1, 0, 0.03);
            }
        }
        return elapsedTicks < AUTO_FIRE;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        Meltdowner.chargeUnslow(player);
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int min = Math.round(Mth.lerp(exp, MIN_CHARGE, MIN_CHARGE_MASTERED));
        if (elapsedTicks < min || !Meltdowner.consume(player, Mth.lerp(exp, 70f, 50f), 0f)) {
            return;
        }
        float t = Mth.clamp((elapsedTicks - min) / (float) Math.max(1, FULL_CHARGE - min), 0f, 1f);
        float rate = Mth.lerp(t, 0.8f, 1.2f);
        float damage = Mth.lerp(exp, 14f, 28f) * rate;

        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        Meltdowner.Pierce pierce = Meltdowner.pierce(server, eye, eye.add(dir.scale(RANGE + 20 * exp)), player, PIERCE_SOFT, PIERCE_HARD);
        Vec3 end = pierce.end();
        List<LivingEntity> hits = Meltdowner.livingAlong(server, player, eye, end, BEAM_RADIUS);
        for (LivingEntity e : hits) {
            if (Meltdowner.attack(player, e, damage)) {
                e.knockback(0.4, -dir.x, -dir.z);
            }
            Meltdowner.motes(server, e.position().add(0, e.getBbHeight() / 2, 0), 8, 0.3, 0.05);
        }
        Meltdowner.vaporise(server, player, pierce.pierced());
        MdRayEntity.spawn(server, player, eye, dir, (float) eye.distanceTo(end), MdRayEntity.Style.MEDIUM);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_MELTDOWNER.get(), SoundSource.PLAYERS, 0.45f, 1.5f);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_RAY_SMALL.get(), SoundSource.PLAYERS, 1.0f, 0.7f);
        Meltdowner.motes(server, end, 10, 0.3, 0.05);

        data.addSkillExp(this, 0.004f * rate + (hits.isEmpty() ? 0f : 0.003f));
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 60f, 30f) * rate));
    }
}
