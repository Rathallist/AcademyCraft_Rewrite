package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side driver for {@link RampageDressSkill} (and, later, Heavenly Garment via another
 * {@link Profile}). Same transient static-map toggle shape as {@link BodyStimulationTracker}.
 * <p>
 * <b>Buffs</b> -- all our own transient attribute modifiers (project rule: stack with potions), lerped by
 * skill exp: attack damage (x total), movement speed, jump strength, safe fall distance, block break
 * speed, attack knockback, knockback resistance, armor toughness. Plus the <b>dash</b>: double-tap a
 * movement key (client {@code RampageDashInput}, ported from the user's Fate addon Mana Burst dash) ->
 * {@link #requestDash}.
 * <p>
 * <b>Risk</b> (user: "both"), all {@code academycraft:overexertion} damage (bypasses armor, can kill),
 * softened by Ion Sheath ({@link IonSheathTracker#selfDamageFactor}):
 * <ul>
 *   <li><b>Muscle tearing</b> -- after a grace period, periodic self-damage; the interval shrinks and the
 *   damage grows the longer it stays on.</li>
 *   <li><b>Recoil</b> -- every melee hit landed hurts you for a fraction of the damage dealt, growing
 *   with time on.</li>
 * </ul>
 * Does NOT auto-shut off from the self-damage -- only when CP runs out / overloaded / death.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class RampageDressTracker {

    /** All the tunables of one rampage-type skill; values are {min exp, max exp} pairs. */
    public record Profile(String langKey, int effectKind,
                          float upfrontOverloadMin, float upfrontOverloadMax, float cpPerTickMin, float cpPerTickMax,
                          float cooldownMin, float cooldownMax,
                          float attackDamageMin, float attackDamageMax, float speedMin, float speedMax,
                          float jumpMin, float jumpMax, float safeFallMin, float safeFallMax,
                          float miningMin, float miningMax, float knockbackMin, float knockbackMax,
                          float kbResistMin, float kbResistMax, float toughnessMin, float toughnessMax,
                          float graceSecondsMin, float graceSecondsMax,
                          int tearIntervalStart, int tearIntervalMin, float tearDamageStart, float tearDamageMax,
                          float tearDamageGrowthPer15s,
                          float recoilBase, float recoilPerSecond, float recoilMax,
                          float dashStrengthMin, float dashStrengthMax, float dashCp, float dashOverload, int dashCooldown,
                          float expPerSecond, Extras extras) {

        /** Level 4. Sized for the L4 pool (3200 CP / 620 overload); body-electric low overload. */
        public static final Profile RAMPAGE_DRESS = new Profile("rampage_dress", BodyEffects.RAMPAGE,
                40f, 25f, 0.25f, 0.12f,
                400f, 200f,
                0.40f, 0.80f, 0.20f, 0.35f,
                0.10f, 0.20f, 3f, 6f,
                0.50f, 1.00f, 0.5f, 1.0f,
                0.30f, 0.60f, 2f, 4f,
                10f, 20f,
                60, 15, 1.0f, 4.0f,
                0.5f,
                0.10f, 0.004f, 0.50f,
                1.2f, 1.7f, 30f, 3f, 10,
                0.0015f, null);

        /**
         * Level 5 Heavenly Garment (user design 2026-11-13): the culmination of Body Stimulation + Ion Sheath
         * + Rampage Dress -- all their boosts, stronger, plus air dash, double jump and shockwave strikes;
         * more CP and much harder tearing after the grace period. Sized for the L5 pool (4200 CP / 700
         * overload): ~16 CP/s at first (~4 min of pool), before Ion protection costs.
         */
        public static final Profile HEAVENLY_GARMENT = new Profile("heavenly_garment", BodyEffects.HEAVENLY,
                60f, 40f, 0.8f, 0.5f,
                1200f, 600f,
                1.00f, 1.60f, 0.35f, 0.50f,
                0.20f, 0.30f, 6f, 10f,
                1.00f, 2.00f, 1.0f, 1.5f,
                0.60f, 0.90f, 4f, 8f,
                10f, 16f,
                40, 10, 2.0f, 8.0f,
                1.0f,
                0.10f, 0.005f, 0.50f,
                1.5f, 2.0f, 50f, 3f, 8,
                0.001f,
                new Extras(30f, 15f, 0.25f, 0.40f,
                        0.55f, 0.75f, 30f, 50f, 2f, 4f,
                        2, 0.55f, 0.7f,
                        0.30f, 0.50f, 3.0));
    }

    /**
     * Heavenly-Garment-only parts: Body Stimulation's regeneration (ticks per HP, needs food &gt; 6), hidden
     * night vision and attack speed; Ion Sheath's melee/projectile protection (reduction, CP per hit +
     * per point, attacker shock) -- applied by {@link IonSheathTracker} via {@link #heavenlyProtection};
     * air dashes per airtime; double jump velocity; shockwave strikes (fraction of melee damage dealt to
     * other enemies within {@code shockwaveRadius} of the target, as electric damage).
     */
    public record Extras(float regenIntervalMin, float regenIntervalMax, float attackSpeedMin, float attackSpeedMax,
                         float ionReductionMin, float ionReductionMax, float ionCpPerHit, float ionCpPerBlocked,
                         float shockMin, float shockMax,
                         int airDashes, float doubleJumpMin, float doubleJumpMax,
                         float shockwaveMin, float shockwaveMax, double shockwaveRadius) {
    }

    /** Ion-style protection parameters for an active Heavenly Garment (null otherwise). */
    public record Protection(float reduction, float cpPerHit, float cpPerBlocked, float shock,
                             org.academycraft.academycraft.ability.Skill skill) {
    }

    public static Protection heavenlyProtection(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || session.profile.extras() == null) {
            return null;
        }
        Extras x = session.profile.extras();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(session.skill.getId());
        return new Protection(Mth.lerp(exp, x.ionReductionMin(), x.ionReductionMax()), x.ionCpPerHit(), x.ionCpPerBlocked(),
                Mth.lerp(exp, x.shockMin(), x.shockMax()), session.skill);
    }

    private static final float EXP_PER_HIT = 0.0005f;

    private static final ResourceLocation M_DAMAGE = rl("rampage_attack_damage"), M_SPEED = rl("rampage_speed"),
            M_JUMP = rl("rampage_jump"), M_SAFE_FALL = rl("rampage_safe_fall"), M_MINING = rl("rampage_mining"),
            M_KNOCKBACK = rl("rampage_knockback"), M_KB_RESIST = rl("rampage_kb_resist"), M_TOUGHNESS = rl("rampage_toughness"),
            M_ATTACK_SPEED = rl("heavenly_attack_speed");

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final RampageDressSkill skill;
        final Profile profile;
        int ticks;
        int sinceTear;
        // NOT Long.MIN_VALUE: now - MIN_VALUE overflows negative and the cooldown check rejected every dash.
        long lastDash = -1_000_000L;
        int airDashesUsed;
        boolean doubleJumped;
        int sinceRegen;

        Session(RampageDressSkill skill, Profile profile) {
            this.skill = skill;
            this.profile = profile;
        }
    }

    private RampageDressTracker() {
    }

    /** Rampage Dress OR Heavenly Garment on. */
    public static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    /** {@code skill} specifically is the one on. */
    public static boolean isActive(UUID playerId, RampageDressSkill skill) {
        Session session = ACTIVE.get(playerId);
        return session != null && session.skill == skill;
    }

    public static boolean isHeavenly(UUID playerId) {
        Session session = ACTIVE.get(playerId);
        return session != null && session.profile.extras() != null;
    }

    static void start(ServerPlayer player, RampageDressSkill skill, Profile p) {
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, p.upfrontOverloadMin(), p.upfrontOverloadMax()), 0f)) {
            return;
        }
        ACTIVE.put(player.getUUID(), new Session(skill, p));
        applyModifiers(player, p, exp);
        BodyEffects.setActive(player, p.effectKind(), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_STRONG.get(),
                SoundSource.PLAYERS, 0.5f, 1.4f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode." + p.langKey() + "_on"), true);
    }

    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        clearEffects(player, session.profile);
        ResourceLocation id = session.skill.getId();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(id);
        int cooldownTicks = Math.round(Mth.lerp(exp, session.profile.cooldownMin(), session.profile.cooldownMax()));
        CooldownTracker.setCooldown(player.getUUID(), id, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode." + session.profile.langKey() + "_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        Profile p = session.profile;
        if (!player.isAlive() || player.isSpectator()) {
            onLogout(player);
            return;
        }
        session.ticks++;
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(session.skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, Mth.lerp(exp, p.cpPerTickMin(), p.cpPerTickMax())) || cpData.isOverloaded()) {
            stop(player);
            return;
        }
        if (session.ticks % 20 == 0) {
            applyModifiers(player, p, exp);
            data.addSkillExp(session.skill, p.expPerSecond());
            player.syncData(ModAttachments.ABILITY_DATA);
        }
        if (session.ticks % BodyEffects.RESYNC_TICKS == 0) {
            BodyEffects.setActive(player, p.effectKind(), true);
        }
        if (player.onGround()) {
            session.airDashesUsed = 0;
            session.doubleJumped = false;
        }
        Extras x = p.extras();
        if (x != null) {
            BodyStimulationTracker.refreshHiddenNightVision(player);
            if (player.getFoodData().getFoodLevel() > 6) {
                if (++session.sinceRegen >= Math.round(Mth.lerp(exp, x.regenIntervalMin(), x.regenIntervalMax()))) {
                    session.sinceRegen = 0;
                    if (player.getHealth() < player.getMaxHealth()) {
                        player.heal(1.0f);
                    }
                }
            } else {
                session.sinceRegen = 0;
            }
        }

        // Muscle tearing after the grace period.
        float grace = Mth.lerp(exp, p.graceSecondsMin(), p.graceSecondsMax());
        float past = session.ticks / 20f - grace;
        if (past < 0) {
            return;
        }
        if (past < 0.05f) {
            player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode." + p.langKey() + "_strain")
                    .withStyle(net.minecraft.ChatFormatting.RED), false);
        }
        session.sinceTear++;
        int interval = Math.max(p.tearIntervalMin(), p.tearIntervalStart() - 2 * (int) past);
        if (session.sinceTear >= interval) {
            session.sinceTear = 0;
            float damage = Math.min(p.tearDamageMax(), p.tearDamageStart() + (past / 15f) * p.tearDamageGrowthPer15s());
            selfHurt(player, damage);
        }
    }

    /** Self-damage of the overexertion type, softened by Ion Sheath; ignores the hurt cooldown. */
    private static void selfHurt(ServerPlayer player, float damage) {
        player.invulnerableTime = 0;
        player.hurt(ModDamageTypes.overexertion(player), damage * IonSheathTracker.selfDamageFactor(player));
    }

    /** Recoil: hurting something in melee while rampaging tears your own muscles a little. */
    @SubscribeEvent
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getSource().getDirectEntity() != player
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getEntity() == player) {
            return;
        }
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || event.getNewDamage() <= 0f) {
            return;
        }
        Profile p = session.profile;
        float fraction = Math.min(p.recoilMax(), p.recoilBase() + p.recoilPerSecond() * session.ticks / 20f);
        float recoil = event.getNewDamage() * fraction * IonSheathTracker.selfDamageFactor(player);
        if (recoil > 0.05f) {
            player.hurt(ModDamageTypes.overexertion(player), recoil);
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        data.addSkillExp(session.skill, EXP_PER_HIT);

        // Heavenly Garment shockwave: the blow's current spreads to other enemies around the target.
        Extras x = p.extras();
        if (x != null && player.level() instanceof net.minecraft.server.level.ServerLevel level) {
            net.minecraft.world.entity.LivingEntity target = event.getEntity();
            float exp = data.getSkillExp(session.skill.getId());
            float wave = event.getNewDamage() * Mth.lerp(exp, x.shockwaveMin(), x.shockwaveMax());
            net.minecraft.world.phys.Vec3 origin = target.position().add(0, target.getBbHeight() * 0.5, 0);
            for (net.minecraft.world.entity.LivingEntity other : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    target.getBoundingBox().inflate(x.shockwaveRadius()),
                    e -> e != player && e != target && e.isAlive() && !player.isAlliedTo(e) && !e.isAlliedTo(player)
                            && !(e instanceof net.minecraft.world.entity.TamableAnimal t && player.getUUID().equals(t.getOwnerUUID()))
                            && !(e instanceof net.minecraft.world.entity.player.Player) )) {
                net.minecraft.world.phys.Vec3 to = other.position().add(0, other.getBbHeight() * 0.5, 0);
                net.minecraft.world.phys.Vec3 dir = to.subtract(origin);
                level.addFreshEntity(org.academycraft.academycraft.entity.ArcEffectEntity.spawn(level, origin, dir, (float) dir.length()));
                other.hurt(ModDamageTypes.electric(player), wave);
            }
            level.playSound(null, origin.x, origin.y, origin.z, ModSounds.EM_ARC_STRONG.get(), SoundSource.PLAYERS, 0.4f, 1.5f);
        }
    }

    public static final int DOUBLE_JUMP = 4;

    /**
     * Dash request from the client's double-tap detection; {@code direction}: 0 fwd, 1 back, 2 left, 3 right,
     * or {@link #DOUBLE_JUMP} (Heavenly Garment, jump pressed mid-air). Rampage Dress dashes only on the
     * ground; Heavenly Garment also gets {@code airDashes} mid-air dashes and one double jump per airtime.
     */
    public static void requestDash(ServerPlayer player, int direction) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || direction < 0 || direction > DOUBLE_JUMP) {
            return;
        }
        Profile p = session.profile;
        Extras x = p.extras();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(session.skill.getId());
        if (direction == DOUBLE_JUMP) {
            if (x == null || player.onGround() || session.doubleJumped) {
                return;
            }
            if (!player.getData(ModAttachments.CP_DATA).consume(player, p.dashOverload(), p.dashCp() * 0.5f)) {
                return;
            }
            session.doubleJumped = true;
            net.minecraft.world.phys.Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, Mth.lerp(exp, x.doubleJumpMin(), x.doubleJumpMax()), v.z);
            player.hurtMarked = true;
            player.resetFallDistance();
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                    SoundSource.PLAYERS, 0.6f, 1.4f);
            BodyEffects.burst(player, p.effectKind(), 0, 0);
            return;
        }
        boolean airborne = !player.onGround();
        if (airborne && (x == null || session.airDashesUsed >= x.airDashes())) {
            return;
        }
        long now = player.level().getGameTime();
        if (now - session.lastDash < p.dashCooldown()) {
            return;
        }
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, p.dashOverload(), p.dashCp())) {
            return;
        }
        session.lastDash = now;
        if (airborne) {
            session.airDashesUsed++;
        }
        double strength = Mth.lerp(exp, p.dashStrengthMin(), p.dashStrengthMax());
        // Same facing math as the Fate addon's Mana Burst dash (right = (-cos, -sin)).
        double rad = Math.toRadians(player.getYRot());
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        double rx = -Math.cos(rad), rz = -Math.sin(rad);
        double dx = switch (direction) {
            case 0 -> fx;
            case 1 -> -fx;
            case 2 -> -rx;
            default -> rx;
        };
        double dz = switch (direction) {
            case 0 -> fz;
            case 1 -> -fz;
            case 2 -> -rz;
            default -> rz;
        };
        player.setDeltaMovement(player.getDeltaMovement().add(dx * strength, 0.1, dz * strength));
        player.hurtMarked = true;
        player.resetFallDistance();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1,
                SoundSource.PLAYERS, 0.6f, 1.6f);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.6f, 1.2f);
        // Arcs kicked out behind, opposite the dash.
        BodyEffects.burst(player, p.effectKind(), -dx, -dz);
    }

    private static void applyModifiers(ServerPlayer player, Profile p, float exp) {
        modify(player, Attributes.ATTACK_DAMAGE, M_DAMAGE, Mth.lerp(exp, p.attackDamageMin(), p.attackDamageMax()), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(player, Attributes.MOVEMENT_SPEED, M_SPEED, Mth.lerp(exp, p.speedMin(), p.speedMax()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(player, Attributes.JUMP_STRENGTH, M_JUMP, Mth.lerp(exp, p.jumpMin(), p.jumpMax()), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.SAFE_FALL_DISTANCE, M_SAFE_FALL, Mth.lerp(exp, p.safeFallMin(), p.safeFallMax()), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.BLOCK_BREAK_SPEED, M_MINING, Mth.lerp(exp, p.miningMin(), p.miningMax()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(player, Attributes.ATTACK_KNOCKBACK, M_KNOCKBACK, Mth.lerp(exp, p.knockbackMin(), p.knockbackMax()), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.KNOCKBACK_RESISTANCE, M_KB_RESIST, Mth.lerp(exp, p.kbResistMin(), p.kbResistMax()), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.ARMOR_TOUGHNESS, M_TOUGHNESS, Mth.lerp(exp, p.toughnessMin(), p.toughnessMax()), AttributeModifier.Operation.ADD_VALUE);
        if (p.extras() != null) {
            modify(player, Attributes.ATTACK_SPEED, M_ATTACK_SPEED,
                    Mth.lerp(exp, p.extras().attackSpeedMin(), p.extras().attackSpeedMax()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
    }

    private static void modify(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst != null) {
            inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
        }
    }

    private static void clearEffects(ServerPlayer player, Profile p) {
        BodyEffects.setActive(player, p.effectKind(), false);
        List<Map.Entry<Holder<Attribute>, ResourceLocation>> all = List.of(
                Map.entry(Attributes.ATTACK_DAMAGE, M_DAMAGE), Map.entry(Attributes.MOVEMENT_SPEED, M_SPEED),
                Map.entry(Attributes.JUMP_STRENGTH, M_JUMP), Map.entry(Attributes.SAFE_FALL_DISTANCE, M_SAFE_FALL),
                Map.entry(Attributes.BLOCK_BREAK_SPEED, M_MINING), Map.entry(Attributes.ATTACK_KNOCKBACK, M_KNOCKBACK),
                Map.entry(Attributes.KNOCKBACK_RESISTANCE, M_KB_RESIST), Map.entry(Attributes.ARMOR_TOUGHNESS, M_TOUGHNESS),
                Map.entry(Attributes.ATTACK_SPEED, M_ATTACK_SPEED));
        if (p.extras() != null) {
            BodyStimulationTracker.clearHiddenNightVision(player);
        }
        for (Map.Entry<Holder<Attribute>, ResourceLocation> e : all) {
            AttributeInstance inst = player.getAttribute(e.getKey());
            if (inst != null) {
                inst.removeModifier(e.getValue());
            }
        }
    }

    public static void onLogout(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session != null) {
            clearEffects(player, session.profile);
        }
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }
}
