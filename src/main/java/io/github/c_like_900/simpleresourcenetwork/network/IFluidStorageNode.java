package io.github.c_like_900.simpleresourcenetwork.network;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** Native fluid storage connected to a resource network; exposes its handler for network aggregation and transfer. */
public interface IFluidStorageNode extends INetworkNode {
    ResourceHandler<FluidResource> getFluidHandler();

    default int getFluidPriority() {
        return 0;
    }
}
