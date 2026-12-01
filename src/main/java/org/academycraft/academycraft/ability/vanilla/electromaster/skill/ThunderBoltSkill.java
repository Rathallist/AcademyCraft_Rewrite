package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.List;

/**
 * Electrokinetic path, level 2. Ported from {@code reference/AcademyCraft-original/.../electromaster/
 * skill/ThunderBolt.scala}: an instant hitscan at a fixed {@link #RANGE} that damages whatever it hits
 * directly, splashes weaker damage to everyone else within {@link #AOE_RANGE} of the impact point, and
 * has an exp-gated chance to slow both the direct target and AOE victims. All damage/cooldown numbers
 * are copied from the original's lerp curves; this port's Electromaster rework moves this skill to
 * level 2 (the original has it at level 4) -- see {@code ElectromasterSkills}'s class doc for why the
 * whole tree's level placement was redesigned.
 * <p>
 * Costs {@code overload lerp(exp, 50, 27)} / {@code CP lerp(exp, 280, 420)}, matching the original's
 * own {@code ctx.consume(overload, cp)} call for this skill exactly.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li>Visual reuses {@link ArcEffectEntity} sized to this skill's own range rather than the
 *   original's distinct "3 strong arc bolts" look -- a dedicated visual variant is a later art pass.</li>
 *   <li>The original's exact exp-gain constants for this specific skill weren't available in this
 *   pass's research -- reusing {@link ArcGenSkill}'s own lerp values as a placeholder, worth
 *   retuning once real numbers are found or by feel in-game.</li>
 *   <li>AOE damage excludes whichever entity was already hit directly (avoids an odd double-hit on
 *   the primary target) -- a reasonable reading of "splash to everyone else," not confirmed against
 *   the original's exact entity-selection code.</li>
 * </ul>
 */
public final class ThunderBoltSkill extends Skill {

    private static final double RANGE = 20;
    private static final double AOE_RANGE = 8;

    public ThunderBoltSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        ResourceLocation skillId = getId();
        Level level = player.level();
        long gameTime = level.getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), skillId, gameTime)) {
            return true;
        }

        float exp = data.getSkillExp(skillId);
        float directDamage = Mth.lerp(exp, 10f, 25f);
        float aoeDamage = Mth.lerp(exp, 6f, 15f);
        int cooldownTicks = Math.round(Mth.lerp(exp, 120f, 50f));
        boolean canSlow = exp > 0.2f;

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, 50f, 27f), Mth.lerp(exp, 280f, 420f))) {
            return true;
        }

        HitResult result = RaytraceHelper.trace(player, RANGE);
        Vec3 eye = player.getEyePosition();
        level.addFreshEntity(ArcEffectEntity.spawn(level, eye, player.getViewVector(1.0f), (float) RANGE));

        if (result.getType() != HitResult.Type.MISS) {
            Vec3 impact = result.getLocation();
            LivingEntity directTarget = result instanceof EntityHitResult eHit && eHit.getEntity() instanceof LivingEntity le ? le : null;

            if (directTarget != null) {
                directTarget.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), directDamage);
                if (canSlow && player.getRandom().nextFloat() < 0.8f) {
                    directTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
                }
            }

            List<LivingEntity> splashed = level.getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(AOE_RANGE),
                    e -> e != player && e != directTarget && e.isAlive());
            for (LivingEntity victim : splashed) {
                victim.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), aoeDamage);
                if (canSlow && player.getRandom().nextFloat() < 0.8f) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3));
                }
            }

            boolean effectiveHit = directTarget != null || !splashed.isEmpty();
            if (effectiveHit) {
                float expIncr = directTarget != null ? Mth.lerp(exp, 0.0048f, 0.0072f) : Mth.lerp(exp, 0.0018f, 0.0027f);
                data.addSkillExp(this, expIncr);
                player.syncData(ModAttachments.ABILITY_DATA);
            }
        }

        CooldownTracker.setCooldown(player.getUUID(), skillId, gameTime, cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.EM_ARC_STRONG.get(), SoundSource.PLAYERS, 0.6f, 1.0f);

        return true;
    }
}
