package org.academycraft.academycraft.ability.vanilla.meltdowner;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.entity.MdBallEntity;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.entity.MdShieldEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.particle.ModParticles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Meltdowner shared helpers (user rework 2026-11-18, see {@code MeltdownerSkills}): skill ids, costs, the electron
 * damage every Meltdowner attack deals ({@link ModDamageTypes#ELECTRON}), ray traces, cooldowns, motes.
 * <p>
 * Project rules carried by every Meltdowner attack (user design): an attack ALWAYS needs a little charge before it can
 * be fired (all attacks are channeled skills with a minimum hold), and fires in ONE direction (where you look) unless
 * a silicon tool scatters it (Silicon Burn).
 */
public final class Meltdowner {

    public static ResourceLocation skillId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    public static final ResourceLocation ELECTRON_BOMB = skillId("electron_bomb");
    public static final ResourceLocation PARTICLE_WAVE_CANNON = skillId("particle_wave_cannon");
    public static final ResourceLocation LIGHT_SHIELD = skillId("light_shield");
    public static final ResourceLocation MULTI_ELECTRON_ASSAULT = skillId("multi_electron_assault");
    public static final ResourceLocation SILICON_BURN = skillId("silicon_burn");
    public static final ResourceLocation ROCKET_ENGINE = skillId("rocket_engine");
    public static final ResourceLocation ELECTRON_FIELD = skillId("electron_field");
    public static final ResourceLocation ELECTRON_BODY = skillId("electron_body_constitution");
    public static final ResourceLocation UNSTABLE_STATE = skillId("unstable_state");
    public static final ResourceLocation MELTDOWNER = skillId("meltdowner");
    public static final ResourceLocation HARD_CONSTRUCT = skillId("hard_electron_construct");

    /** Things a Meltdowner ray never stops on: the caster, other electron effects, spectators. */
    public static final Predicate<Entity> NOT_EFFECT = e -> !(e instanceof MdBallEntity) && !(e instanceof MdRayEntity)
            && !(e instanceof MdShieldEntity) && !(e instanceof org.academycraft.academycraft.entity.SilbarnEntity) && !e.isSpectator();

    private Meltdowner() {
    }

    public static boolean consume(ServerPlayer player, float overload, float cp) {
        return player.getData(ModAttachments.CP_DATA).consume(player, overload, cp);
    }

    /** Electron damage from {@code caster} (direct = the caster: the ray is instantaneous). */
    public static boolean attack(ServerPlayer caster, Entity target, float damage) {
        return target.hurt(ModDamageTypes.electron(caster, caster), damage);
    }

    public static boolean ready(ServerPlayer player, ResourceLocation skill) {
        return CooldownTracker.isReady(player.getUUID(), skill, player.level().getGameTime());
    }

    public static void cooldown(ServerPlayer player, ResourceLocation skill, int ticks) {
        CooldownTracker.setCooldown(player.getUUID(), skill, player.level().getGameTime(), ticks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skill, ticks));
    }

    /** Where the caster's crosshair lands within {@code range} (block or entity), else the point at full range. */
    public static Vec3 lookTarget(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult ent = ProjectileUtil.getEntityHitResult(player.level(), player, eye, stop,
                new AABB(eye, stop).inflate(1.0), e -> e != player && e.isAlive() && e.isPickable() && NOT_EFFECT.test(e));
        return ent != null ? ent.getLocation() : stop;
    }

    /** First block along {@code from -> to} (the ray's real end), or {@code to}. */
    public static Vec3 clipBlocks(ServerLevel level, Vec3 from, Vec3 to, Entity source) {
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        return block.getType() == HitResult.Type.MISS ? to : block.getLocation();
    }

    /** Hardness below which a block counts as SOFT for {@link #pierce} (stone = 1.5 is the first HARD one). */
    public static final float SOFT_HARDNESS = 1.5f;

    /** Where a piercing ray stopped, and the blocks it went through on the way. */
    public record Pierce(Vec3 end, List<net.minecraft.core.BlockPos> pierced) {
    }

    /**
     * A PIERCING ray along {@code from -> to}: it goes through up to {@code soft} soft blocks and {@code hard} hard ones
     * (separate budgets) and stops at the first block that would exceed its budget, is unbreakable (bedrock...) or holds
     * a block entity (chests...). Blocks without collision (grass, flowers, fluids) never count.
     * <p>
     * Soft = hardness below {@link #SOFT_HARDNESS} -- EXCEPT inside a working city (user 2026-11-18: "blocks in the city
     * should be hard mostly"): there every block not placed by a player counts as HARD, but glass / panes / leaves.
     * Does not change the world: see {@link #vaporise}.
     */
    public static Pierce pierce(ServerLevel level, Vec3 from, Vec3 to, Entity source, int soft, int hard) {
        List<net.minecraft.core.BlockPos> pierced = new ArrayList<>();
        Vec3 dir = to.subtract(from);
        double total = dir.length();
        if (total < 1.0E-6) {
            return new Pierce(to, pierced);
        }
        dir = dir.scale(1 / total);
        Vec3 start = from;
        for (int guard = 0; guard < 64; guard++) {
            BlockHitResult hit = level.clip(new ClipContext(start, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
            if (hit.getType() == HitResult.Type.MISS) {
                return new Pierce(to, pierced);
            }
            net.minecraft.core.BlockPos pos = hit.getBlockPos();
            var state = level.getBlockState(pos);
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0 || state.hasBlockEntity()) {
                return new Pierce(hit.getLocation(), pierced);
            }
            if (isSoft(level, pos, state, hardness)) {
                if (--soft < 0) {
                    return new Pierce(hit.getLocation(), pierced);
                }
            } else if (--hard < 0) {
                return new Pierce(hit.getLocation(), pierced);
            }
            pierced.add(pos.immutable());
            double exit = exitDistance(hit.getLocation(), dir, pos);
            start = hit.getLocation().add(dir.scale(exit + 1.0E-3));
            if (start.distanceToSqr(from) >= total * total) {
                return new Pierce(to, pierced);
            }
        }
        return new Pierce(start, pierced);
    }

    private static boolean isSoft(ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
                                  float hardness) {
        if (org.academycraft.academycraft.city.CityZones.inWorkingCity(level, pos)
                && !org.academycraft.academycraft.city.PlayerPlacedBlocks.get(level).isPlayerPlaced(pos)) {
            return state.is(net.minecraft.tags.BlockTags.IMPERMEABLE) || state.is(net.minecraft.tags.BlockTags.LEAVES)
                    || state.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock && state.getSoundType() == net.minecraft.world.level.block.SoundType.GLASS;
        }
        return hardness < SOFT_HARDNESS;
    }

    /** Destroys pierced blocks -- melted, no drops -- with debris, and reports city damage as an ability crime. */
    public static void vaporise(ServerLevel level, ServerPlayer player, List<net.minecraft.core.BlockPos> blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        for (net.minecraft.core.BlockPos pos : blocks) {
            var st = level.getBlockState(pos);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, st),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.1);
            motes(level, Vec3.atCenterOf(pos), 3, 0.3, 0.04);
            level.destroyBlock(pos, false, player);
        }
        org.academycraft.academycraft.city.CityCrimes.reportAbilityBlocks(player, blocks);
    }

    /** Distance along {@code dir} from {@code p} (inside / on the cell) to where the ray exits block cell {@code pos}. */
    private static double exitDistance(Vec3 p, Vec3 dir, net.minecraft.core.BlockPos pos) {
        double best = Double.MAX_VALUE;
        double[] o = {p.x, p.y, p.z}, d = {dir.x, dir.y, dir.z};
        int[] lo = {pos.getX(), pos.getY(), pos.getZ()};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1.0E-9) {
                continue;
            }
            double bound = d[i] > 0 ? lo[i] + 1 : lo[i];
            double t = (bound - o[i]) / d[i];
            if (t >= 0 && t < best) {
                best = t;
            }
        }
        return best == Double.MAX_VALUE ? 0 : best;
    }

    /** First living thing along {@code from -> to} (inflated by {@code radius}), or null. */
    public static LivingEntity firstLiving(ServerLevel level, Entity source, Vec3 from, Vec3 to, double radius) {
        List<LivingEntity> all = livingAlong(level, source, from, to, radius);
        return all.isEmpty() ? null : all.get(0);
    }

    /** Every living thing whose (inflated) box the segment crosses, nearest first. */
    public static List<LivingEntity> livingAlong(ServerLevel level, Entity source, Vec3 from, Vec3 to, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        AABB sweep = new AABB(from, to).inflate(radius + 1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, sweep,
                e -> e != source && e.isAlive() && !e.isSpectator() && NOT_EFFECT.test(e))) {
            var hit = e.getBoundingBox().inflate(radius).clip(from, to);
            if (hit.isPresent() || e.getBoundingBox().inflate(radius).contains(from)) {
                out.add(e);
            }
        }
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        return out;
    }

    /**
     * Living things within {@code range} of {@code origin} and {@code halfAngle} degrees of {@code dir}, in clear line of
     * sight from {@code origin}, best aligned first (smallest angle). Skips the caster, its own tamed pets and effects.
     */
    public static List<LivingEntity> inCone(ServerLevel level, ServerPlayer caster, Vec3 origin, Vec3 dir, double range,
                                            double halfAngle, int max) {
        Vec3 d = dir.normalize();
        double cos = Math.cos(Math.toRadians(halfAngle));
        List<LivingEntity> found = new ArrayList<>();
        List<Double> angles = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(range),
                e -> e != caster && e.isAlive() && !e.isSpectator() && NOT_EFFECT.test(e)
                        && !(e instanceof net.minecraft.world.entity.OwnableEntity own && caster.getUUID().equals(own.getOwnerUUID())))) {
            Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
            Vec3 to = c.subtract(origin);
            double dist = to.length();
            if (dist > range || dist < 1.0E-3) {
                continue;
            }
            double dot = to.scale(1 / dist).dot(d);
            if (dot < cos || clipBlocks(level, origin, c, caster).distanceToSqr(c) > 0.25) {
                continue;
            }
            found.add(e);
            angles.add(-dot);
        }
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < found.size(); i++) {
            idx.add(i);
        }
        idx.sort(Comparator.comparingDouble(angles::get));
        List<LivingEntity> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, idx.size()); i++) {
            out.add(found.get(idx.get(i)));
        }
        return out;
    }

    /** Electron damage that stacks with other beams of the same volley (clears the hurt cooldown first). */
    public static boolean volleyHit(ServerPlayer caster, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        return attack(caster, target, damage);
    }

    private static final ResourceLocation CHARGE_SLOW = skillId("md_charge_slow");

    /** Slows a charging caster (own transient modifier: stacks with potions, never saved). */
    public static void chargeSlow(ServerPlayer player, double amount) {
        var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(CHARGE_SLOW);
        speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(CHARGE_SLOW, -amount,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static void chargeUnslow(ServerPlayer player) {
        var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(CHARGE_SLOW);
        }
    }

    /** Full-charge cue shared by charged Meltdowner skills: a bright charge sound, a ring of motes, the action bar. */
    public static void fullChargeCue(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        server.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_CHARGE,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.6f);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            server.sendParticles(ModParticles.MD.get(), player.getX() + Math.cos(a) * 1.1, player.getY() + 1.0,
                    player.getZ() + Math.sin(a) * 1.1, 0, Math.cos(a), 0.1, Math.sin(a), 0.08);
        }
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("md.academycraft.fully_charged")
                .withStyle(net.minecraft.ChatFormatting.GREEN), true);
    }

    /** A few green motes around {@code pos}. */
    public static void motes(ServerLevel level, Vec3 pos, int count, double spread, double speed) {
        level.sendParticles(ModParticles.MD.get(), pos.x, pos.y, pos.z, count, spread, spread, spread, speed);
    }
}
