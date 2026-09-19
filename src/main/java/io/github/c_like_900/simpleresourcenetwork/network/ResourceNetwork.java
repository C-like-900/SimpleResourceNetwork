package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.*;

/**
 * Represents a single connected resource network managed by a Controller.
 */
public class ResourceNetwork {
    private final Level level;
    private final BlockPos controllerPos;
    private final Set<BlockPos> connectedNodes = new HashSet<>();
    private final List<IStorageNode> storageNodes = new ArrayList<>();
    private boolean active = true;

    public ResourceNetwork(Level level, BlockPos controllerPos) {
        this.level = level;
        this.controllerPos = controllerPos;
        this.connectedNodes.add(controllerPos);
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getControllerPos() {
        return controllerPos;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Set<BlockPos> getConnectedNodes() {
        return connectedNodes;
    }

    public void addNode(INetworkNode node) {
        connectedNodes.add(node.getBlockPos());
        node.setNetwork(this);
        if (node instanceof IStorageNode storageNode) {
            addStorageNode(storageNode);
        }
    }

    public void removeNode(INetworkNode node) {
        connectedNodes.remove(node.getBlockPos());
        node.setNetwork(null);
        if (node instanceof IStorageNode storageNode) {
            storageNodes.remove(storageNode);
        }
    }

    public void addStorageNode(IStorageNode node) {
        if (!storageNodes.contains(node)) {
            storageNodes.add(node);
            sortStorageNodes();
        }
    }

    public void sortStorageNodes() {
        // Sort descending by priority (highest priority first)
        storageNodes.sort(Comparator.comparingInt(IStorageNode::getPriority).reversed());
    }

    /**
     * Aggregates all unique items available in connected storage nodes.
     * Merges stacks of identical items into larger counts.
     */
    public List<ItemStack> getAllStoredItems() {
        if (!active) return Collections.emptyList();

        Map<ItemKey, ItemStack> merged = new LinkedHashMap<>();

        for (IStorageNode node : storageNodes) {
            IItemHandler handler = node.getItemHandler();
            if (handler == null) continue;

            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack inSlot = handler.getStackInSlot(slot);
                if (inSlot.isEmpty()) continue;

                ItemKey key = new ItemKey(inSlot);
                ItemStack existing = merged.get(key);
                if (existing == null) {
                    merged.put(key, inSlot.copy());
                } else {
                    existing.grow(inSlot.getCount());
                }
            }
        }

        return new ArrayList<>(merged.values());
    }

    /**
     * Inserts an item into connected storage nodes, starting from highest priority.
     */
    public ItemStack insertItem(ItemStack stack, boolean simulate) {
        if (!active || stack.isEmpty()) return stack;

        ItemStack remaining = stack.copy();
        for (IStorageNode node : storageNodes) {
            if (!node.canInsert(remaining)) continue;
            IItemHandler handler = node.getItemHandler();
            if (handler == null) continue;

            remaining = ItemHandlerHelper.insertItemStacked(handler, remaining, simulate);
            if (remaining.isEmpty()) break;
        }

        return remaining;
    }

    /**
     * Extracts an item matching the target from storage nodes.
     */
    public ItemStack extractItem(ItemStack target, int amount, boolean simulate) {
        if (!active || target.isEmpty() || amount <= 0) return ItemStack.EMPTY;

        int needed = amount;
        ItemStack extractedTotal = ItemStack.EMPTY;

        for (IStorageNode node : storageNodes) {
            if (!node.canExtract(target)) continue;
            IItemHandler handler = node.getItemHandler();
            if (handler == null) continue;

            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack inSlot = handler.getStackInSlot(slot);
                if (ItemStack.isSameItemSameComponents(inSlot, target)) {
                    ItemStack extracted = handler.extractItem(slot, needed, simulate);
                    if (!extracted.isEmpty()) {
                        if (extractedTotal.isEmpty()) {
                            extractedTotal = extracted.copy();
                        } else {
                            extractedTotal.grow(extracted.getCount());
                        }
                        needed -= extracted.getCount();
                        if (needed <= 0) {
                            return extractedTotal;
                        }
                    }
                }
            }
        }

        return extractedTotal;
    }

    /**
     * Helper key for grouping identical items in network summary.
     */
    public record ItemKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            ItemKey itemKey = (ItemKey) o;
            return ItemStack.isSameItemSameComponents(stack, itemKey.stack);
        }

        @Override
        public int hashCode() {
            return Objects.hash(stack.getItem(), stack.getComponents());
        }
    }
}
