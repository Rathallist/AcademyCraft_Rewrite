package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.city.CityCrimes;

/**
 * Ground reshaping shared by the Vector Manipulation ground skills (Earthquake, Pillar From Under; Ravine at L4).
 * Block policy mirrors Railgun's: never touches unbreakable blocks (hardness < 0), fluids or blocks with a block
 * entity; every changed position is reported to CityCrimes.reportAbilityBlocks. Also runs Earthquake's travelling
 * shock {@link Wave}s (ticked per level).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecGround {

    private static final List<Wave> WAVES = new ArrayList<>();

    private VecGround() {
    }

    /** Top solid block of the column at x/z near {@code fromY} (searching {@code up} above and {@code down} below). */
    @Nullable
    public static BlockPos surface(Level level, int x, int z, int fromY, int up, int down) {
        for (int y = fromY + up; y >= fromY - down; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState st = level.getBlockState(pos);
            if (solid(level, pos, st) && !solid(level, pos.above(), level.getBlockState(pos.above()))) {
                return pos;
            }
        }
        return null;
    }

    /** Water surface block (water with no water above) of the column near {@code fromY}, if the column is water there. */
    @Nullable
    public static BlockPos waterTop(Level level, int x, int z, int fromY) {
        for (int y = fromY + 3; y >= fromY - 3; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                    && !level.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.WATER)) {
                BlockState above = level.getBlockState(pos.above());
                return solid(level, pos.above(), above) ? null : pos;
            }
            if (solid(level, pos, level.getBlockState(pos))) {
                return null; // solid ground above any water: the shock stays in the ground
            }
        }
        return null;
    }

    private static boolean solid(Level level, BlockPos pos, BlockState st) {
        return !st.isAir() && st.getFluidState().isEmpty() && !st.getCollisionShape(level, pos).isEmpty();
    }

    /** May the ground skills change this block at all? */
    public static boolean changeable(Level level, BlockPos pos, BlockState st) {
        return !st.isAir() && st.getFluidState().isEmpty() && !st.hasBlockEntity() && st.getDestroySpeed(level, pos) >= 0;
    }

    /** Cracks a ground block (stone -> cobblestone, grass -> dirt...) + debris particles. */
    public static void crack(ServerLevel level, BlockPos pos, Set<BlockPos> changed) {
        BlockState st = level.getBlockState(pos);
        if (!changeable(level, pos, st)) {
            return;
        }
        BlockState to = null;
        if (st.is(Blocks.STONE)) {
            to = Blocks.COBBLESTONE.defaultBlockState();
        } else if (st.is(Blocks.DEEPSLATE)) {
            to = Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        } else if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.PODZOL) || st.is(Blocks.MYCELIUM) || st.is(Blocks.DIRT_PATH)) {
            to = Blocks.DIRT.defaultBlockState();
        } else if (st.is(Blocks.DIRT)) {
            to = Blocks.COARSE_DIRT.defaultBlockState();
        } else if (st.is(Blocks.STONE_BRICKS)) {
            to = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }
        if (to != null) {
            level.setBlock(pos, to, 3);
            changed.add(pos.immutable());
        }
        debris(level, pos, st, 4);
    }

    /** Breaks a soft block (plants, snow, leaves, sand...) up to {@code maxHardness}; no drops. */
    public static boolean breakSoft(ServerLevel level, ServerPlayer player, BlockPos pos, float maxHardness, Set<BlockPos> changed) {
        BlockState st = level.getBlockState(pos);
        if (!changeable(level, pos, st) || st.getDestroySpeed(level, pos) > maxHardness) {
            return false;
        }
        level.destroyBlock(pos, false, player);
        changed.add(pos.immutable());
        return true;
    }

    public static void debris(ServerLevel level, BlockPos pos, BlockState st, int count) {
        if (st.isAir()) {
            return;
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                count, 0.3, 0.1, 0.3, 0.15);
    }

    public static void report(ServerPlayer player, Collection<BlockPos> changed) {
        CityCrimes.reportAbilityBlocks(player, changed);
    }

    static boolean canHit(ServerPlayer player, LivingEntity e) {
        return e != player && e.isAlive() && !(e instanceof Player other && !player.canHarmPlayer(other));
    }

    // ---- Earthquake shock wave --------------------------------------------------------------------------------

    /** One Earthquake: a cone of ground shock travelling {@link #SPEED} blocks per tick from the caster. */
    public static final class Wave {
        static final double SPEED = 1.5;
        final ServerLevel level;
        final UUID caster;
        final Vec3 origin, dir;
        final double range, cosHalf;
        final int baseY;
        final float damage, breakChance;
        final int slowTicks, slowAmp;
        final List<double[]> columns = new ArrayList<>(); // {x, z, dist}, sorted by dist
        final Set<UUID> hit = new HashSet<>();
        final Set<UUID> pushed = new HashSet<>();
        static final double WATER_PUSH = 1.1;
        final Set<BlockPos> changed = new HashSet<>();
        int index, ticks;
        int hits;

        public Wave(ServerPlayer player, double range, double halfAngleDeg, float damage, float breakChance, int slowTicks, int slowAmp) {
            this.level = player.serverLevel();
            this.caster = player.getUUID();
            this.origin = player.position();
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            this.dir = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
            this.range = range;
            this.cosHalf = Math.cos(Math.toRadians(halfAngleDeg));
            this.baseY = player.blockPosition().getY() - 1;
            this.damage = damage;
            this.breakChance = breakChance;
            this.slowTicks = slowTicks;
            this.slowAmp = slowAmp;
            int r = (int) Math.ceil(range);
            int ox = player.blockPosition().getX(), oz = player.blockPosition().getZ();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double cx = ox + dx + 0.5 - origin.x, cz = oz + dz + 0.5 - origin.z;
                    double dist = Math.sqrt(cx * cx + cz * cz);
                    if (dist < 1 || dist > range || (cx * dir.x + cz * dir.z) / dist < cosHalf) {
                        continue;
                    }
                    columns.add(new double[]{ox + dx, oz + dz, dist});
                }
            }
            columns.sort((a, b) -> Double.compare(a[2], b[2]));
        }

        boolean inCone(Vec3 p) {
            double cx = p.x - origin.x, cz = p.z - origin.z;
            double dist = Math.sqrt(cx * cx + cz * cz);
            return dist <= range && (dist < 1.2 || (cx * dir.x + cz * dir.z) / dist >= cosHalf - 0.08);
        }

        /** Water wave: everything floating in the band the wave just crossed (boats, items, swimmers) is carried along. */
        private void pushWater(double from, double to) {
            for (Entity e : level.getEntities((Entity) null, new AABB(origin, origin).inflate(to + 1, 4, to + 1),
                    e -> !e.getUUID().equals(caster) && e.isInWater() && !pushed.contains(e.getUUID()) && !e.isSpectator())) {
                double cx = e.getX() - origin.x, cz = e.getZ() - origin.z;
                double dist = Math.sqrt(cx * cx + cz * cz);
                if (dist < from - 1 || dist > to + 1 || !inCone(e.position())) {
                    continue;
                }
                pushed.add(e.getUUID());
                e.setDeltaMovement(e.getDeltaMovement().add(dir.x * WATER_PUSH, 0.4, dir.z * WATER_PUSH));
                e.hurtMarked = true;
            }
        }

        /** Advances one tick; false once finished. */
        boolean tick() {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(caster);
            ticks++;
            double prevReach = Math.min(range, (ticks - 1) * SPEED);
            double reach = Math.min(range, ticks * SPEED);
            boolean splashed = false;
            while (index < columns.size() && columns.get(index)[2] <= reach) {
                double[] c = columns.get(index++);
                BlockPos water = waterTop(level, (int) c[0], (int) c[1], baseY);
                if (water != null) {
                    // The shock reaches water: it heaves up into a wave rolling on in the same direction.
                    double wx = water.getX() + 0.5, wy = water.getY() + 1.0, wz = water.getZ() + 0.5;
                    level.sendParticles(ParticleTypes.SPLASH, wx, wy + 0.1, wz, 14, 0.4, 0.1, 0.4, 0.4);
                    level.sendParticles(ParticleTypes.FALLING_WATER, wx, wy + 0.6 + level.random.nextDouble() * 0.8, wz, 4, 0.4, 0.3, 0.4, 0);
                    level.sendParticles(ParticleTypes.BUBBLE_POP, wx, wy, wz, 3, 0.4, 0.05, 0.4, 0.05);
                    if (level.random.nextFloat() < 0.35f) {
                        level.sendParticles(ParticleTypes.CLOUD, wx, wy + 0.3, wz, 1, 0.3, 0.2, 0.3, 0.02);
                    }
                    splashed = true;
                    continue;
                }
                BlockPos top = surface(level, (int) c[0], (int) c[1], baseY, 2, 3);
                if (top == null) {
                    continue;
                }
                if (player != null && level.random.nextFloat() < breakChance) {
                    crack(level, top, changed);
                    breakSoft(level, player, top.above(), 0.6f, changed);
                } else {
                    debris(level, top, level.getBlockState(top), 2);
                }
            }
            if (player != null) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(reach, 3, reach),
                        e -> canHit(player, e) && !hit.contains(e.getUUID()) && Math.abs(e.getY() - origin.y) < 3.5
                                && e.position().distanceTo(new Vec3(origin.x, e.getY(), origin.z)) <= reach && inCone(e.position()))) {
                    hit.add(e.getUUID());
                    e.hurt(player.damageSources().playerAttack(player), damage);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.55, 0));
                    e.hurtMarked = true;
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, slowAmp), player);
                    hits++;
                }
            }
            if (splashed) {
                pushWater(prevReach, reach);
            }
            Vec3 front = origin.add(dir.scale(reach));
            if (splashed && ticks % 2 == 1) {
                level.playSound(null, front.x, front.y, front.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.0f, 0.6f);
            } else if (ticks % 3 == 1) {
                level.playSound(null, front.x, front.y, front.z, SoundEvents.BASALT_BREAK, SoundSource.PLAYERS, 1.2f, 0.5f);
            }
            if (index >= columns.size() && reach >= range) {
                if (player != null) {
                    report(player, changed);
                    if (hits > 0) {
                        EarthquakeExp.grant(player, hits);
                    }
                }
                return false;
            }
            return true;
        }
    }

    /** Hit exp is granted when the wave ends (it travels for a few ticks). */
    static final class EarthquakeExp {
        static void grant(ServerPlayer player, int hits) {
            var ability = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            if (!ability.hasCategory()) {
                return;
            }
            var category = org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory());
            if (category == null) {
                return;
            }
            category.getSkills().stream().filter(s -> s.getId().equals(VecManip.EARTHQUAKE)).findFirst().ifPresent(s -> {
                ability.addSkillExp(s, 0.002f * hits);
                player.syncData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            });
        }
    }

    public static void startWave(Wave wave) {
        WAVES.add(wave);
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        WAVES.clear();
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel server) || WAVES.isEmpty()) {
            return;
        }
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            Wave w = it.next();
            if (w.level == server && !w.tick()) {
                it.remove();
            }
        }
    }
}
