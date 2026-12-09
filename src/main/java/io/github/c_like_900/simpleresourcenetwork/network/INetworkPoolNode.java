package io.github.c_like_900.simpleresourcenetwork.network;

/** Single-resource storage node (energy cell, XP obelisk, source vessel, soul phylactery) aggregated by the network. */
public interface INetworkPoolNode extends INetworkNode {
    NetworkPoolType getPoolType();

    long getPoolStored();

    long getPoolCapacity();

    default long getPoolNetRatePerTick() {
        return 0L;
    }

    default long insertPool(long amount) {
        return 0L;
    }

    default long extractPool(long amount) {
        return 0L;
    }
}
