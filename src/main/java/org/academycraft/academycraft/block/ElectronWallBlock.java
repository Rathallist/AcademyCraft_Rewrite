package org.academycraft.academycraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.particle.ModParticles;

/**
 * A block of hardened electron particles -- Meltdowner's Hard Electron Construct wall / mid-air foothold (user design
 * 2026-11-18). Glass-like translucent green, glowing, no drops; it dissolves on its own when its scheduled tick fires
 * (the skill schedules it with the wall's lifetime when placing it). Sheds the occasional green mote.
 */
public final class ElectronWallBlock extends HalfTransparentBlock {

    public ElectronWallBlock(Properties properties) {
        super(properties);
    }

    /** Places a construct block that dissolves after {@code lifeTicks}. */
    public static void place(ServerLevel level, BlockPos pos, int lifeTicks) {
        level.setBlock(pos, ModBlocks.ELECTRON_WALL.get().defaultBlockState(), 3);
        level.scheduleTick(pos, ModBlocks.ELECTRON_WALL.get(), lifeTicks);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.sendParticles(ModParticles.MD.get(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.03);
        level.removeBlock(pos, false);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(6) == 0) {
            level.addParticle(ModParticles.MD.get(), pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(),
                    pos.getZ() + random.nextDouble(), 0, 0.01, 0);
        }
    }
}
