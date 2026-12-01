package org.academycraft.academycraft.implant;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.clone.PossessionManager;

/**
 * What installed implants do (server side, Phase 5c). Attribute boosts are our OWN modifiers (they stack with potions
 * -- skill buff rule); max health is a permanent modifier so a relog doesn't clamp health, everything else transient
 * and re-applied every half second. Nothing works while the player is controlling a Radio Noise clone (that body has
 * no implants).
 * <ul>
 *   <li>Ability implants feed {@link #cpBonus}/{@link #overloadBonus}/{@link #cpRegenMultiplier}/
 *   {@link #overloadRecoveryMultiplier} into CpData.</li>
 *   <li>Night Optics: hidden night vision (refresh only -- never cleared here, it just runs out, so Body Stimulation's
 *   own hidden night vision is never stripped). Threat Scanner: client outlines (client.ImplantClient).</li>
 *   <li>Regen Cells: own heal timer. Toxin Filter: poison/hunger/nausea never apply. Adrenal Gland: burst under 30%
 *   health, 2 min cooldown.</li>
 *   <li>Electric weakness: +8% electric damage per electronic implant (abilities, lightning, robot energy bolts and
 *   stun batons), and a hit of 2+ knocks electronic implants offline for 4 s (max health is never toggled).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ImplantEffects {

    private record Boost(Implant implant, Holder<Attribute> attribute, String name, double amount, Operation op) {
        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "implant_" + name);
        }
    }

    private static final List<Boost> BOOSTS = List.of(
            new Boost(Implant.REINFORCED_SKELETON, Attributes.KNOCKBACK_RESISTANCE, "skeleton_knockback", 0.4, Operation.ADD_VALUE),
            new Boost(Implant.SUBDERMAL_PLATING, Attributes.ARMOR, "plating_armor", 4, Operation.ADD_VALUE),
            new Boost(Implant.SUBDERMAL_PLATING, Attributes.ARMOR_TOUGHNESS, "plating_toughness", 2, Operation.ADD_VALUE),
            new Boost(Implant.GRIP_SERVOS, Attributes.ATTACK_SPEED, "grip_attack_speed", 0.15, Operation.ADD_MULTIPLIED_BASE),
            new Boost(Implant.GRIP_SERVOS, Attributes.BLOCK_INTERACTION_RANGE, "grip_block_reach", 1, Operation.ADD_VALUE),
            new Boost(Implant.GRIP_SERVOS, Attributes.ENTITY_INTERACTION_RANGE, "grip_entity_reach", 0.5, Operation.ADD_VALUE),
            new Boost(Implant.GRIP_SERVOS, Attributes.BLOCK_BREAK_SPEED, "grip_break_speed", 0.2, Operation.ADD_MULTIPLIED_BASE),
            new Boost(Implant.SERVO_LEGS, Attributes.MOVEMENT_SPEED, "legs_speed", 0.15, Operation.ADD_MULTIPLIED_BASE),
            new Boost(Implant.SERVO_LEGS, Attributes.JUMP_STRENGTH, "legs_jump", 0.08, Operation.ADD_VALUE),
            new Boost(Implant.SERVO_LEGS, Attributes.SAFE_FALL_DISTANCE, "legs_safe_fall", 3, Operation.ADD_VALUE),
            new Boost(Implant.SERVO_LEGS, Attributes.STEP_HEIGHT, "legs_step", 0.5, Operation.ADD_VALUE));
    /** Max health: permanent modifier, never switched off by a disruption (that would clamp health for good). */
    private static final Boost SKELETON_HEALTH = new Boost(Implant.REINFORCED_SKELETON, Attributes.MAX_HEALTH, "skeleton_health", 4, Operation.ADD_VALUE);
    private static final List<Boost> ADRENAL = List.of(
            new Boost(Implant.ADRENAL_GLAND, Attributes.MOVEMENT_SPEED, "adrenal_speed", 0.25, Operation.ADD_MULTIPLIED_BASE),
            new Boost(Implant.ADRENAL_GLAND, Attributes.ATTACK_DAMAGE, "adrenal_damage", 3, Operation.ADD_VALUE));

    private static final Map<UUID, Long> ADRENAL_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NEXT_REGEN = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_ABILITY_MASK = new ConcurrentHashMap<>();
    private static final int NV_TICKS = 400, NV_REFRESH_BELOW = 300;

    private ImplantEffects() {
    }

    // ---- queries (CpData, client mirrors) ----------------------------------------------------------------------

    private static boolean on(ServerPlayer player, Implant implant) {
        if (PossessionManager.isPossessing(player)) {
            return false;
        }
        return player.getData(ModAttachments.IMPLANT_DATA).active(implant, player.level().getGameTime());
    }

    public static float cpBonus(ServerPlayer player) {
        return (on(player, Implant.CP_BOOSTER) ? Implant.CP_BOOST : 0f)
                + org.academycraft.academycraft.contract.SchoolService.cpBonus(player); // theory courses
    }

    public static float overloadBonus(ServerPlayer player) {
        return (on(player, Implant.OVERLOAD_BUFFER) ? Implant.OVERLOAD_BOOST : 0f)
                + org.academycraft.academycraft.contract.SchoolService.overloadBonus(player); // theory courses
    }

    public static float cpRegenMultiplier(ServerPlayer player) {
        return (on(player, Implant.CALC_COPROCESSOR) ? 1f + Implant.CP_REGEN : 1f)
                * org.academycraft.academycraft.contract.DarkSideService.cpRegenMultiplier(player) // SCHOOL perk
                * org.academycraft.academycraft.contract.SchoolService.cpRegenMultiplier(player); // theory courses
    }

    /** Overload multiplier for Magnetism-path skills (Field Coil Arms). */
    public static float magnetismOverloadFactor(ServerPlayer player) {
        return on(player, Implant.FIELD_COIL_ARMS) ? 1f - Implant.MAGNETISM_OVERLOAD_CUT : 1f;
    }

    public static float overloadRecoveryMultiplier(ServerPlayer player) {
        return (on(player, Implant.NEURAL_ACCELERATOR) ? 1f + Implant.OVERLOAD_RECOVERY : 1f)
                * org.academycraft.academycraft.contract.SchoolService.overloadRecoveryMultiplier(player); // theory courses
    }

    // ---- tick --------------------------------------------------------------------------------------------------

    /** Re-applies everything now (after a surgery / disruption / admin command) instead of on the next half second. */
    public static void refresh(ServerPlayer player) {
        apply(player);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 10 == 0) {
            apply(player);
        }
    }

    private static void apply(ServerPlayer player) {
        ImplantData data = player.getData(ModAttachments.IMPLANT_DATA);
        long now = player.level().getGameTime();
        boolean possessing = PossessionManager.isPossessing(player);
        for (Boost b : BOOSTS) {
            set(player, b, !possessing && data.active(b.implant(), now), false);
        }
        set(player, SKELETON_HEALTH, data.has(Implant.REINFORCED_SKELETON), true);
        Long adrenal = ADRENAL_UNTIL.get(player.getUUID());
        boolean rush = !possessing && adrenal != null && now < adrenal && data.has(Implant.ADRENAL_GLAND);
        for (Boost b : ADRENAL) {
            set(player, b, rush, false);
        }
        if (adrenal != null && !rush) {
            ADRENAL_UNTIL.remove(player.getUUID());
        }
        if (possessing) {
            return;
        }
        if (data.active(Implant.NIGHT_OPTICS, now)) {
            MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
            if (nv == null || nv.getDuration() < NV_REFRESH_BELOW) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NV_TICKS, 0, true, false, false));
            }
        }
        if (data.active(Implant.REGEN_CELLS, now)) {
            long next = NEXT_REGEN.getOrDefault(player.getUUID(), 0L);
            if (now >= next && player.getFoodData().getFoodLevel() >= Implant.REGEN_MIN_FOOD && player.getHealth() < player.getMaxHealth()) {
                player.heal(1f);
                NEXT_REGEN.put(player.getUUID(), now + Implant.REGEN_INTERVAL);
            }
        }
        if (data.active(Implant.TOXIN_FILTER, now)) {
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.HUNGER);
            player.removeEffect(MobEffects.CONFUSION);
        }
        // Ability implants changed state (installed, removed, disrupted, back online): CpData re-derives its bonus.
        int mask = 0;
        for (Implant i : new Implant[]{Implant.CP_BOOSTER, Implant.OVERLOAD_BUFFER}) {
            if (data.active(i, now)) {
                mask |= 1 << i.ordinal();
            }
        }
        Integer last = LAST_ABILITY_MASK.put(player.getUUID(), mask);
        if (last == null || last != mask) {
            player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
        }
    }

    private static void set(ServerPlayer player, Boost b, boolean on, boolean permanent) {
        AttributeInstance inst = player.getAttribute(b.attribute());
        if (inst == null) {
            return;
        }
        boolean has = inst.hasModifier(b.id());
        if (on && !has) {
            AttributeModifier mod = new AttributeModifier(b.id(), b.amount(), b.op());
            if (permanent) {
                inst.addPermanentModifier(mod);
            } else {
                inst.addTransientModifier(mod);
            }
        } else if (!on && has) {
            inst.removeModifier(b.id());
            if (b.attribute() == Attributes.MAX_HEALTH && player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        }
    }

    // ---- events ------------------------------------------------------------------------------------------------

    /** Electric hits: abilities, lightning, robot energy bolts and stun batons (also the insulated suit's rule, armor.ArmorPerks). */
    public static boolean isElectric(DamageSource src) {
        if (src.is(ModDamageTypes.ELECTRIC) || src.is(DamageTypes.LIGHTNING_BOLT)) {
            return true;
        }
        if (src.getDirectEntity() instanceof org.academycraft.academycraft.entity.robot.EnergyBoltEntity) {
            return true;
        }
        var attacker = src.getEntity();
        return attacker != null && attacker == src.getDirectEntity()
                && (attacker instanceof org.academycraft.academycraft.entity.robot.RobotEntity
                || attacker instanceof org.academycraft.academycraft.entity.robot.CityRobotEntity);
    }

    /** LOWEST: after AIM / Ion Sheath -- a shock they nullify neither hurts more nor disrupts. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || PossessionManager.isPossessing(player)
                || event.getAmount() <= 0 || !isElectric(event.getSource())) {
            return;
        }
        ImplantData data = player.getData(ModAttachments.IMPLANT_DATA);
        int n = data.electronicCount();
        if (n == 0) {
            return;
        }
        float amount = event.getAmount() * (1f + Math.min(Implant.ELECTRIC_MAX, n * Implant.ELECTRIC_PER_IMPLANT));
        event.setAmount(amount);
        long now = player.level().getGameTime();
        if (amount >= Implant.DISRUPT_MIN_DAMAGE && !data.disrupted(now)
                && !org.academycraft.academycraft.armor.ArmorPerks.fullInsulation(player)) { // a full insulated suit shields implants
            data.setDisruptedUntil(now + Implant.DISRUPT_TICKS);
            player.syncData(ModAttachments.IMPLANT_DATA);
            player.displayClientMessage(Component.translatable("implant.academycraft.disrupted").withStyle(ChatFormatting.RED), true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6f, 1.8f);
            apply(player);
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        long now = player.level().getGameTime();
        ImplantData data = player.getData(ModAttachments.IMPLANT_DATA);
        if (!on(player, Implant.ADRENAL_GLAND) || now < data.adrenalReadyAt()
                || player.getHealth() > player.getMaxHealth() * Implant.ADRENAL_HEALTH) {
            return;
        }
        data.setAdrenalReadyAt(now + Implant.ADRENAL_COOLDOWN);
        ADRENAL_UNTIL.put(player.getUUID(), now + Implant.ADRENAL_TICKS);
        player.displayClientMessage(Component.translatable("implant.academycraft.adrenal").withStyle(ChatFormatting.GOLD), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 1.2f);
        apply(player);
    }

    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer player && on(player, Implant.TOXIN_FILTER)) {
            var effect = event.getEffectInstance().getEffect();
            if (effect.is(MobEffects.POISON) || effect.is(MobEffects.HUNGER) || effect.is(MobEffects.CONFUSION)) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        }
    }
}
