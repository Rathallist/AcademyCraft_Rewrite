package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A plain block with a fixed non-full hitbox (the large plant pot). */
public class ShapedBlock extends Block {

    private final VoxelShape shape;
    private final MapCodec<ShapedBlock> codec;

    public ShapedBlock(Properties properties, double x0, double y0, double z0, double x1, double y1, double z1) {
        super(properties);
        this.shape = Block.box(x0, y0, z0, x1, y1, z1);
        this.codec = simpleCodec(p -> new ShapedBlock(p, x0, y0, z0, x1, y1, z1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return codec;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }
}
