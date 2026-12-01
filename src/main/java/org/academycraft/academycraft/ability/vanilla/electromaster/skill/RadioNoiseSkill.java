package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.clone.PossessionManager;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Body Electric path, level 2 -- Radio Noise (user design 2026-11-11). Clones of you (Cloning Tank,
 * later phase; for now {@code /academycraft clone spawn}) are linked to you through this skill: they
 * never turn on you, and using it while looking at one of your clones takes control of it -- your
 * real body stays behind, still and vulnerable, and you play as the clone with its inventory, capped
 * at its level (see {@link PossessionManager}). Use it again to return.
 * <p>
 * Costs (new, tunable): overload {@code lerp(exp, 40, 25)} + CP {@code lerp(exp, 150, 90)} to take
 * control (lowered on user feedback -- it used to overload you on the spot); returning is free. Exp per
 * possession, granted before the swap (skill exp is frozen while you control a clone). Once inside,
 * the clone's own, weaker CP/overload gauges are what you spend.
 */
public final class RadioNoiseSkill extends Skill {

    private static final double REACH = 32;
    private static final float OVERLOAD_MIN_EXP = 40f, OVERLOAD_MAX_EXP = 25f;
    private static final float CP_MIN_EXP = 150f, CP_MAX_EXP = 90f;
    private static final int COOLDOWN_TICKS = 40;
    private static final float EXP_PER_POSSESSION = 0.01f;

    public RadioNoiseSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (PossessionManager.isPossessing(player)) {
            PossessionManager.end(player, PossessionManager.EndReason.VOLUNTARY);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        CloneEntity clone = lookedAtClone(player);
        if (clone == null) {
            // Not looking at a clone: show the network status list instead.
            org.academycraft.academycraft.ability.clone.CloneNetwork.sendList(player);
            return true;
        }
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP), Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP))) {
            return true;
        }
        data.addSkillExp(this, EXP_PER_POSSESSION);
        player.syncData(ModAttachments.ABILITY_DATA);
        if (PossessionManager.begin(player, clone)) {
            CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), COOLDOWN_TICKS);
            PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), COOLDOWN_TICKS));
        }
        return true;
    }

    private static CloneEntity lookedAtClone(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1f).scale(REACH));
        AABB box = player.getBoundingBox().expandTowards(player.getViewVector(1f).scale(REACH)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> e instanceof CloneEntity c && c.isOwnedBy(player) && c.isAlive(), REACH * REACH);
        return hit != null && hit.getEntity() instanceof CloneEntity clone ? clone : null;
    }
}
