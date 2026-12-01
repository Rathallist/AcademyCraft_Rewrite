package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RayTunnel;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.particle.ModParticles;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Meltdowner L5 -- Meltdowner (user design: "same as before" -- port of the original's {@code Meltdowner} /
 * {@code MDContext}). "Extreme high-energy electron beam that melts down walls and metals."
 * <ul>
 *   <li>HOLD to charge: {@link #cpPerTick} 10 -> 15 CP every tick (original), you slow down more and more, motes
 *   gather around you, the original {@code md.md_charge} sound; full-charge cue at {@link #FULL_CHARGE}.</li>
 *   <li>RELEASE after {@link #MIN_CHARGE} ticks (the original's TICKS_MIN): the big ray ({@link MdRayEntity.Style#BIG}).
 *   It carves a tunnel of radius 2 -> 3 through the world with an energy budget of 300 -> 700 (the original's
 *   RangedRayDamage: every block costs its hardness; shared {@link RayTunnel}, like Railgun) and hits every creature
 *   within the tunnel's radius for 18 -> 50 electron damage (falling off towards the edge).</li>
 *   <li>Charge time scales damage, energy and cooldown by 0.8 -> 1.2 (the original's timeRate, 20..40 ticks); held
 *   {@link #AUTO_FIRE} ticks (the original's tolerance) it fires by itself.</li>
 * </ul>
 * Original costs: 200 -> 170 overload (here at release), cooldown 15 -> 7 s x rate, exp +0.002 x rate. A Vector
 * Manipulator's Redirection sends it back like any electron hit (the original's "reflectible" ray).
 */
public final class MeltdownerSkill extends Skill {

    public static final int MIN_CHARGE = 20, FULL_CHARGE = 40, AUTO_FIRE = 100;
    public static final double MAX_RANGE = 50;
    /** The tunnel is centred a bit below the eyes so it doesn't mostly carve air overhead (Railgun's fix). */
    private static final double CENTER_DROP = 0.5;

    public MeltdownerSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float cpPerTick(float exp) {
        return Mth.lerp(exp, 10f, 15f);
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
                SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (!Meltdowner.consume(player, 0f, cpPerTick(data.getSkillExp(getId())))) {
            return false;
        }
        // The original lowered walk speed by 0.001 / tick from 0.1 (-1 % per tick).
        Meltdowner.chargeSlow(player, Math.min(0.8, elapsedTicks * 0.01));
        if (elapsedTicks == FULL_CHARGE) {
            Meltdowner.fullChargeCue(player);
        }
        if (player.level() instanceof ServerLevel server) {
            int n = 2 + Math.min(elapsedTicks, FULL_CHARGE) / 10;
            for (int i = 0; i < n; i++) {
                double r = 0.7 + player.getRandom().nextDouble() * 0.3;
                double a = player.getRandom().nextDouble() * Mth.TWO_PI;
                double h = player.getRandom().nextDouble() * 1.2;
                server.sendParticles(ModParticles.MD.get(), player.getX() + Math.sin(a) * r, player.getY() + 0.4 + h,
                        player.getZ() + Math.cos(a) * r, 0, 0, 1, 0, 0.03);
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
        if (elapsedTicks < MIN_CHARGE || !Meltdowner.consume(player, Mth.lerp(exp, 200f, 170f), 0f)) {
            return;
        }
        int ct = Math.min(elapsedTicks, FULL_CHARGE);
        float rate = Mth.lerp((ct - 20f) / 20f, 0.8f, 1.2f);
        double radius = Mth.lerp(exp, 2f, 3f);
        float energy = rate * Mth.lerp(exp, 300f, 700f);
        float damage = rate * Mth.lerp(exp, 18f, 50f);

        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        double reach = RayTunnel.carve(server, player, eye.add(0, -CENTER_DROP, 0), dir, radius, MAX_RANGE, energy);

        boolean hitAny = false;
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(dir.scale(reach))).inflate(radius),
                e -> e != player && e.isAlive() && !e.isSpectator() && Meltdowner.NOT_EFFECT.test(e))) {
            Vec3 c = victim.getBoundingBox().getCenter();
            double t = Mth.clamp(c.subtract(eye).dot(dir), 0, reach);
            double lateral = c.distanceTo(eye.add(dir.scale(t)));
            if (lateral > radius + victim.getBbWidth() / 2) {
                continue;
            }
            float falloff = (float) Mth.clamp(1.0 - 0.5 * lateral / radius, 0.5, 1.0);
            if (Meltdowner.attack(player, victim, damage * falloff)) {
                hitAny = true;
            }
            Meltdowner.motes(server, c, 10, 0.3, 0.06);
        }

        MdRayEntity.spawn(server, player, eye, dir, (float) reach, MdRayEntity.Style.BIG);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_MELTDOWNER.get(), SoundSource.PLAYERS, 1.2f, 1.0f);
        Meltdowner.motes(server, eye.add(dir.scale(reach)), 24, 0.6, 0.1);

        data.addSkillExp(this, 0.002f * rate + (hitAny ? 0.002f : 0f));
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(rate * 20 * Mth.lerp(exp, 15f, 7f)));
    }
}
