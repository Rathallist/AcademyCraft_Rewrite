package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;

/**
 * Mirrors {@code cn.academy.block.block.BlockWindGenPillar}: a trivial, stateless block (the
 * original's {@code TileWindGenPillar} has no fields/methods at all) -- no block entity is needed at
 * all here, since {@link org.academycraft.academycraft.block.entity.WindGenBaseBlockEntity}/
 * {@link org.academycraft.academycraft.block.entity.WindGenMainBlockEntity} identify pillars purely
 * by {@code instanceof WindGenPillarBlock} while scanning the stack between them. A dedicated class
 * (rather than a plain {@code Block}) exists solely so that scan can type-check without depending on
 * live registry object identity.
 */
public class WindGenPillarBlock extends Block {

    public static final MapCodec<WindGenPillarBlock> CODEC = simpleCodec(WindGenPillarBlock::new);

    public WindGenPillarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }
}
