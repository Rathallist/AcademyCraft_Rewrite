package org.academycraft.academycraft.energy;

/**
 * A block entity that can supply energy to a linked {@code NodeBlockEntity}. Mirrors the original's
 * {@code cn.academy.energy.api.IWirelessGenerator} (source not available — interface re-derived from
 * call sites, e.g. {@code TileCatEngine}/{@code NodeConn.tick()}).
 */
public interface IWirelessGenerator {

    /**
     * Extracts up to {@code maxAmount} energy. Returns the amount actually extracted (may be less
     * than requested, including zero).
     */
    double extractEnergy(double maxAmount);
}
