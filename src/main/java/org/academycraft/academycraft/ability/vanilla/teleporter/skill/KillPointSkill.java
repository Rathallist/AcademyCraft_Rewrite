package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Kill Point (L3, "Other" path, after Location Teleport; user design 2026-12-01): teleport right behind the creature
 * you look at (range 12 -> 20, x Space Fluctuation), facing its back, and strike it at once with your held weapon
 * (your attack damage). The strike is a normal melee hit (armour applies) -- Dimension Folding makes part of it
 * unblockable -- and can
 * CRIT: 10% -> 30% chance with mastery, x1.8 (the original Teleporter crit message "%sx critical hit!").
 * <p>Landing: behind the target first, then its back corners, then its sides; nothing fits = nothing happens (no cost).
 * Costs for the L3 pool (2600 CP / 500 OL): CP 260 -> 180, overload 60 -> 40, cooldown 4 -> 2 s. The weapon loses 1
 * durability. Exp +0.006 a strike (+0.004 on a crit).
 */
public class KillPointSkill extends Skill {

    private static final float CRIT_MULT = 1.8f;

    public KillPointSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (!Teleporter.ready(player, getId())) {
            return true;
        }
        float exp = data.getSkillExp(getId());
        double range = Mth.lerp(exp, 12f, 20f) * Teleporter.rangeMultiplier(player);
        Entity hit = Teleporter.lookEntity(player, range, e -> e instanceof LivingEntity);
        if (!(hit instanceof LivingEntity target)) {
            return true;
        }
        Vec3 dest = behind(player, target);
        if (dest == null) {
            player.displayClientMessage(Component.translatable("ability.academycraft.kill_point.no_room").withStyle(ChatFormatting.RED), true);
            return true;
        }
        if (!Teleporter.consume(player, Mth.lerp(exp, 60f, 40f), Mth.lerp(exp, 260f, 180f))) {
            return true;
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, player.position(), player.getBbHeight());
        Teleporter.sound(level, player.position(), ModSounds.TP_TP.get(), 0.5f, 1.1f);
        // Face the target's back.
        Vec3 look = target.getEyePosition().subtract(dest.add(0, player.getEyeHeight(), 0));
        float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG);
        if (player.isPassenger()) {
            player.stopRiding();
        }
        player.connection.teleport(dest.x, dest.y, dest.z, yaw, pitch);
        player.resetFallDistance();
        Teleporter.puff(level, dest, player.getBbHeight());

        // Instant strike with the held weapon.
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean crit = player.getRandom().nextFloat() < Mth.lerp(exp, 0.10f, 0.30f);
        if (crit) {
            damage *= CRIT_MULT;
        }
        player.swing(InteractionHand.MAIN_HAND, true);
        Teleporter.attack(player, target, damage, player.damageSources().playerAttack(player)); // armour applies, fold doesn't care
        if (player.getMainHandItem().isDamageableItem()) {
            player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        if (crit) {
            player.displayClientMessage(Component.translatable("ability.academycraft.teleporter.crithit",
                    String.format("%.1f", CRIT_MULT)).withStyle(ChatFormatting.GOLD), true);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    12, 0.3, 0.3, 0.3, 0.2);
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 1f);

        data.addSkillExp(this, crit ? 0.01f : 0.006f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.trainRange(player);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 80f, 40f)));
        return true;
    }

    /** Feet position behind {@code target} (its body facing), else a back corner, else a side; null if none fits. */
    private static Vec3 behind(ServerPlayer player, LivingEntity target) {
        float bodyYaw = target.yBodyRot;
        double gap = target.getBbWidth() / 2 + player.getBbWidth() / 2 + 0.3;
        for (float offset : new float[]{180f, 135f, -135f, 90f, -90f}) {
            double a = Math.toRadians(bodyYaw + 90f + offset); // +90: Minecraft yaw 0 = facing +Z
            Vec3 p = new Vec3(target.getX() + Math.cos(a) * gap, target.getY(), target.getZ() + Math.sin(a) * gap);
            for (double dy : new double[]{0, 1, -1}) {
                Vec3 q = p.add(0, dy, 0);
                if (Teleporter.fits(player, q)) {
                    return q;
                }
            }
        }
        return null;
    }
}
