package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.CatEngineBlockEntity;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.energy.WirelessHelper;

/**
 * Mirrors {@code cn.academy.block.block.BlockCatEngine} — plain right-click auto-links/unlinks to
 * the nearest in-range Node, no password, no GUI (see {@code BlockCatEngine.onBlockActivated}).
 */
public class CatEngineBlock extends BaseEntityBlock {

    public static final MapCodec<CatEngineBlock> CODEC = simpleCodec(CatEngineBlock::new);
    private static final int LINK_RANGE = 20;

    public CatEngineBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    // Matches BlockCatEngine.getRenderType() (EnumBlockRenderType.INVISIBLE) + isOpaqueCube()
    // (false) -- the original never draws a block model at all, it's drawn entirely by
    // RenderCatEngine as a billboarded, tumbling flat cat sprite. See CatEngineBlockEntityRenderer.
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    // Matches the original's isOpaqueCube() == false, which under 1.12's Block.getLightOpacity()
    // (isOpaqueCube() ? 255 : 0) meant the block let light through completely -- the modern default
    // (BlockBehaviour.getLightBlock) instead derives opacity from the block's *shape*, and this
    // block's shape is still a full collision cube (never overridden), so without this override the
    // niche the block occupies renders pitch black and the sprite itself gets sampled at ~0 light.
    // propagatesSkylightDown() -> true is the same override TransparentBlock (vanilla glass) uses;
    // getLightBlock() -> 0 makes the "block itself blocks zero light" intent explicit either way.
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CatEngineBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CAT_ENGINE.get(), CatEngineBlockEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        String message = WirelessHelper.toggleLink(level, pos, LINK_RANGE);
        player.sendSystemMessage(Component.literal(message));
        return InteractionResult.CONSUME;
    }
}
