package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipZones;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VectorKind;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Light Block / Sound Block (Vector Manipulation L3, unlocked by fully analysing LIGHT / SOUND; user design
 * 2026-11-15). Aim and press:
 * <ul>
 *   <li>LIGHT: a zone of darkness where you aim (radius {@link VecManipZones#RADIUS}); anyone inside but you is
 *   blinded.</li>
 *   <li>SOUND: aimed at a creature = it is silenced; aimed at a block = the zone around it is silenced; at nothing (or
 *   sneaking) = you are silenced. Silenced = no sounds and no vibrations (sculk sensors, the Warden).</li>
 * </ul>
 * Duration grows with mastery. Costs go through VecManip.consume (cheaper with analysis).
 */
public final class ZoneSkill extends AnalysedSkill {

    private static final double RANGE = 24;
    private static final float OVERLOAD = 30f, CP = 220f;

    private final boolean light;

    public ZoneSkill(ResourceLocation id, int level, boolean light) {
        super(id, level, light ? VectorKind.LIGHT : VectorKind.SOUND);
        this.light = light;
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        long now = player.level().getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), getId(), now)) {
            return true;
        }
        if (!VecManip.consume(player, OVERLOAD, CP)) {
            return true;
        }
        float exp = data.getSkillExp(getId());
        int ticks = Math.round(Mth.lerp(exp, 200f, 600f));
        ServerLevel level = player.serverLevel();
        HitResult hit = player.isShiftKeyDown() ? null : RaytraceHelper.trace(player, RANGE);
        if (light) {
            Vec3 at = hit == null || hit.getType() == HitResult.Type.MISS ? player.position().add(player.getLookAngle().scale(8)) : hit.getLocation();
            VecManipZones.addZone(level, at, ticks, true, player.getUUID());
        } else if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity target) {
            VecManipZones.silence(target, ticks);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.silenced", target.getDisplayName()).withStyle(ChatFormatting.DARK_AQUA), true);
        } else if (hit instanceof BlockHitResult bh && hit.getType() != HitResult.Type.MISS) {
            VecManipZones.addZone(level, bh.getLocation(), ticks, false, player.getUUID());
        } else {
            VecManipZones.silence(player, ticks);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.silenced_self").withStyle(ChatFormatting.DARK_AQUA), true);
        }
        data.addSkillExp(this, Mth.lerp(exp, 0.02f, 0.01f));
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 200f, 80f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), now, cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
        level.playSound(null, player.blockPosition(), light ? SoundEvents.SCULK_CATALYST_BLOOM : SoundEvents.SCULK_SHRIEKER_SHRIEK,
                SoundSource.PLAYERS, light ? 0.8f : 0.3f, 0.6f);
        return true;
    }
}
