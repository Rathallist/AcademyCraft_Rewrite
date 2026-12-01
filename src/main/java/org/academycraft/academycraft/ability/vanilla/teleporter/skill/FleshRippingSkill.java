package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.effect.ModMobEffects;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.particle.ModParticles;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Flesh Ripping (L5, "Replace" path, after Replace + Threatening Teleport; original {@code FleshRipping} + user
 * design 2026-12-01): HOLD to target -- the original's brackets, dark grey, blood red on a creature (range 6 -> 14,
 * x Space Fluctuation); RELEASE to rip part of its body away: Teleporter damage (ignores armour, Dimension Folding
 * applies), the original's "guts" sound and blood splashes, and a DEEP WOUND (effect.DeepWoundEffect): it can't be
 * healed in any way for 20 -> 60 s (each rip refreshes it). 5% chance the gore turns your stomach (nausea 5 s,
 * original "disgust").
 * <p>Original values: overload 60 -> 50, cooldown 90 -> 40 ticks, exp +0.005, nausea chance. Damage raised from the
 * original 5 -> 12 to 10 -> 20 for a level-5 skill; CP 270 -> 180 (the original's rose 130 -> 270).
 */
public class FleshRippingSkill extends Skill {

    public FleshRippingSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    /** Any creature (user 2026-12-01). */
    private static boolean flesh(Entity e) {
        return e instanceof LivingEntity;
    }

    /** Machines -- robots and golems -- spray oil and sparks instead of blood and take no wound. */
    private static boolean machine(Entity e) {
        return org.academycraft.academycraft.entity.robot.RobotBody.isRobot(e) || e instanceof net.minecraft.world.entity.animal.AbstractGolem;
    }

    private static LivingEntity target(ServerPlayer player, float exp) {
        Entity e = Teleporter.lookEntity(player, Mth.lerp(exp, 6f, 14f) * Teleporter.rangeMultiplier(player), FleshRippingSkill::flesh);
        return e instanceof LivingEntity l ? l : null;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        return Teleporter.ready(player, getId());
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        LivingEntity t = target(player, exp);
        Vec3 at = t != null ? t.position() : player.getEyePosition().add(player.getLookAngle().scale(Mth.lerp(exp, 6f, 14f)));
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(t == null ? -1 : t.getId(), at.x, at.y, at.z,
                ClientboundTpMarkerPayload.RED | (t != null ? ClientboundTpMarkerPayload.THREAT : 0)));
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, ClientboundTpMarkerPayload.clear());
        float exp = data.getSkillExp(getId());
        LivingEntity t = target(player, exp);
        if (t == null || !Teleporter.ready(player, getId()) || !Teleporter.consume(player, Mth.lerp(exp, 60f, 50f), Mth.lerp(exp, 270f, 180f))) {
            return;
        }
        boolean robot = machine(t);
        Teleporter.attack(player, t, Mth.lerp(exp, 10f, 20f));
        if (t.isAlive() && !robot) { // robots never heal anyway: no wound to inflict
            t.addEffect(new MobEffectInstance(ModMobEffects.DEEP_WOUND, Math.round(Mth.lerp(exp, 400f, 1200f)), 0), player);
        }
        ServerLevel level = player.serverLevel();
        var r = level.getRandom();
        for (int i = 0; i < 6; i++) { // original c_endEffect: 6 splashes around the body (robots: oil)
            double a = r.nextDouble() * Math.PI * 2, d = 0.5 + r.nextDouble() * 0.3;
            level.sendParticles(robot ? ModParticles.OIL_SPLASH.get() : ModParticles.BLOOD_SPLASH.get(), t.getX() + Math.cos(a) * d * t.getBbWidth(),
                    t.getY() + t.getBbHeight() * (0.3 + r.nextDouble() * 0.5), t.getZ() + Math.sin(a) * d * t.getBbWidth(),
                    0, 0, 0, 0, 0);
        }
        if (robot) { // sparks from the torn wiring
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(),
                    20, t.getBbWidth() * 0.4, t.getBbHeight() * 0.3, t.getBbWidth() * 0.4, 0.3);
            level.playSound(null, t.getX(), t.getY(), t.getZ(), net.minecraft.sounds.SoundEvents.IRON_GOLEM_DAMAGE,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.3f);
        } else {
            Teleporter.sound(level, t.position(), ModSounds.TP_GUTS.get(), 0.6f, 1f);
        }
        if (r.nextFloat() < 0.05f) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
        }
        data.addSkillExp(this, 0.005f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.trainRange(player);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 90f, 40f)));
    }
}
