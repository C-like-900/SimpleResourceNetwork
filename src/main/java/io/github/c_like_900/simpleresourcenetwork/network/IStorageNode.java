package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

/**
 * Interface for network nodes that provide inventory storage (e.g. Storage Bus).
 */
public interface IStorageNode extends INetworkNode {
    /**
     * Priority of this storage. Higher priority means items are inserted here first.
     */
    int getPriority();

    /**
     * Sets the priority of this storage.
     */
    void setPriority(int priority);

    /**
     * Returns the underlying item handler representing the connected inventory.
     */
    @Nullable
    ResourceHandler<ItemResource> getItemHandler();

    /**
     * Checks if the given item is allowed to be inserted (filter check).
     */
    default boolean canInsert(ItemStack stack) {
        return true;
    }

    /**
     * Checks if the given item is allowed to be extracted (filter check).
     */
    default boolean canExtract(ItemStack stack) {
        return true;
    }
}
