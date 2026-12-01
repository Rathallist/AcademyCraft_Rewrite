package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.CoinThrowEntity;
import org.academycraft.academycraft.entity.RailgunBeamEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Magnetism path, level 5. Ported from {@code reference/AcademyCraft-original/.../electromaster/
 * skill/Railgun.scala} + {@code util/RangedRayDamage.java}: fires a real block-destroying beam that
 * damages every living entity it sweeps past, falling off with lateral distance from the beam's
 * centerline.
 * <p>
 * Costs {@code overload lerp(exp, 900, 650)} / {@code CP lerp(exp, 80, 180)} -- charged only once the
 * iron-ammo check below passes, same as the original only spending resources on a real attempt.
 * Deliberately NOT the original's own numbers: real user direction (2026-08-14) is that Magnetism-
 * path skills manipulate physical ammo/tools (iron ingots here, magnetic force generally) rather than
 * drawing on the caster's own concentration the way Electrokinetic/Body Electric skills do, so they
 * should cost less CP and more overload than a comparable-weight skill from another path -- a
 * path-wide rule for whichever future Magnetism skills get implemented next, not just this one.
 * Against this port's level-5 CP/overload pool ({@code CpData.INIT_CP[5]}=4200,
 * {@code INIT_OVERLOAD[5]}=700): the CP cost is trivial, but the overload cost alone
 * (650-900) meets or exceeds the pool at low-to-mid mastery -- railgun is this port's one skill
 * deliberately sized to overload the caster from a single use, per the same user direction's carve-out
 * that only a level-5 skill should be able to do that (see {@code CpData}'s own derivation comment).
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li><b>Ammo</b> (ported 2026-11-11): iron ingot / iron block in the main hand, OR the original's
 *   coin-toss QTE -- toss a Coin, then press Railgun while it's falling back down (toss progress
 *   &ge; {@link #COIN_QTE_MIN_PROGRESS}; the original used 0.7, widened slightly here since the
 *   window is only a few ticks). The coin is checked first, since your hand holds coins when you toss.
 *   Early presses do nothing (the original voided the QTE instead) so you can retry.</li>
 *   <li><b>Beam visual</b> ported from {@code EntityRailgunFX} -- see {@link RailgunBeamEntity}.</li>
 *   <li><b>No reflect mechanic</b> (the original's {@code ctx.attackReflect} secondary-ray bounce
 *   off certain entities) -- still deferred.</li>
 *   <li>Lateral falloff is a straight linear 1.0→0.0 across {@link #LATERAL_RADIUS}, not the
 *   original's exact 1.0x-at-0/0.2x-at-50 curve (that curve's units weren't confirmed against the
 *   real source in this pass) -- a documented approximation, not a verified number.</li>
 *   <li>Beam travel is capped at {@link #MAX_RANGE} (64 blocks) -- the original's actual max travel
 *   distance wasn't given in the source excerpt reviewed for this pass; picked as a generous but
 *   bounded "railgun" range.</li>
 * </ul>
 */
public final class RailgunSkill extends Skill {

    private static final double MAX_RANGE = 64;
    private static final double LATERAL_RADIUS = 2;
    // Tunnel shape -- the original RangedRayDamage's range=2 disk sampled every 0.9 blocks.
    private static final double TUNNEL_RADIUS = 2;
    /** The tunnel is centred on the body (eye minus this), not the eye, so it doesn't mostly carve air overhead. */
    private static final double TUNNEL_CENTER_DROP = 0.7;
    private static final double COIN_QTE_MIN_PROGRESS = 0.6;
    private static final double COIN_SEARCH_RADIUS = 3, COIN_SEARCH_HEIGHT = 16;

    public RailgunSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        ResourceLocation skillId = getId();
        ServerLevel level = (ServerLevel) player.level();
        long gameTime = level.getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), skillId, gameTime)) {
            return true;
        }

        CoinThrowEntity coin = findCatchableCoin(player);
        ItemStack ammo = player.getMainHandItem();
        boolean ironAmmo = ammo.is(Items.IRON_INGOT) || ammo.is(Items.IRON_BLOCK);
        if (coin == null && !ironAmmo) {
            if (!hasCoinInFlight(player)) {
                player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.no_railgun_ammo"), true);
            }
            return true;
        }

        float exp = data.getSkillExp(skillId);
        float damage = Mth.lerp(exp, 60f, 110f);
        float energyBudget = Mth.lerp(exp, 900f, 2000f);
        int cooldownTicks = Math.round(Mth.lerp(exp, 300f, 160f));

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, 900f, 650f), Mth.lerp(exp, 80f, 180f))) {
            return true;
        }

        if (coin != null) {
            coin.consumeAsAmmo();
        } else if (!player.isCreative()) {
            ammo.shrink(1);
        }

        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0f);
        double stopDistance = fireBeam(level, player, eye.add(0, -TUNNEL_CENTER_DROP, 0), dir, energyBudget);
        RailgunBeamEntity.spawn(level, player, eye, dir, (float) stopDistance);

        List<LivingEntity> swept = level.getEntitiesOfClass(LivingEntity.class,
                new AABB(eye, eye.add(dir.scale(stopDistance))).inflate(LATERAL_RADIUS),
                e -> e != player && e.isAlive());
        boolean hitAny = false;
        for (LivingEntity victim : swept) {
            double t = Mth.clamp(victim.position().subtract(eye).dot(dir), 0, stopDistance);
            Vec3 closest = eye.add(dir.scale(t));
            double lateral = victim.position().distanceTo(closest);
            if (lateral > LATERAL_RADIUS) {
                continue;
            }
            float falloff = (float) (1.0 - lateral / LATERAL_RADIUS);
            victim.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), damage * falloff);
            hitAny = true;
        }

        if (hitAny) {
            data.addSkillExp(this, Mth.lerp(exp, 0.006f, 0.009f));
            player.syncData(ModAttachments.ABILITY_DATA);
        }

        CooldownTracker.setCooldown(player.getUUID(), skillId, gameTime, cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));
        // The original's own "em.railgun" sound, plus a low thunder crack for weight.
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.EM_RAILGUN.get(), SoundSource.PLAYERS, 1.5f, 1.0f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.5f, 1.4f);

        return true;
    }

    /** The player's own airborne coin that is far enough into its fall to be caught, if any. */
    private static CoinThrowEntity findCatchableCoin(ServerPlayer player) {
        CoinThrowEntity best = null;
        for (CoinThrowEntity coin : coinsInFlight(player)) {
            double progress = coin.getProgress();
            if (progress >= COIN_QTE_MIN_PROGRESS && (best == null || progress > best.getProgress())) {
                best = coin;
            }
        }
        return best;
    }

    private static boolean hasCoinInFlight(ServerPlayer player) {
        return !coinsInFlight(player).isEmpty();
    }

    private static List<CoinThrowEntity> coinsInFlight(ServerPlayer player) {
        return player.level().getEntitiesOfClass(CoinThrowEntity.class,
                player.getBoundingBox().inflate(COIN_SEARCH_RADIUS, COIN_SEARCH_HEIGHT, COIN_SEARCH_RADIUS),
                c -> c.isInFlightFor(player));
    }

    /** The original RangedRayDamage tunnel (now shared: {@link org.academycraft.academycraft.ability.RayTunnel}). */
    private static double fireBeam(ServerLevel level, ServerPlayer player, Vec3 center, Vec3 dir, float energyBudget) {
        return org.academycraft.academycraft.ability.RayTunnel.carve(level, player, center, dir, TUNNEL_RADIUS, MAX_RANGE, energyBudget);
    }
}
