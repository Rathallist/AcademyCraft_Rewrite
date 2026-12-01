package org.academycraft.academycraft.city;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.npc.EnforcerEntity;

/**
 * Non-lethal law enforcement (user decision 2026-11-14, placeholder for the arrest -> prison step): damage from a
 * Judgment / Anti-Skill member or a city Security Robot can't take a player below {@link #FLOOR_HEALTH} (half a heart). Reaching the floor
 * SUBDUES the player: heavy slowness/weakness/mining fatigue for {@link #STUN_TICKS}, and enforcers ignore them
 * for {@link #GRACE_TICKS} so they aren't stun-locked. Prison will turn this moment into an arrest.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class Subdue {

    public static final float FLOOR_HEALTH = 1f;
    public static final int STUN_TICKS = 100, GRACE_TICKS = 300;
    private static final Map<UUID, Long> SUBDUED_UNTIL = new HashMap<>();

    private Subdue() {
    }

    public static boolean isSubdued(LivingEntity e) {
        Long until = SUBDUED_UNTIL.get(e.getUUID());
        return until != null && e.level().getGameTime() < until;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        var src = event.getSource().getEntity();
        boolean lawEnforcement = src instanceof EnforcerEntity
                || src instanceof org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity;
        if (!(event.getEntity() instanceof ServerPlayer player) || !lawEnforcement) {
            return;
        }
        if (AlertCode.lethal(player)) {
            return; // in debt and Orange+: no holding back
        }
        if (src instanceof org.academycraft.academycraft.entity.npc.AntiSkillEntity && AlertCode.antiSkillLethal(player)) {
            return; // Anti-Skill lethal force above 100 bad reputation
        }
        float hp = player.getHealth();
        if (hp - event.getAmount() > FLOOR_HEALTH) {
            return;
        }
        event.setAmount(Math.max(0f, hp - FLOOR_HEALTH));
        if (isSubdued(player)) {
            return;
        }
        // Subdued by law enforcement with any criminal record -> ARRESTED, taken to the nearest Reformatory.
        if (player.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION).bad() > 0
                && Reformatory.arrest(player, false)) {
            SUBDUED_UNTIL.put(player.getUUID(), player.level().getGameTime() + GRACE_TICKS);
            return;
        }
        SUBDUED_UNTIL.put(player.getUUID(), player.level().getGameTime() + GRACE_TICKS);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STUN_TICKS, 4));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, STUN_TICKS, 2));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, STUN_TICKS, 2));
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, STUN_TICKS, 0));
        player.displayClientMessage(Component.translatable("city.academycraft.subdued", src.getDisplayName())
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
    }
}
