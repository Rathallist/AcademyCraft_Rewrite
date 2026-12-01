package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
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
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VectorKind;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L1 -- Vector Analysis (user design 2026-11-15). Active part: scan what you aim at (a mob -> how
 * it deals damage, a projectile / TNT / lava...) to analyse that vector ({@link VectorKind#ofEntity}/
 * {@link VectorKind#ofBlock}). The passive part -- every hit you take analyses its kind -- is in VecManipEvents.
 * Costs nothing when there's nothing to analyse.
 */
public final class VectorAnalysisSkill extends Skill {

    private static final double RANGE = 16;
    private static final float OVERLOAD = 8f, CP = 40f;

    public VectorAnalysisSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        long now = player.level().getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), getId(), now)) {
            return true;
        }
        HitResult hit = RaytraceHelper.trace(player, RANGE);
        VectorKind kind = null;
        Vec3 at = hit.getLocation();
        if (hit instanceof EntityHitResult e) {
            kind = VectorKind.ofEntity(e.getEntity());
            at = e.getEntity().position().add(0, e.getEntity().getBbHeight() / 2, 0);
        } else if (hit instanceof BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
            kind = VectorKind.ofBlock(player.level().getBlockState(b.getBlockPos()));
        } else if (player.getLookAngle().y > 0.4 && player.level().isDay() && player.level().canSeeSky(player.blockPosition().above())) {
            kind = VectorKind.LIGHT; // looking up into open daylight: the sun
        }
        if (kind == null) {
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.nothing_to_analyse").withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        if (VecManip.data(player).fullyAnalysed(kind)) {
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.already_analysed", Component.translatable(kind.langKey()))
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        if (!VecManip.consume(player, OVERLOAD, CP)) {
            return true;
        }
        VecManip.analyse(player, kind, VecManip.SCAN_GAIN);
        float exp = data.getSkillExp(getId());
        data.addSkillExp(this, Mth.lerp(exp, 0.012f, 0.008f));
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 30f, 12f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), now, cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
        if (player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 30, 0.4, 0.5, 0.4, 0.4);
            server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        return true;
    }
}
