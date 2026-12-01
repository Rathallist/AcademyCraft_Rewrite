package org.academycraft.academycraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Barbed wire (Reformatory wall tops): connects to its neighbours like iron bars (coil runs between them), no
 * collision -- anything moving through gets tangled (heavy slowdown) and cut (1 damage every half second while moving).
 */
public class BarbedWireBlock extends IronBarsBlock {

    public BarbedWireBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        entity.makeStuckInBlock(state, new Vec3(0.35, 0.3, 0.35));
        if (!level.isClientSide && entity instanceof LivingEntity living && level.getGameTime() % 10 == 0
                && (entity.xOld != entity.getX() || entity.zOld != entity.getZ())) {
            living.hurt(level.damageSources().cactus(), 1f);
        }
    }
}
