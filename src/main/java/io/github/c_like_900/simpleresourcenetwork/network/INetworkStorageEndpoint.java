package io.github.c_like_900.simpleresourcenetwork.network;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Native storage works directly via cable and also through a StorageBus without double-counting. */
public interface INetworkStorageEndpoint extends INetworkNode {
    ResourceHandler<ItemResource> getItemHandler();
}
