package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * Automatic sliding glass door (city building entrances): splits in the middle and slides to the sides when anyone
 * (player, NPC, robot) comes within ~2 blocks, closes when they've gone (SlidingGateBlockEntity#serverTick).
 */
public class GlassDoorBlock extends SlidingGateBlock {

    public static final MapCodec<GlassDoorBlock> CODEC = simpleCodec(GlassDoorBlock::new);

    public GlassDoorBlock(Properties properties) {
        super(properties, false);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected SoundEvent openSound() {
        return SoundEvents.BEACON_POWER_SELECT;
    }

    @Override
    protected SoundEvent closeSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }
}
