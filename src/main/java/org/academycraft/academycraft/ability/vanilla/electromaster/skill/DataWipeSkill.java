package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.effect.ModMobEffects;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Electrokinetic path, level 4 -- new content (user design 2026-11-14): press while looking at a robot
 * (entity type in {@link #ROBOTS}, {@code data/academycraft/tags/entity_type/robots.json}) within range:
 * an arc jumps to it and pulses a disruptive current through its circuitry -- {@code academycraft:data_wiped}
 * for a duration ({@link org.academycraft.academycraft.effect.DataWipedEffect}: can't move, target or deal
 * damage). Robots are the next feature (user); the tag is empty until they exist, each robot type joins it.
 * Later (user): actually wiping stored data, for security machines.
 * <p>
 * No valid target = nothing spent, just a hint. Electrokinetic path = CP-heavy, moderate overload.
 */
public final class DataWipeSkill extends Skill {

    public static final TagKey<EntityType<?>> ROBOTS =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "robots"));

    private static final float RANGE_MIN_EXP = 10f, RANGE_MAX_EXP = 16f;
    private static final float CP_MIN_EXP = 400f, CP_MAX_EXP = 280f;
    private static final float OVERLOAD_MIN_EXP = 40f, OVERLOAD_MAX_EXP = 30f;
    private static final float STUN_SECONDS_MIN_EXP = 5f, STUN_SECONDS_MAX_EXP = 12f;
    private static final float COOLDOWN_MIN_EXP = 300f, COOLDOWN_MAX_EXP = 160f;
    private static final float EXP_PER_WIPE = 0.012f;

    public DataWipeSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        ResourceLocation id = getId();
        Level level = player.level();
        long gameTime = level.getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), id, gameTime)) {
            return true;
        }
        float exp = data.getSkillExp(id);
        double range = Mth.lerp(exp, RANGE_MIN_EXP, RANGE_MAX_EXP);
        HitResult hit = RaytraceHelper.trace(player, range);
        // Hacking a steel Security Gate: Data Wipe scrambles its lock and it rolls open.
        if (hit instanceof net.minecraft.world.phys.BlockHitResult bh
                && level.getBlockState(bh.getBlockPos()).getBlock() instanceof org.academycraft.academycraft.block.SecurityGateBlock) {
            CpData gateCp = player.getData(ModAttachments.CP_DATA);
            if (gateCp.consume(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP), Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP))) {
                org.academycraft.academycraft.city.Reformatory.forceGate(player, bh.getBlockPos());
            }
            return true;
        }
        if (!(hit instanceof EntityHitResult eHit) || !(eHit.getEntity() instanceof LivingEntity target)
                || !target.getType().is(ROBOTS)) {
            player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.data_wipe_no_target"), true);
            return true;
        }
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP), Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP))) {
            return true;
        }

        int stunTicks = Math.round(Mth.lerp(exp, STUN_SECONDS_MIN_EXP, STUN_SECONDS_MAX_EXP) * 20);
        target.addEffect(new MobEffectInstance(ModMobEffects.DATA_WIPED, stunTicks, 0, false, false, true), player);
        if (target instanceof org.academycraft.academycraft.entity.robot.CityRobotEntity cityRobot) {
            // Wiping a city robot is assault -- but a wiped robot can't witness it, so only OTHER guards report it.
            org.academycraft.academycraft.city.CityCrimes.reportRobotAssault(player, cityRobot);
        }

        Vec3 eye = player.getEyePosition();
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(eye);
        level.addFreshEntity(ArcEffectEntity.spawn(level, eye, to, (float) to.length()));
        BodyEffects.burst(target, BodyEffects.ION_SHEATH, 0, 0);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.EM_ARC_STRONG.get(),
                SoundSource.PLAYERS, 0.8f, 0.7f);

        data.addSkillExp(this, EXP_PER_WIPE);
        player.syncData(ModAttachments.ABILITY_DATA);

        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, gameTime, cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        return true;
    }
}
