package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * City furniture (2026-11-15): a horizontal block whose hitbox is given for FACING = NORTH (in pixels, like
 * Block.box) and rotated for the other facings. FACING = the way a person using it faces (chairs: toward the
 * desk; placed facing away from the player, i.e. toward where the player looks).
 */
public class FurnitureBlock extends HorizontalDirectionalBlock {

    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
    private final MapCodec<FurnitureBlock> codec;

    public FurnitureBlock(Properties properties, double[]... northBoxes) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape shape = Shapes.empty();
            for (double[] b : northBoxes) {
                shape = Shapes.or(shape, rotated(b, d));
            }
            shapes.put(d, shape.optimize());
        }
        this.codec = simpleCodec(p -> new FurnitureBlock(p, northBoxes));
    }

    /** Box (x0,y0,z0,x1,y1,z1 in pixels, facing north) rotated to face {@code d} (clockwise around Y). */
    private static VoxelShape rotated(double[] b, Direction d) {
        Function<double[], double[]> cw = v -> new double[]{16 - v[2], v[1], v[0], 16 - v[5], v[4], v[3]}; // north -> east
        double[] v = b;
        int turns = switch (d) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        for (int k = 0; k < turns; k++) {
            v = cw.apply(v);
        }
        return Block.box(Math.min(v[0], v[3]), v[1], Math.min(v[2], v[5]), Math.max(v[0], v[3]), v[4], Math.max(v[2], v[5]));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }
}
