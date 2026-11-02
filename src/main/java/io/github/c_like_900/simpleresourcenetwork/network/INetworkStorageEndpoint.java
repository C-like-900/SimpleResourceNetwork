package io.github.c_like_900.simpleresourcenetwork.network;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Native storage receives controller development through adjacency; inventory access requires a storage bus. */
public interface INetworkStorageEndpoint extends INetworkNode {
    ResourceHandler<ItemResource> getItemHandler();
}
