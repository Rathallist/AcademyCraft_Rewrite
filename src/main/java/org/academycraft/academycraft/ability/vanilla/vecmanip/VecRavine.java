package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Vector Manipulation L4 -- Ravine runtime (user design: "open a ravine in front of you; range depends on mastery and
 * hold time"). A {@link Rift} tears the ground open from the caster's feet forward at {@link #SPEED} blocks / tick:
 * a V-shaped trench (wide at the top, narrowing with depth) that follows the terrain. Blocks are removed (no drops),
 * with VecGround's policy (no unbreakable blocks, fluids or block entities; nothing harder than {@link #MAX_HARDNESS},
 * so obsidian holds). Creatures over the opening are dragged down into it, hurt and slowed. Changed blocks are
 * reported to CityCrimes. ALL tuning here; charge / mastery -> size in skill.RavineSkill.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecRavine {

    public static final double SPEED = 1.0;
    public static final float MAX_HARDNESS = 30f;
    /** At the bottom of the trench its width is this share of the top width. */
    public static final double BOTTOM_SHARE = 0.35;

    private static final List<Rift> RIFTS = new ArrayList<>();

    private VecRavine() {
    }

    public static void start(Rift rift) {
        RIFTS.add(rift);
    }

    public static final class Rift {
        final ServerLevel level;
        final UUID caster;
        final Vec3 origin, dir, side;
        final double length, halfWidth;
        final int depth, baseY;
        final float damage;
        final Set<BlockPos> changed = new HashSet<>();
        final Set<UUID> hit = new HashSet<>();
        /** Columns already opened (sampling is finer than a block: never dig the same column twice). */
        final Set<Long> columns = new HashSet<>();
        double reached = 1.0;
        int hits;

        public Rift(ServerPlayer player, double length, double halfWidth, int depth, float damage) {
            this.level = player.serverLevel();
            this.caster = player.getUUID();
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            this.dir = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
            this.side = new Vec3(-dir.z, 0, dir.x);
            this.origin = player.position().add(dir.scale(1.2));
            this.length = length;
            this.halfWidth = halfWidth;
            this.depth = depth;
            this.baseY = player.blockPosition().getY() - 1;
            this.damage = damage;
        }

        /** Opens the slice between {@code from} and {@code to} along the line; false once done. */
        boolean tick() {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(caster);
            if (player == null) {
                return false;
            }
            double from = reached, to = Math.min(length, reached + SPEED);
            int lastY = baseY;
            for (double d = from; d < to; d += 0.5) {
                // Taper the very end so it closes to a point instead of stopping square.
                double endTaper = Math.min(1.0, (length - d) / 3.0 + 0.3);
                double hw = halfWidth * endTaper;
                for (double s = -hw; s <= hw; s += 0.5) {
                    Vec3 p = origin.add(dir.scale(d)).add(side.scale(s));
                    int x = Mth.floor(p.x), z = Mth.floor(p.z);
                    if (!columns.add(BlockPos.asLong(x, 0, z))) {
                        continue;
                    }
                    BlockPos top = VecGround.surface(level, x, z, lastY, 4, 6);
                    if (top == null) {
                        continue;
                    }
                    if (Math.abs(s) < 0.6) {
                        lastY = top.getY(); // follow the terrain along the centre line
                    }
                    double edge = Math.abs(s) / Math.max(hw, 0.5); // 0 centre .. 1 rim
                    // V profile: at the rim only the top layer goes; the centre goes all the way down.
                    int colDepth = (int) Math.round(depth * (1 - edge * (1 - BOTTOM_SHARE)) * (edge > 0.85 ? 0.4 : 1));
                    open(player, top, Math.max(1, colDepth));
                }
            }
            Vec3 front = origin.add(dir.scale(to));
            double fy = lastY + 1;
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, front.x, fy, front.z, 2, halfWidth * 0.4, 0.2, halfWidth * 0.4, 0.01);
            level.sendParticles(ParticleTypes.EXPLOSION, front.x, fy, front.z, 1, 0.2, 0.2, 0.2, 0);
            if (((int) to) % 2 == 0) {
                level.playSound(null, front.x, fy, front.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 1.6f, 0.5f);
                level.playSound(null, front.x, fy, front.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f, 0.6f);
            }
            swallow(player, from, to, fy);
            reached = to;
            if (reached >= length) {
                VecGround.report(player, changed);
                if (hits > 0) {
                    RavineExp.grant(player, hits);
                }
                return false;
            }
            return true;
        }

        private void open(ServerPlayer player, BlockPos top, int colDepth) {
            BlockState surface = level.getBlockState(top);
            for (int k = 0; k < colDepth; k++) {
                BlockPos pos = top.below(k);
                BlockState st = level.getBlockState(pos);
                if (st.isAir()) {
                    continue;
                }
                if (!VecGround.changeable(level, pos, st) || st.getDestroySpeed(level, pos) > MAX_HARDNESS) {
                    break; // bedrock / obsidian / a machine stops this column
                }
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                changed.add(pos.immutable());
            }
            // Plants / snow on top of the torn-out column go too.
            VecGround.breakSoft(level, player, top.above(), 0.6f, changed);
            VecGround.debris(level, top.below(colDepth / 2), surface, 3);
        }

        /** Everything standing over the slice just opened falls in: pulled down, hurt, slowed. */
        private void swallow(ServerPlayer player, double from, double to, double y) {
            Vec3 a = origin.add(dir.scale(from - 0.5)), b = origin.add(dir.scale(to + 0.5));
            AABB box = new AABB(a, b).inflate(halfWidth + 0.5, 0, halfWidth + 0.5).expandTowards(0, 3, 0).move(0, y - origin.y - 1, 0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> VecGround.canHit(player, e) && !hit.contains(e.getUUID()))) {
                Vec3 rel = e.position().subtract(origin);
                double along = rel.dot(dir), across = Math.abs(rel.dot(side));
                if (along < from - 0.8 || along > to + 0.8 || across > halfWidth + 0.6) {
                    continue;
                }
                hit.add(e.getUUID());
                e.hurt(player.damageSources().playerAttack(player), damage);
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.2, 0, 0.2).add(0, -0.8, 0));
                e.hurtMarked = true;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2), player);
                hits++;
            }
        }
    }

    static final class RavineExp {
        static void grant(ServerPlayer player, int hits) {
            var ability = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            var category = ability.hasCategory()
                    ? org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory()) : null;
            if (category == null) {
                return;
            }
            category.getSkills().stream().filter(s -> s.getId().equals(VecManip.RAVINE)).findFirst().ifPresent(s -> {
                ability.addSkillExp(s, 0.002f * hits);
                player.syncData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            });
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel server) || RIFTS.isEmpty()) {
            return;
        }
        for (Iterator<Rift> it = RIFTS.iterator(); it.hasNext(); ) {
            Rift r = it.next();
            if (r.level == server && !r.tick()) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RIFTS.clear();
    }
}
