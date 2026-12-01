package org.academycraft.academycraft.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Port of the original's {@code RangedRayDamage.perform()} block carving, shared by Railgun and Meltdowner (extracted
 * from RailgunSkill 2026-11-18, behaviour unchanged): sample a disk of {@code radius} (jittered 0.9-1.1x,
 * {@link #TUNNEL_STEP} spacing) perpendicular to the beam, split the energy budget evenly across one parallel line per
 * sample, and let each line chew through blocks (each costs its hardness) until its share runs out, it meets something
 * unbreakable / too hard, or it reaches {@code maxRange}. Destroyed positions are reported to CityCrimes.
 */
public final class RayTunnel {

    private static final double TUNNEL_STEP = 0.9;
    private static final double LINE_STEP = 0.5;
    private static final float BREAK_FX_CHANCE_NEAR = 0.35f, BREAK_FX_CHANCE_FAR = 0.1f;
    private static final float DROP_CHANCE = 0.05f;
    private static final float ADJACENT_BREAK_CHANCE = 0.05f;

    private RayTunnel() {
    }

    /** Carves the tunnel; returns the furthest distance any line reached (at least 1, at most {@code maxRange}). */
    public static double carve(ServerLevel level, ServerPlayer player, Vec3 center, Vec3 dir, double radius, double maxRange,
                               float energyBudget) {
        Vec3 worldUp = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = dir.cross(worldUp).normalize();
        Vec3 v = u.cross(dir).normalize();
        List<Vec3> lineStarts = new ArrayList<>();
        for (double s = -radius; s <= radius; s += TUNNEL_STEP) {
            for (double t = -radius; t <= radius; t += TUNNEL_STEP) {
                double rr = radius * (0.9 + player.getRandom().nextDouble() * 0.2);
                if (s * s + t * t <= rr * rr) {
                    lineStarts.add(center.add(u.scale(s)).add(v.scale(t)));
                }
            }
        }
        float perLine = energyBudget / Math.max(1, lineStarts.size());
        Set<BlockPos> destroyed = new HashSet<>();
        double reach = 0;
        for (Vec3 start : lineStarts) {
            float energy = perLine * (0.95f + player.getRandom().nextFloat() * 0.1f);
            reach = Math.max(reach, processLine(level, player, start, dir, energy, maxRange, destroyed));
        }
        org.academycraft.academycraft.city.CityCrimes.reportAbilityBlocks(player, destroyed);
        return Math.min(Math.max(reach, 1.0), maxRange);
    }

    private static double processLine(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 dir, float energy,
                                      double maxRange, Set<BlockPos> destroyed) {
        BlockPos last = null;
        double distance = 0;
        for (; distance <= maxRange; distance += LINE_STEP) {
            BlockPos pos = BlockPos.containing(start.add(dir.scale(distance)));
            if (pos.equals(last)) {
                continue;
            }
            last = pos;
            if (destroyed.contains(pos)) {
                continue; // Already cleared by a neighbouring line.
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) {
                continue;
            }
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0 || hardness > energy) {
                break; // Unbreakable, or too tough for what's left of this line's energy.
            }
            energy -= hardness;
            destroyBlock(level, player, pos, state, distance, destroyed);

            if (player.getRandom().nextFloat() < ADJACENT_BREAK_CHANCE) {
                BlockPos adjacent = pos.relative(net.minecraft.core.Direction.getRandom(player.getRandom()));
                BlockState adjState = level.getBlockState(adjacent);
                float adjHardness = adjState.getDestroySpeed(level, adjacent);
                if (!adjState.isAir() && adjHardness >= 0 && adjHardness <= energy) {
                    energy -= adjHardness;
                    destroyBlock(level, player, adjacent, adjState, distance, destroyed);
                }
            }
        }
        return distance;
    }

    private static void destroyBlock(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
                                     double distance, Set<BlockPos> destroyed) {
        if (player.getRandom().nextFloat() < DROP_CHANCE) {
            Block.dropResources(state, level, pos, level.getBlockEntity(pos), player, player.getMainHandItem());
        }
        // Break particles + sound on a fraction of blocks (all of them would be hundreds of events),
        // like the original's 10%-sound-within-20-blocks rule but with debris too.
        if (player.getRandom().nextFloat() < (distance < 20 ? BREAK_FX_CHANCE_NEAR : BREAK_FX_CHANCE_FAR)) {
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        }
        level.removeBlock(pos, false);
        destroyed.add(pos.immutable());
    }
}
