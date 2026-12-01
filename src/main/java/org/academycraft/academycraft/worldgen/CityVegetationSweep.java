package org.academycraft.academycraft.worldgen;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Removes stray natural vegetation from freshly generated city chunks: floating vines, leaf blobs, mushrooms.
 * <p>
 * Why it can't be done in {@link CityLotPiece#postProcess}: a feature decorating a NEIGHBOUR chunk may write up to
 * one chunk away (tree canopies, jungle vines), and that neighbour can decorate after the city chunk did. Vanilla
 * only promotes a chunk to FULL once every neighbour finished its features (lighting needs it), so the moment a
 * chunk is loaded as new, nothing more can spill into it -- that is when we sweep.
 * <p>
 * Never removes what the city itself places: its leaves are all PERSISTENT, its vines exist only in ruins, and its
 * park trees stand on the ground (only floating logs go).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CityVegetationSweep {

    private static final int PER_TICK = 2;
    private static final Map<ServerLevel, ArrayDeque<ChunkPos>> QUEUE = new WeakHashMap<>();

    private CityVegetationSweep() {
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.isNewChunk() && event.getLevel() instanceof ServerLevel level) {
            QUEUE.computeIfAbsent(level, l -> new ArrayDeque<>()).add(event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ArrayDeque<ChunkPos> queue = QUEUE.get(level);
        // Only chunks that actually hold city pieces count against the budget, so the queue drains at once.
        int budget = PER_TICK;
        while (queue != null && budget > 0 && !queue.isEmpty()) {
            ChunkPos pos = queue.poll();
            if (level.hasChunk(pos.x, pos.z) && sweep(level, pos)) {
                budget--;
            }
        }
    }

    /** @return whether the chunk held any city (cost counted) */
    private static boolean sweep(ServerLevel level, ChunkPos chunk) {
        boolean any = false;
        for (StructureStart start : level.structureManager().startsForStructure(chunk, s -> s instanceof CityStructure)) {
            for (var piece : start.getPieces()) {
                if (piece instanceof CityLotPiece lot) {
                    any = true;
                    sweep(level, chunk, lot);
                }
            }
        }
        return any;
    }

    private static void sweep(ServerLevel level, ChunkPos chunk, CityLotPiece lot) {
        BoundingBox b = lot.getBoundingBox();
        int x0 = Math.max(b.minX(), chunk.getMinBlockX()), x1 = Math.min(b.maxX(), chunk.getMaxBlockX());
        int z0 = Math.max(b.minZ(), chunk.getMinBlockZ()), z1 = Math.min(b.maxZ(), chunk.getMaxBlockZ());
        if (x0 > x1 || z0 > z1) {
            return;
        }
        boolean keepVines = lot.kind() == CityKind.RUIN;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                repairLake(level, p, lot, x, z);
                int top = Math.min(b.maxY(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z));
                for (int y = lot.cityY(); y <= top; y++) { // ascending: a removed log makes the one above "floating"
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    if (stray(level, p, st, keepVines)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    /**
     * Lava lakes from a neighbour chunk carve into the street after the city was built: their liquid
     * becomes the lot's street-level block again (dirt / stone below it, air above), and the stone rim the lava lake
     * leaves at street level is replaced by the expected surface.
     */
    private static void repairLake(ServerLevel level, BlockPos.MutableBlockPos p, CityLotPiece lot, int x, int z) {
        BlockState surface = lot.expectedSurface(x, z);
        if (surface == null) {
            return;
        }
        int cy = lot.cityY();
        boolean lake = false;
        for (int y = cy - 8; y <= cy + 2; y++) {
            BlockState st = level.getBlockState(p.set(x, y, z));
            if (st.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) { // not water: park fountains are water
                lake = true;
                BlockState fix = y >= cy ? Blocks.AIR.defaultBlockState() : y == cy - 1 ? surface
                        : y > cy - 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                level.setBlock(p, fix, 2);
            }
        }
        // The lava lake's stone rim at street level (only where the street isn't stone anyway).
        BlockState at = level.getBlockState(p.set(x, cy - 1, z));
        if ((lake || at.is(Blocks.STONE)) && at.is(Blocks.STONE) && !surface.is(Blocks.STONE)) {
            level.setBlock(p, surface, 2);
        }
    }

    private static boolean stray(ServerLevel level, BlockPos pos, BlockState st, boolean keepVines) {
        if (st.isAir()) {
            return false;
        }
        if (st.getBlock() instanceof LeavesBlock) {
            return !st.getValue(LeavesBlock.PERSISTENT);
        }
        if (st.is(Blocks.VINE) || st.is(Blocks.GLOW_LICHEN)) {
            return !keepVines;
        }
        if (st.is(Blocks.BROWN_MUSHROOM) || st.is(Blocks.RED_MUSHROOM) || st.is(Blocks.BROWN_MUSHROOM_BLOCK)
                || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.COCOA)) {
            return true;
        }
        return st.is(BlockTags.LOGS) && level.getBlockState(pos.below()).isAir();
    }
}
