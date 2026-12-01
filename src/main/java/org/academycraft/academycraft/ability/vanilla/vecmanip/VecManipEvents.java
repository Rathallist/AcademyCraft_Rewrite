package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;

/**
 * Vector Manipulation effects (user design 2026-11-15). ALL tuning here.
 * <ul>
 *   <li>PASSIVE ANALYSIS: any hit actually taken analyses its kind (VecManip.HIT_GAIN), once Vector Analysis is learned.</li>
 *   <li>DEVIATION (toggle): a hit of a FULLY analysed kind is cancelled at HIGH priority -- before armour perks (LOW),
 *   implants and the enforcement floor (LOWEST) see it -- for {@link #DEVIATE_CP}/{@link #DEVIATE_OL} + per damage
 *   point (scaled by analysis like every cost). Can't pay -> Deviation breaks (off, message) and the hit lands.
 *   Upkeep {@link #DEVIATION_UPKEEP_CP} CP / second.</li>
 *   <li>TACTILE TELEKINESIS -- strength (toggle): own attribute modifiers (stack with potions): attack damage, attack
 *   knockback, safe fall distance (landing a super jump); upkeep {@link #TACTILE_UPKEEP_CP} CP / second. The super jump
 *   and dash are client input (client.VecManipClient) paid through {@link #onTactileMove}.</li>
 *   <li>Toggles switch off when the player can't pay, loses the skill/category, logs out or swaps bodies.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecManipEvents {

    public static final float DEVIATE_CP = 10f, DEVIATE_CP_PER_DAMAGE = 6f, DEVIATE_OL = 2f, DEVIATE_OL_PER_DAMAGE = 1f;
    public static final float DEVIATION_UPKEEP_CP = 4f, TACTILE_UPKEEP_CP = 3f;
    /** Tactile strength: attack damage (+ base, + per exp), knockback, safe fall distance (blocks). */
    public static final double TACTILE_DAMAGE = 4.0, TACTILE_DAMAGE_EXP = 4.0, TACTILE_KNOCKBACK = 2.0, TACTILE_SAFE_FALL = 8.0;
    /** Super jump / dash costs (charge 0..1 scales the super jump). */
    public static final float SUPER_JUMP_CP = 60f, SUPER_JUMP_CP_CHARGE = 120f, SUPER_JUMP_OL = 8f, SUPER_JUMP_OL_CHARGE = 20f;
    public static final float DASH_CP = 50f, DASH_OL = 8f;
    /** LIGHT exposure: gain per {@link #EXPOSURE_INTERVAL} ticks in bright open daylight; SOUND per explosion heard nearby. */
    public static final float LIGHT_EXPOSURE_GAIN = 0.01f, SOUND_EXPOSURE_GAIN = 0.03f;
    public static final int EXPOSURE_INTERVAL = 40;
    public static final double EXPLOSION_HEARING = 24;
    /** Heat mastery: burning lasts at most this many ticks. */
    public static final int HEAT_MASTERY_MAX_FIRE = 10;
    public static final ResourceLocation HEAT_MASTERY = id("heat_mastery");

    /** SPACE (folded Teleporter damage): cut by analysis x this (user: up to 75%); analysable from this level. */
    public static final float SPACE_MAX_CUT = 0.75f;
    public static final int SPACE_ANALYSIS_LEVEL = 5;

    /** Ticks after an Acceleration dash during which landing does no fall damage. */
    public static final int LANDING_WINDOW = 60;

    private static final ResourceLocation TACTILE_DAMAGE_ID = id("tactile_damage"), TACTILE_KB_ID = id("tactile_knockback"),
            TACTILE_FALL_ID = id("tactile_safe_fall");
    private static final Map<UUID, Long> LANDING_UNTIL = new HashMap<>();

    private VecManipEvents() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    public static void startLandingWindow(ServerPlayer player) {
        LANDING_UNTIL.put(player.getUUID(), player.level().getGameTime() + LANDING_WINDOW);
    }

    // ---- deviation (HIGH: before armour / implants / Subdue) ----------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) {
            return;
        }
        // Heat mastery (FIRE + HEAT fully analysed): frost can't touch you.
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FREEZE) && VecManip.learned(player, HEAT_MASTERY)) {
            event.setCanceled(true);
            return;
        }
        VectorKind kind = VectorKind.of(event.getSource());
        // Folded space (Dimension Folding's unblockable part): never deviated / redirected, only cut by analysis.
        if (kind == VectorKind.SPACE) {
            float cut = SPACE_MAX_CUT * VecManip.data(player).progress(VectorKind.SPACE);
            if (cut > 0) {
                event.setAmount(event.getAmount() * (1 - cut));
            }
            return;
        }
        // Dash landing: no fall damage.
        if (kind == VectorKind.FALL) {
            Long until = LANDING_UNTIL.get(player.getUUID());
            if (until != null && player.level().getGameTime() <= until) {
                event.setCanceled(true);
                LANDING_UNTIL.remove(player.getUUID());
                return;
            }
        }
        // Redirection (L3) first: with both toggles on, a hit is paid once.
        if (VecRedirection.tryRedirect(player, event.getSource(), event.getAmount(), kind)) {
            event.setCanceled(true);
            return;
        }
        VecManipData d = VecManip.data(player);
        if (kind == null || !d.deviation() || !d.fullyAnalysed(kind) || !VecManip.learned(player, VecManip.DEVIATION)) {
            return;
        }
        float dmg = event.getAmount();
        if (!VecManip.consume(player, DEVIATE_OL + DEVIATE_OL_PER_DAMAGE * dmg, DEVIATE_CP + DEVIATE_CP_PER_DAMAGE * dmg)) {
            d.setDeviation(false);
            player.syncData(ModAttachments.VECMANIP_DATA);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.deviation_broke").withStyle(ChatFormatting.RED), true);
            return; // the hit lands
        }
        event.setCanceled(true);
        var ability = player.getData(ModAttachments.ABILITY_DATA);
        var skill = org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory()).getSkills().stream()
                .filter(s -> s.getId().equals(VecManip.DEVIATION)).findFirst().orElse(null);
        if (skill != null) {
            ability.addSkillExp(skill, 0.003f);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
        if (player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(0.6), player.getZ(), 8, 0.4, 0.5, 0.4, 0.05);
            server.playSound(null, player.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_VEC_DEVIATION.get(),
                    SoundSource.PLAYERS, 0.5f, 1.0f);
        }
    }

    // ---- passive analysis (hits actually taken) ------------------------------------------------------------------

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0 && VecManip.learned(player, VecManip.ANALYSIS)) {
            VectorKind.Hit hit = VectorKind.classify(event.getSource());
            if (hit != null && hit.main() == VectorKind.SPACE
                    && player.getData(ModAttachments.ABILITY_DATA).getLevel() < SPACE_ANALYSIS_LEVEL) {
                hit = null; // folded space can only be analysed by a level-5 Accelerator
            }
            if (hit != null) {
                VecManip.analyse(player, hit.main(), VecManip.HIT_GAIN);
                if (hit.secondary() != null) {
                    VecManip.analyse(player, hit.secondary(), VecManip.HIT_GAIN * VecManip.SECONDARY_SHARE);
                }
            }
        }
    }

    // ---- toggles: upkeep, tactile modifiers, auto-off ------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        VecManipData d = VecManip.data(player);
        boolean changed = false;
        if (d.deviation() && !VecManip.learned(player, VecManip.DEVIATION)) {
            d.setDeviation(false);
            changed = true;
        }
        if (d.tactile() && !VecManip.learned(player, VecManip.TACTILE)) {
            d.setTactile(false);
            changed = true;
        }
        if (d.redirection() && !VecManip.learned(player, VecManip.REDIRECTION)) {
            d.setRedirection(false);
            changed = true;
        }
        if (player.tickCount % 20 == 0) {
            if (d.deviation() && !VecManip.consume(player, 0f, DEVIATION_UPKEEP_CP)) {
                d.setDeviation(false);
                changed = true;
                player.displayClientMessage(Component.translatable("vecmanip.academycraft.deviation_broke").withStyle(ChatFormatting.RED), true);
            }
            if (d.redirection() && !VecManip.consume(player, 0f, VecRedirection.UPKEEP_CP)) {
                d.setRedirection(false);
                changed = true;
                player.displayClientMessage(Component.translatable("vecmanip.academycraft.redirection_broke").withStyle(ChatFormatting.RED), true);
            }
            if (d.tactile() && !VecManip.consume(player, 0f, TACTILE_UPKEEP_CP)) {
                d.setTactile(false);
                changed = true;
                player.displayClientMessage(Component.translatable("vecmanip.academycraft.tactile_off").withStyle(ChatFormatting.GRAY), true);
            }
        }
        if (changed) {
            player.syncData(ModAttachments.VECMANIP_DATA);
        }
        VecRedirection.tickProjectiles(player);
        VecFlightTracker.tick(player);
        VecLink.tick(player);
        VecKinetic.tick(player);
        // Heat mastery: no freezing, burning dies out almost at once.
        if (VecManip.learned(player, HEAT_MASTERY)) {
            player.setTicksFrozen(0);
            if (player.getRemainingFireTicks() > HEAT_MASTERY_MAX_FIRE) {
                player.setRemainingFireTicks(HEAT_MASTERY_MAX_FIRE);
            }
        }
        // LIGHT exposure: bright open daylight slowly analyses light.
        if (player.tickCount % EXPOSURE_INTERVAL == 0 && VecManip.learned(player, VecManip.ANALYSIS)
                && player.level().isDay() && player.level().canSeeSky(player.blockPosition().above())
                && player.level().getMaxLocalRawBrightness(player.blockPosition().above()) >= 14) {
            VecManip.analyse(player, VectorKind.LIGHT, LIGHT_EXPOSURE_GAIN / (0.5f + 0.5f)); // fixed small gain
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(VecManip.TACTILE);
        boolean tactile = d.tactile();
        modifier(player, Attributes.ATTACK_DAMAGE, TACTILE_DAMAGE_ID, tactile, TACTILE_DAMAGE + TACTILE_DAMAGE_EXP * exp);
        modifier(player, Attributes.ATTACK_KNOCKBACK, TACTILE_KB_ID, tactile, TACTILE_KNOCKBACK);
        modifier(player, Attributes.SAFE_FALL_DISTANCE, TACTILE_FALL_ID, tactile, TACTILE_SAFE_FALL);
    }

    /** Own transient modifier present iff {@code on} (with the right amount) -- reconciled every tick. */
    private static void modifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, boolean on, double amount) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        AttributeModifier current = inst.getModifier(id);
        if (!on) {
            if (current != null) {
                inst.removeModifier(id);
            }
            return;
        }
        if (current == null || current.amount() != amount) {
            inst.removeModifier(id);
            inst.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** Client super jump / dash (Tactile on): pay for it; can't pay -> Tactile switches off. */
    public static void onTactileMove(ServerPlayer player, boolean superJump, float charge) {
        VecManipData d = VecManip.data(player);
        if (!d.tactile() || !VecManip.learned(player, VecManip.TACTILE)) {
            return;
        }
        float c = Math.max(0f, Math.min(1f, charge));
        boolean paid = superJump
                ? VecManip.consume(player, SUPER_JUMP_OL + SUPER_JUMP_OL_CHARGE * c, SUPER_JUMP_CP + SUPER_JUMP_CP_CHARGE * c)
                : VecManip.consume(player, DASH_OL, DASH_CP);
        if (!paid) {
            d.setTactile(false);
            player.syncData(ModAttachments.VECMANIP_DATA);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.tactile_off").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        player.fallDistance = 0;
        player.level().playSound(null, player.blockPosition(), superJump ? SoundEvents.BREEZE_JUMP : SoundEvents.BREEZE_SHOOT,
                SoundSource.PLAYERS, 0.8f, superJump ? 0.7f : 1.2f);
    }

    /** SOUND exposure: hearing an explosion nearby. */
    @SubscribeEvent
    public static void onExplosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Vec3c c = new Vec3c(event.getExplosion().center());
        for (net.minecraft.world.entity.player.Player p : event.getLevel().players()) {
            if (p instanceof ServerPlayer sp && sp.position().distanceTo(c.v()) <= EXPLOSION_HEARING && VecManip.learned(sp, VecManip.ANALYSIS)) {
                VecManip.analyse(sp, VectorKind.SOUND, SOUND_EXPOSURE_GAIN);
            }
        }
    }

    private record Vec3c(net.minecraft.world.phys.Vec3 v) {
    }

    /** Logout / body swap: toggles (and Flight) off (they're saved, so they'd come back on silently otherwise). */
    public static void stopToggles(ServerPlayer player) {
        VecManipData d = VecManip.data(player);
        if (d.deviation() || d.tactile() || d.redirection()) {
            d.setDeviation(false);
            d.setTactile(false);
            d.setRedirection(false);
            player.syncData(ModAttachments.VECMANIP_DATA);
        }
        VecFlightTracker.stop(player, false);
        VecTactileShoot.dropHeld(player);
        LANDING_UNTIL.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            stopToggles(player);
        }
    }
}
