package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecTactileShoot;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L4 -- Tactile Telekinesis (shoot). Behaviour + tuning in VecTactileShoot.
 * <ul>
 *   <li>Below full mastery: PRESS = shove the one thing you look at (up to {@link VecTactileShoot#RANGE} blocks) --
 *   a creature, item, projectile, vehicle... or tear out the block you look at and throw it.</li>
 *   <li>Full mastery ({@link #FULL_MASTERY} exp): HOLD = grab up to {@link VecTactileShoot#MAX_HELD} things in front
 *   of you (they hover; {@link #HOLD_CP_PER_SECOND} CP / s each), RELEASE = throw them all, then steer them with the
 *   mouse.</li>
 * </ul>
 */
public final class TactileShootSkill extends Skill {

    public static final float FULL_MASTERY = 1f;
    private static final float OVERLOAD = 18f, CP = 120f, HOLD_CP_PER_SECOND = 20f;

    public TactileShootSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }
        float exp = data.getSkillExp(getId());
        if (exp >= FULL_MASTERY) {
            List<Entity> grabbed = VecTactileShoot.inCone(player, VecTactileShoot.MAX_HELD);
            if (!grabbed.isEmpty()) {
                // The whole throw is paid up front, per thing; holding them costs upkeep on top.
                if (!VecManip.consume(player, OVERLOAD * grabbed.size(), CP * grabbed.size())) {
                    return false;
                }
                VecTactileShoot.hold(player, grabbed);
                player.level().playSound(null, player.blockPosition(), SoundEvents.BREEZE_CHARGE, SoundSource.PLAYERS, 0.9f, 0.7f);
                return true;
            }
            // Nothing to grab: behave like a single shove (a block, most likely).
        }
        shove(player, data, exp, exp >= FULL_MASTERY);
        return false; // no hold session
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks >= VecTactileShoot.MAX_HOLD_TICKS) {
            return false;
        }
        int held = VecTactileShoot.tickHeld(player);
        if (held == 0) {
            return false;
        }
        if (elapsedTicks % 20 == 0 && !VecManip.consume(player, 0f, HOLD_CP_PER_SECOND * held)) {
            VecTactileShoot.dropHeld(player); // can't keep them up: they fall
            return false;
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        int n = VecTactileShoot.releaseHeld(player, exp);
        if (n > 0) {
            finish(player, data, exp, n); // already paid when grabbed
        }
    }

    /** One push at whatever the player looks at. */
    private void shove(ServerPlayer player, AbilityData data, float exp, boolean steer) {
        HitResult hit = RaytraceHelper.trace(player, VecTactileShoot.RANGE);
        if (hit instanceof EntityHitResult eh && VecTactileShoot.launchable(player, eh.getEntity())) {
            if (!VecManip.consume(player, OVERLOAD, CP)) {
                return;
            }
            VecTactileShoot.launch(player, eh.getEntity(), exp, steer);
            finish(player, data, exp, 1);
        } else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            if (!VecManip.consume(player, OVERLOAD, CP)) {
                return;
            }
            if (VecTactileShoot.launchBlock(player, bh.getBlockPos(), exp, steer)) {
                finish(player, data, exp, 1);
            }
        }
    }

    private void finish(ServerPlayer player, AbilityData data, float exp, int count) {
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        player.level().playSound(null, player.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_VEC_ACCEL.get(),
                SoundSource.PLAYERS, 0.7f, 0.8f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 1.0f, 0.6f);
        data.addSkillExp(this, 0.004f * count);
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(Math.min(exp, 1f), 50f, 20f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
    }
}
