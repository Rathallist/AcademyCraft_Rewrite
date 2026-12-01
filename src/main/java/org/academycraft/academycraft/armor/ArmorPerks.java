package org.academycraft.academycraft.armor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.city.CityTuning;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.implant.ImplantEffects;

/**
 * Phase 6b armour perks (numbers in {@link ArmorSet}). Protection perks work for ANY living wearer (players, clones,
 * NPCs) -- the original design wants gear usable by clones. Judgment duty perks are for players.
 * <ul>
 *   <li>Riot set: less bullet / projectile damage per piece.</li>
 *   <li>Insulated suit: less electric damage per piece (same "electric" rule as implants:
 *   {@link ImplantEffects#isElectric}); runs at LOW, before the implant weakness (LOWEST) and the enforcement floor
 *   (Subdue, LOWEST), so a suit still lets robots / stun guns subdue you. A full suit stops implant disruption and
 *   shortens taser stuns ({@link #stunFactor}).</li>
 *   <li>Judgment ON DUTY = Judgment member with an armband pinned on the worn chestplate: assaulting them in a working
 *   city is the ASSAULT_OFFICER crime (the officer witnesses it) and security robots / Anti-Skill / Judgment NPCs
 *   respond; cameras don't film their block breaking / ability use (city machines excluded); members-only gates open. Wearing the armband
 *   WITHOUT being a member is IMPERSONATION (witnessed, repeated while you keep it on).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ArmorPerks {

    private static final int IMPERSONATION_CHECK = 40;
    /** Impersonation counts at most once per this many ticks (30 s) while you're seen wearing the armband. */
    public static final int IMPERSONATION_COOLDOWN = 600;
    private static final java.util.Map<java.util.UUID, Long> LAST_IMPERSONATION = new java.util.HashMap<>();

    private ArmorPerks() {
    }

    // ---- queries -----------------------------------------------------------------------------------------------

    public static int pieces(LivingEntity e, ArmorSet set) {
        int n = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (e.getItemBySlot(slot).getItem() instanceof GearArmorItem g && g.set == set) {
                n++;
            }
        }
        return n;
    }

    public static boolean fullInsulation(LivingEntity e) {
        return pieces(e, ArmorSet.INSULATED) >= 4;
    }

    /** Taser slow/weakness duration multiplier for this target. */
    public static float stunFactor(LivingEntity e) {
        return fullInsulation(e) ? ArmorSet.INSULATED_STUN_FACTOR : 1f;
    }

    public static boolean wearsArmband(LivingEntity e) {
        ItemStack chest = e.getItemBySlot(EquipmentSlot.CHEST);
        return ArmorItems.hasArmband(chest);
    }

    /** Judgment member wearing the armband. */
    public static boolean onDuty(Player p) {
        return wearsArmband(p) && p.getData(ModAttachments.AFFILIATION_DATA).isMember(Affiliation.JUDGMENT);
    }

    /** Members-only gates: Program members, and Judgment on duty (authority). */
    public static boolean gateAccess(Player p) {
        return p.getData(ModAttachments.AFFILIATION_DATA).hasProgramAccess() || onDuty(p);
    }

    // ---- events ------------------------------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0) {
            return;
        }
        DamageSource src = event.getSource();
        int riot = pieces(target, ArmorSet.RIOT);
        if (riot > 0) {
            if (src.is(ModDamageTypes.BULLET) || src.is(DamageTypeTags.IS_PROJECTILE)) {
                event.setAmount(event.getAmount() * (1f - riot * ArmorSet.RIOT_BULLET_PER_PIECE));
            } else if (src.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK) || src.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                    || src.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO)) {
                event.setAmount(event.getAmount() * (1f - riot * ArmorSet.RIOT_MELEE_PER_PIECE));
            }
        }
        if (ImplantEffects.isElectric(src)) {
            int n = pieces(target, ArmorSet.INSULATED);
            if (n > 0) {
                boolean pure = src.is(ModDamageTypes.ELECTRIC) || src.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT);
                float per = ArmorSet.INSULATED_ELECTRIC_PER_PIECE * (pure ? 1f : ArmorSet.INSULATED_MIXED_FACTOR);
                event.setAmount(event.getAmount() * (1f - n * per));
            }
        }
        if (target instanceof ServerPlayer officer && onDuty(officer)) {
            officerAssaulted(officer, src);
        }
    }

    private static void officerAssaulted(ServerPlayer officer, DamageSource src) {
        if (!(src.getEntity() instanceof LivingEntity attacker) || attacker == officer
                || attacker instanceof org.academycraft.academycraft.entity.npc.CityNpcEntity
                || attacker instanceof org.academycraft.academycraft.entity.robot.CityRobotEntity
                || !CityZones.inWorkingCity(officer.serverLevel(), officer.blockPosition())) {
            return;
        }
        Player culprit = CityCrimes.culprit(attacker);
        if (culprit == officer) {
            return; // your own clone / arrow
        }
        org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity.alertNearby(officer, attacker);
        if (culprit != null) {
            CityCrimes.report(culprit, attacker, CityCrimes.Crime.ASSAULT_OFFICER, officer.blockPosition(),
                    CityTuning.ASSAULT_OFFICER, officer, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % IMPERSONATION_CHECK != 0
                || !wearsArmband(player) || player.getData(ModAttachments.AFFILIATION_DATA).isMember(Affiliation.JUDGMENT)) {
            return;
        }
        // Impersonating an officer: counted (own 30 s cooldown) when a guard / camera / enforcer sees you in a working city.
        long now = player.level().getGameTime();
        Long last = LAST_IMPERSONATION.get(player.getUUID());
        if (last != null && now - last < IMPERSONATION_COOLDOWN) {
            return;
        }
        if (CityCrimes.report(player, CityCrimes.Crime.IMPERSONATION, player.blockPosition(), CityTuning.IMPERSONATION, null, false)) {
            LAST_IMPERSONATION.put(player.getUUID(), now);
        }
    }

    /** A pinned armband shows on the chestplate's tooltip (so a player who left Judgment sees why they're flagged). */
    @SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (ArmorItems.hasArmband(event.getItemStack())) {
            event.getToolTip().add(1, net.minecraft.network.chat.Component.translatable("item.academycraft.armband_pinned")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        }
    }
}
