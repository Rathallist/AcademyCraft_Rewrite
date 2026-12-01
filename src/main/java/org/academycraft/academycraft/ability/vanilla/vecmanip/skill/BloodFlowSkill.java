package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.joml.Vector3f;

/**
 * Vector Manipulation L4 -- Blood Flow Control (user design: "on contact, heavy damage that ignores armour"). PRESS
 * while touching a creature (within {@link #REACH} blocks -- practically touching): you reverse the flow of its blood -- heavy BLOOD_FLOW damage
 * (bypasses armour AND protection enchantments), then nausea / weakness / slowness. Things without blood
 * (#academycraft:bloodless -- robots, skeletons, golems, blazes, slimes...) are immune: nothing is spent. ALL tuning here.
 */
public final class BloodFlowSkill extends Skill {

    public static final TagKey<EntityType<?>> BLOODLESS =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "bloodless"));
    private static final double REACH = 1.8; // user 2026-11-17: closer (was 3.2) -- real contact range
    private static final float DAMAGE = 10f, DAMAGE_EXP = 14f;
    private static final float OVERLOAD = 45f, CP = 260f;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.4f);

    public BloodFlowSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        HitResult hit = RaytraceHelper.trace(player, REACH);
        if (!(hit instanceof EntityHitResult eh) || !(eh.getEntity() instanceof LivingEntity target) || !target.isAlive()
                || target instanceof Player p && !player.canHarmPlayer(p)) {
            return true; // must be touching someone
        }
        if (target.getType().is(BLOODLESS)) {
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.bloodless", target.getDisplayName())
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        float exp = data.getSkillExp(getId());
        if (!VecManip.consume(player, OVERLOAD, CP)) {
            return true;
        }
        target.invulnerableTime = 0;
        boolean landed = target.hurt(ModDamageTypes.source(ModDamageTypes.BLOOD_FLOW, player, player), DAMAGE + DAMAGE_EXP * exp);
        if (landed && target.isAlive()) {
            int t = Math.round(60 + 60 * exp);
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, t + 40, 0), player);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, t, 1), player);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, t, 1), player);
        }
        ServerLevel level = player.serverLevel();
        level.sendParticles(BLOOD, target.getX(), target.getY(0.6), target.getZ(), 40, target.getBbWidth() * 0.4,
                target.getBbHeight() * 0.3, target.getBbWidth() * 0.4, 0.05);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY(0.5), target.getZ(),
                6, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, target.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.6f, 0.6f);
        level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.5f);
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);

        data.addSkillExp(this, landed ? 0.006f : 0.002f);
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 200f, 100f)); // user 2026-11-17: longer (was 100 -> 40)
        CooldownTracker.setCooldown(player.getUUID(), getId(), level.getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
        return true;
    }
}
