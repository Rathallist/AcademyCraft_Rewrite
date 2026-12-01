package org.academycraft.academycraft.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.block.entity.MatrixBlockEntity;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Range queries and generator/receiver link-toggling shared by the Matrix/Node GUIs, Cat Engine,
 * and the Ability Developer's temporary self-link (see the porting plan). Mirrors the spirit of
 * the original's {@code cn.academy.energy.impl.WirelessHelper} (source not available — behavior
 * re-derived from the earlier research pass, e.g. {@code getNodesInRange}/{@code getNetInRange}).
 */
public final class WirelessHelper {

    /** Search range receivers (Metal Former, Cat Engine, Ability Developer) use to find Nodes. */
    public static final int DEFAULT_LINK_RANGE = 20;

    private WirelessHelper() {
    }

    public static List<MatrixBlockEntity> findMatricesInRange(Level level, BlockPos center, int range) {
        List<MatrixBlockEntity> result = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MatrixBlockEntity matrix && matrix.hasNetwork()) {
                result.add(matrix);
            }
        }
        return result;
    }

    public static List<NodeBlockEntity> findNodesInRange(Level level, BlockPos center, int range) {
        List<NodeBlockEntity> result = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof NodeBlockEntity node) {
                result.add(node);
            }
        }
        return result;
    }

    @Nullable
    public static NodeBlockEntity findNearestAvailableNode(Level level, BlockPos center, int range) {
        NodeBlockEntity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof NodeBlockEntity node) || !node.hasUserCapacity()) {
                continue;
            }
            double distSq = pos.distSqr(center);
            if (distSq < nearestDistSq) {
                nearest = node;
                nearestDistSq = distSq;
            }
        }
        return nearest;
    }

    @Nullable
    public static NodeBlockEntity findLinkedNode(Level level, BlockPos userPos, int searchRange) {
        for (BlockPos pos : BlockPos.betweenClosed(userPos.offset(-searchRange, -searchRange, -searchRange), userPos.offset(searchRange, searchRange, searchRange))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof NodeBlockEntity node && node.isUserLinked(userPos)) {
                return node;
            }
        }
        return null;
    }

    /**
     * Toggle-link a generator/receiver at {@code userPos} to the nearest in-range Node — mirrors
     * {@code BlockCatEngine.onBlockActivated}'s unauthenticated auto-link/unlink.
     */
    public static String toggleLink(Level level, BlockPos userPos, int searchRange) {
        NodeBlockEntity current = findLinkedNode(level, userPos, searchRange);
        if (current != null) {
            current.unlinkUser(userPos);
            return "Unlinked from node at " + current.getBlockPos().toShortString() + ".";
        }
        NodeBlockEntity nearest = findNearestAvailableNode(level, userPos, searchRange);
        if (nearest == null) {
            return "No available wireless node in range.";
        }
        nearest.linkUser(userPos);
        return "Linked to node at " + nearest.getBlockPos().toShortString() + ".";
    }
}
