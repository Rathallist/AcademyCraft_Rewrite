package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.entity.RippleMarkEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Electrokinetic path, level 3. Ported from {@code reference/AcademyCraft-original/.../electromaster/
 * skill/ThunderClap.scala}: this port's first "hold to charge, release to fire" skill, using the new
 * generic {@link org.academycraft.academycraft.ability.ChannelTracker} lifecycle instead of a single
 * press (see that class + {@link Skill#isChanneled}'s own docs for how the plumbing works).
 * <p>
 * Hold the bound key for at least {@link #MIN_TICKS} (2s) for the strike to land at all; releasing
 * (or hitting the {@link #MAX_TICKS} (3s) cap while still held) resolves it -- damage/cooldown scale
 * with both skill exp and how long it was actually charged, matching the original's lerp curves.
 * <p>
 * The original's crackling "electricity around the caster" while charging ({@code EntitySurroundArc}
 * with {@code ArcType.BOLD}) is real here too, via {@link ArcEffectEntity#spawnSurround} (same
 * entity/renderer every other Electrokinetic skill reuses, see that method's own doc).
 * <p>
 * Costs {@code overload lerp(exp, 390, 252)} paid once up front in {@link #onChannelStart} (aborts
 * the whole session if unaffordable, same as the cooldown gate), then {@code CP lerp(exp, 25, 18)}
 * drained every tick in {@link #onChannelTick} -- a failed per-tick drain ends the channel
 * immediately (same path as hitting {@link #MAX_TICKS}), which naturally reproduces the original's
 * "ran out of CP mid-charge, no strike" outcome whenever that happens before {@link #MIN_TICKS}.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li>The original's dynamic strike-point marker is real too -- {@link RippleMarkEntity}, a direct
 *   port of {@code EntityRippleMark}/{@code RippleMarkRender} (same real {@code effects/ripple.png}
 *   texture and 3-staggered-ring cycle), spawned once in {@link #onChannelStart} and repositioned
 *   every tick to the live raytraced aim point rather than the original's client-driven aim-follow.
 *   The final strike in {@link #onChannelEnd} still does its own independent raytrace at resolution
 *   time (wherever you're looking the instant you release/cap), which is what the marker was
 *   already tracking up to that point anyway.</li>
 *   <li>The original's client-side walk-speed slow-down (a capability tweak) is approximated with a
 *   real server {@link MobEffectInstance} Slowness application, refreshed every channel tick --
 *   visible to other players too, unlike the original's local-only capability hack.</li>
 *   <li>The lightning bolt is spawned {@code setVisualOnly(true)}, matching the original's own
 *   {@code effectOnly=true} constructor argument -- damage comes entirely from the explicit AOE loop
 *   below, not from the bolt entity itself.</li>
 * </ul>
 */
public final class ThunderClapSkill extends Skill {

    private static final int MIN_TICKS = 40;
    private static final int MAX_TICKS = 60;
    private static final double STRIKE_RANGE = 40;
    private static final int EFFECT_INTERVAL_TICKS = 4;
    private static final int EFFECT_COUNT = 2;

    // Per-player active marker, same "plain static map keyed by UUID" convention as
    // CooldownTracker/ChannelTracker -- one RippleMarkEntity instance spans a whole channel
    // session (spawned in onChannelStart, moved in onChannelTick, discarded in onChannelEnd), not
    // respawned every tick like ArcEffectEntity's fire-and-forget zaps.
    private static final Map<UUID, RippleMarkEntity> ACTIVE_MARKERS = new ConcurrentHashMap<>();

    public ThunderClapSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, 390f, 252f), 0f)) {
            return false;
        }
        RippleMarkEntity marker = RippleMarkEntity.spawn(player.level(), RaytraceHelper.trace(player, STRIKE_RANGE).getLocation());
        player.level().addFreshEntity(marker);
        ACTIVE_MARKERS.put(player.getUUID(), marker);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, Mth.lerp(exp, 25f, 18f))) {
            return false;
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 2, false, false));
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
        }
        RippleMarkEntity marker = ACTIVE_MARKERS.get(player.getUUID());
        if (marker != null && marker.isAlive()) {
            marker.refresh(RaytraceHelper.trace(player, STRIKE_RANGE).getLocation());
        }
        return elapsedTicks < MAX_TICKS;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        RippleMarkEntity marker = ACTIVE_MARKERS.remove(player.getUUID());
        if (marker != null) {
            marker.discard();
        }

        if (elapsedTicks < MIN_TICKS) {
            // Released too early -- matches the original's terminate()-without-strike; no cooldown
            // or exp either, this attempt simply didn't happen.
            return;
        }

        ResourceLocation skillId = getId();
        Level level = player.level();
        float exp = data.getSkillExp(skillId);

        float damage = Mth.lerp(exp, 36f, 72f) * Mth.lerp(Mth.clamp((elapsedTicks - 40f) / 60f, 0f, 1f), 1.0f, 1.2f);
        float range = Mth.lerp(exp, 15f, 30f);
        int cooldownTicks = Math.round(elapsedTicks * Mth.lerp(exp, 10f, 6f));

        HitResult result = RaytraceHelper.trace(player, STRIKE_RANGE);
        Vec3 hit = result.getLocation();

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(hit);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }

        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, new AABB(hit, hit).inflate(range),
                e -> e != player && e.isAlive());
        for (LivingEntity victim : victims) {
            victim.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), damage);
        }

        data.addSkillExp(this, 0.003f);
        player.syncData(ModAttachments.ABILITY_DATA);

        CooldownTracker.setCooldown(player.getUUID(), skillId, level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));
    }
}
