package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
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

/**
 * Real activation logic for Electromaster's first skill, Arc Generation. Ported from
 * {@code reference/AcademyCraft-original/.../electromaster/skill/ArcGen.java}: raytraces along the
 * player's look direction, shocks whatever it hits (an entity takes damage; water has a small
 * chance to drop a fish; anything else has a chance to ignite), and grants skill exp on any hit.
 * Every formula below (damage/range/ignite-chance/cooldown/exp-per-use, all linearly interpolated
 * by the skill's own 0-1 exp progress via {@link AbilityData#getSkillExp}) is copied exactly from
 * the original -- these numbers are free, no reason to invent new ones.
 * <p>
 * The visual is a real port of the original's {@code EntityArc}/{@code ArcFactory}: a fractal
 * branching arc built from the same real texture ({@code textures/effects/arc/line_segment.png})
 * and tunables, rendered as a genuine {@code org.academycraft.academycraft.entity.ArcEffectEntity}
 * (see that class and {@code client.renderer.ArcEffectEntityRenderer} for how the legacy
 * immediate-mode-GL quad strip maps onto the modern {@code VertexConsumer}/{@code RenderType}
 * pipeline) rather than a generic particle placeholder.
 * <p>
 * Costs {@code overload lerp(exp, 18, 11)} / {@code CP lerp(exp, 30, 70)}, matching the original's
 * own {@code ctx.consume(overload, cp)} call for this skill exactly (see
 * {@code ability.data.CpData#consume} for the argument order and creative-mode bypass) -- gated
 * right alongside the cooldown check, before the effect fires.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li>No creeper-charging easter egg -- the original reflectively force-sets
 *   {@code EntityCreeper}'s powered flag; 1.21's {@code Creeper} has no public setter for it
 *   (only {@code thunderHit(ServerLevel, LightningBolt)}, which needs a real lightning bolt) short
 *   of an access transformer, which isn't worth adding for a 30%-chance flavor effect.</li>
 * </ul>
 */
public final class ArcGenSkill extends Skill {

    public ArcGenSkill(ResourceLocation id, int level) {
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
        float damage = Mth.lerp(exp, 5f, 9f);
        float igniteProb = Mth.lerp(exp, 0f, 0.6f);
        float fishProb = exp > 0.5f ? 0.1f : 0f;
        float range = Mth.lerp(exp, 6f, 15f);
        int cooldownTicks = Math.round(Mth.lerp(exp, 15f, 5f));

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, 18f, 11f), Mth.lerp(exp, 30f, 70f))) {
            return true;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f);
        HitResult result = RaytraceHelper.trace(player, range);

        // The visual arc is always drawn at full `range` regardless of whether the trace connected
        // (matches the original: ArcGenContext.s_perform sends MSG_EFFECT unconditionally).
        level.addFreshEntity(ArcEffectEntity.spawn(level, eye, look, range));

        if (result.getType() != HitResult.Type.MISS) {
            boolean effectiveHit = result instanceof EntityHitResult;
            if (result instanceof EntityHitResult eHit) {
                eHit.getEntity().hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), damage);
            } else if (result instanceof BlockHitResult bHit) {
                BlockPos pos = bHit.getBlockPos();
                if (level.getFluidState(pos).is(FluidTags.WATER)) {
                    if (player.getRandom().nextFloat() < fishProb) {
                        Vec3 hitVec = bHit.getLocation();
                        level.addFreshEntity(new ItemEntity(level, hitVec.x, hitVec.y, hitVec.z, new ItemStack(Items.COOKED_COD)));
                    }
                } else if (player.getRandom().nextFloat() < igniteProb) {
                    BlockPos above = pos.above();
                    if (level.getBlockState(above).isAir()) {
                        level.setBlockAndUpdate(above, Blocks.FIRE.defaultBlockState());
                    }
                }
            }

            float expIncr = effectiveHit ? Mth.lerp(exp, 0.0048f, 0.0072f) : Mth.lerp(exp, 0.0018f, 0.0027f);
            data.addSkillExp(this, expIncr);
            player.syncData(ModAttachments.ABILITY_DATA);
        }

        CooldownTracker.setCooldown(player.getUUID(), skillId, gameTime, cooldownTicks);
        // Client can't see CooldownTracker (server-only, see its class doc) -- tell the caster's own
        // client the cooldown just started so ability.AbilityModeOverlay can draw the cooldown wipe
        // on this skill's preset-row icon.
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.EM_ARC_WEAK.get(), SoundSource.PLAYERS, 0.5f, 1.0f);

        return true;
    }
}
