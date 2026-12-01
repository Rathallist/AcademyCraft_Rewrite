package org.academycraft.academycraft.client;

import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * Client-only cache of the positions {@code ElectricSenseSkill} last found, plus when they expire
 * -- read by {@link OreHighlightRenderer}. Mirrors the original's client-only ore-highlight state
 * ({@code HandlerEntity}/{@code HandlerRender}), just as a plain static holder instead of a fake
 * entity, since nothing here needs to be a real world object.
 */
public final class ClientOreHighlights {

    private static List<BlockPos> positions = List.of();
    private static long expiresAtTick = -1;

    private ClientOreHighlights() {
    }

    public static void start(List<BlockPos> newPositions, int durationTicks, long nowTick) {
        positions = newPositions;
        expiresAtTick = nowTick + durationTicks;
    }

    public static List<BlockPos> getActive(long nowTick) {
        return nowTick <= expiresAtTick ? positions : List.of();
    }
}
