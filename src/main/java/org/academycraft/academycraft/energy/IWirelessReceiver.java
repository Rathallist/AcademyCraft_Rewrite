package org.academycraft.academycraft.energy;

/**
 * A block entity that can accept energy from a linked {@code NodeBlockEntity}. Mirrors the
 * original's {@code cn.academy.energy.api.IWirelessReceiver} (source not available — interface
 * re-derived from call sites, e.g. {@code TileReceiverBase}/{@code NodeConn.tick()}).
 */
public interface IWirelessReceiver {

    /**
     * Offers up to {@code maxAmount} energy. Returns the amount actually accepted (may be less than
     * offered, including zero, if near/at capacity).
     */
    double receiveEnergy(double maxAmount);
}
