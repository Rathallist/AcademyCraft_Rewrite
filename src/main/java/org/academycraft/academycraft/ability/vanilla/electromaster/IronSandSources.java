package org.academycraft.academycraft.ability.vanilla.electromaster;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.block.IronSandLayerBlock;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.network.ClientboundIronSandFxPayload;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared "ammo" for the Magnetism path's iron-sand skills ({@code IronSandManipulationSkill},
 * {@code IronSandSwordArmySkill}) -- real user design (2026-11-11): iron is drawn out of nearby sand,
 * red sand and gravel in the world, or out of the {@link IronSandLayerBlock} carpet a thrown
 * {@code iron_sand_jar} lays down.
 * <p>
 * Each player has a small transient reserve of "units". Skills spend units via {@link #draw}; when the
 * reserve runs short, the nearest exposed source within {@link #SEARCH_RADIUS} is pulled in:
 * <ul>
 *   <li>an {@link IronSandLayerBlock} loses one layer and yields {@link #UNITS_PER_LAYER} (pure iron,
 *   preferred over natural blocks whenever one is in range -- it's what the jar is for);</li>
 *   <li>a sand/red sand/gravel block is removed entirely and yields {@link #UNITS_PER_BLOCK} (only a
 *   fraction of it is iron, but it's a whole block).</li>
 * </ul>
 * Only blocks with at least one open face count ({@link #isExposed}) so the skills strip the surface
 * instead of silently hollowing out ground the player can't see. The reserve is dropped on logout
 * ({@link #onLogout}), never persisted -- at most a handful of units are ever lost that way.
 */
public final class IronSandSources {

    public static final int SEARCH_RADIUS = 6;
    public static final int UNITS_PER_BLOCK = 3;
    public static final int UNITS_PER_LAYER = 2;

    private static final Set<Block> NATURAL_SOURCES = Set.of(Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL);
    private static final Map<UUID, Integer> RESERVE = new ConcurrentHashMap<>();

    private IronSandSources() {
    }

    /** Spends {@code units} from {@code player}'s reserve, pulling in world sources as needed. All or
     *  nothing: returns {@code false} (and spends nothing) if there isn't enough sand in range. */
    public static boolean draw(ServerPlayer player, int units) {
        int reserve = RESERVE.getOrDefault(player.getUUID(), 0);
        while (reserve < units) {
            int pulled = pullNearest(player);
            if (pulled == 0) {
                RESERVE.put(player.getUUID(), reserve);
                return false;
            }
            reserve += pulled;
        }
        RESERVE.put(player.getUUID(), reserve - units);
        return true;
    }

    /** Whether at least one unit is available right now (reserve or a source in range), without spending anything. */
    public static boolean hasAny(ServerPlayer player) {
        return RESERVE.getOrDefault(player.getUUID(), 0) > 0 || findNearest(player) != null;
    }

    /** Returns already-drawn units to the reserve (e.g. a skill that drew sand, then failed its CP check). */
    public static void refund(ServerPlayer player, int units) {
        RESERVE.merge(player.getUUID(), units, Integer::sum);
    }

    public static void onLogout(UUID playerId) {
        RESERVE.remove(playerId);
    }

    private static int pullNearest(ServerPlayer player) {
        BlockPos pos = findNearest(player);
        if (pos == null) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        int yield;
        if (state.getBlock() instanceof IronSandLayerBlock) {
            int layers = state.getValue(IronSandLayerBlock.LAYERS);
            level.setBlock(pos, layers > 1 ? state.setValue(IronSandLayerBlock.LAYERS, layers - 1)
                    : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            yield = UNITS_PER_LAYER;
        } else {
            level.removeBlock(pos, false);
            org.academycraft.academycraft.city.CityCrimes.reportAbilityBlock(player, pos);
            yield = UNITS_PER_BLOCK;
        }
        streamParticles(player, Vec3.atCenterOf(pos), player.position().add(0, 1.0, 0));
        level.playSound(null, pos, SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 0.6f, 0.8f);
        return yield;
    }

    /** Nearest exposed source, preferring any iron sand layer over natural sand/gravel. */
    private static BlockPos findNearest(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();
        BlockPos bestLayer = null, bestNatural = null;
        double bestLayerDist = Double.MAX_VALUE, bestNaturalDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-SEARCH_RADIUS, -SEARCH_RADIUS, -SEARCH_RADIUS),
                center.offset(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS))) {
            BlockState state = level.getBlockState(pos);
            boolean layer = state.is(ModBlocks.IRON_SAND_LAYER.get());
            if (!layer && !NATURAL_SOURCES.contains(state.getBlock())) {
                continue;
            }
            double dist = pos.distSqr(center);
            if (dist > SEARCH_RADIUS * SEARCH_RADIUS) {
                continue;
            }
            if (layer) {
                if (dist < bestLayerDist) {
                    bestLayerDist = dist;
                    bestLayer = pos.immutable();
                }
            } else if (dist < bestNaturalDist && isExposed(level, pos)) {
                bestNaturalDist = dist;
                bestNatural = pos.immutable();
            }
        }
        return bestLayer != null ? bestLayer : bestNatural;
    }

    private static boolean isExposed(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (!level.getBlockState(pos.relative(dir)).isSolidRender(level, pos.relative(dir))) {
                return true;
            }
        }
        return false;
    }

    /** A curved ribbon of iron sand flowing from {@code from} to {@code to} -- visual only (see
     *  {@code ClientboundIronSandFxPayload} / {@code client.particle.IronSandFx}). */
    public static void streamParticles(ServerPlayer caster, Vec3 from, Vec3 to) {
        ClientboundIronSandFxPayload.stream(caster, from, to);
    }
}
