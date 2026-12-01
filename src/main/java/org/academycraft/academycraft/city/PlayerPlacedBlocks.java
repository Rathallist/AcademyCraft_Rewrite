package org.academycraft.academycraft.city;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Per-dimension set of block positions that PLAYERS placed inside working cities: breaking those (or looting a
 * chest you placed) is not a crime. Only positions inside cities are stored, so it stays small.
 */
public class PlayerPlacedBlocks extends SavedData {

    private static final String NAME = "academycraft_city_player_blocks";

    private final LongOpenHashSet positions = new LongOpenHashSet();

    public static PlayerPlacedBlocks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(PlayerPlacedBlocks::new, PlayerPlacedBlocks::load, null), NAME);
    }

    private static PlayerPlacedBlocks load(CompoundTag tag, HolderLookup.Provider registries) {
        PlayerPlacedBlocks data = new PlayerPlacedBlocks();
        for (long l : tag.getLongArray("Positions")) {
            data.positions.add(l);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("Positions", new LongArrayTag(positions.toLongArray()));
        return tag;
    }

    public boolean isPlayerPlaced(BlockPos pos) {
        return positions.contains(pos.asLong());
    }

    public void add(BlockPos pos) {
        if (positions.add(pos.asLong())) {
            setDirty();
        }
    }

    public void remove(BlockPos pos) {
        if (positions.remove(pos.asLong())) {
            setDirty();
        }
    }
}
