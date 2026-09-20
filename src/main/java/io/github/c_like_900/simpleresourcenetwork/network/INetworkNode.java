package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Common interface for any block entity that connects to the resource network.
 */
public interface INetworkNode {
    /**
     * @return Current world/level of this node.
     */
    Level getLevel();

    /**
     * @return World position of this node.
     */
    BlockPos getBlockPos();

    /**
     * @return The active resource network this node is connected to, or null if disconnected.
     */
    @Nullable
    ResourceNetwork getNetwork();

    /**
     * Sets the active resource network for this node.
     */
    void setNetwork(@Nullable ResourceNetwork network);

    /**
     * Checks if this node can connect to the resource network on the specified side.
     * @param side The direction from this node towards the neighbor node.
     * @return true if network connection is allowed on this side.
     */
    default boolean canConnectOnSide(net.minecraft.core.Direction side) {
        return true;
    }

    /**
     * Called when the node connects to a valid network.
     */
    default void onNetworkConnected(ResourceNetwork network) {
        setNetwork(network);
    }

    /**
     * Called when the node disconnects from its network.
     */
    default void onNetworkDisconnected() {
        setNetwork(null);
    }
}
