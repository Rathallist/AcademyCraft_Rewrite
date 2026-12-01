package org.academycraft.academycraft.block;

/**
 * Mirrors {@code cn.academy.block.block.BlockNode.NodeType} — the 3 Node tiers, each a distinct
 * registered block (not a metadata subtype, unlike the 1.12 original) sharing one {@link NodeBlock}
 * class and one {@code NodeBlockEntity}. {@code id} matches the registry name suffix
 * ("node_" + id) and the original's own id strings.
 */
public enum NodeTier {
    BASIC("basic", 15000, 150, 9, 5),
    STANDARD("standard", 50000, 300, 12, 10),
    ADVANCED("advanced", 200000, 900, 19, 20);

    public final String id;
    public final double capacity;
    public final double bandwidth;
    public final int range;
    public final int userCapacity;

    NodeTier(String id, double capacity, double bandwidth, int range, int userCapacity) {
        this.id = id;
        this.capacity = capacity;
        this.bandwidth = bandwidth;
        this.range = range;
        this.userCapacity = userCapacity;
    }
}
