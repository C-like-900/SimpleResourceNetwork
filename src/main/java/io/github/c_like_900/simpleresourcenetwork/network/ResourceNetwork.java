package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.*;

/**
 * Represents a single connected resource network managed by a Controller.
 */
public class ResourceNetwork {
    private final Level level;
    private final BlockPos controllerPos;
    private final Set<BlockPos> connectedNodes = new HashSet<>();
    private final List<IStorageNode> storageNodes = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity> importBuses = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity> exportBuses = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity> crafters = new ArrayList<>();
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

    public io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity getController() {
        if (level != null) {
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(controllerPos);
            if (be instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity controller) {
                return controller;
            }
        }
        return null;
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

    public int getFunctionalNodeCount() {
        if (level == null) return 1;
        int count = 0;
        for (BlockPos pos : connectedNodes) {
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof INetworkNode && !(be instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity)) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    public int getImportBusCount() {
        return (int) importBuses.stream().filter(b -> b != null && !b.isRemoved()).count();
    }

    public int getExportBusCount() {
        return (int) exportBuses.stream().filter(b -> b != null && !b.isRemoved()).count();
    }

    public int getCrafterCount() {
        return (int) crafters.stream().filter(c -> c != null && !c.isRemoved()).count();
    }

    public void clear() {
        for (BlockPos pos : connectedNodes) {
            if (level != null && !pos.equals(controllerPos)) {
                net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof INetworkNode node) {
                    if (node.getNetwork() == this) {
                        node.setNetwork(null);
                    }
                }
            }
        }
        connectedNodes.clear();
        connectedNodes.add(controllerPos);
        storageNodes.clear();
        importBuses.clear();
        exportBuses.clear();
        crafters.clear();
    }

    public void addNode(INetworkNode node) {
        connectedNodes.add(node.getBlockPos());
        node.setNetwork(this);
        if (node instanceof IStorageNode storageNode) {
            addStorageNode(storageNode);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity importBus) {
            if (!importBuses.contains(importBus)) {
                importBuses.add(importBus);
            }
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity exportBus) {
            if (!exportBuses.contains(exportBus)) {
                exportBuses.add(exportBus);
            }
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter) {
            if (!crafters.contains(crafter)) {
                crafters.add(crafter);
            }
        }
    }

    public void removeNode(INetworkNode node) {
        connectedNodes.remove(node.getBlockPos());
        node.setNetwork(null);
        if (node instanceof IStorageNode storageNode) {
            storageNodes.remove(storageNode);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity importBus) {
            importBuses.remove(importBus);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity exportBus) {
            exportBuses.remove(exportBus);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter) {
            crafters.remove(crafter);
        }
    }

    public List<io.github.c_like_900.simpleresourcenetwork.item.PatternData> getAllAvailablePatterns() {
        if (!active) return Collections.emptyList();
        List<io.github.c_like_900.simpleresourcenetwork.item.PatternData> list = new ArrayList<>();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                for (io.github.c_like_900.simpleresourcenetwork.item.PatternData p : crafter.getAvailablePatterns()) {
                    boolean duplicate = false;
                    for (io.github.c_like_900.simpleresourcenetwork.item.PatternData existing : list) {
                        if (ItemStack.isSameItemSameComponents(existing.output(), p.output())) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) {
                        list.add(p);
                    }
                }
            }
        }
        return list;
    }

    public List<io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord> getActiveCraftJobs() {
        if (!active) return Collections.emptyList();
        List<io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord> jobs = new ArrayList<>();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJob() != null) {
                    jobs.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord(
                            crafter.getBlockPos(),
                            crafter.getCurrentJob().output(),
                            crafter.getRemainingCount(),
                            crafter.getTotalCount(),
                            crafter.getProgress(),
                            crafter.getSpeedDelay()
                    ));
                }
                for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : crafter.getJobQueue()) {
                    jobs.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord(
                            crafter.getBlockPos(),
                            q.pattern().output(),
                            q.count(),
                            q.count(),
                            0,
                            crafter.getSpeedDelay()
                    ));
                }
            }
        }
        return jobs;
    }

    public boolean cancelCraft(BlockPos crafterPos) {
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.getBlockPos().equals(crafterPos)) {
                crafter.cancelCraft();
                return true;
            }
        }
        return false;
    }

    public boolean requestCraft(io.github.c_like_900.simpleresourcenetwork.item.PatternData pattern, int count) {
        if (!active || pattern == null || !pattern.isValid() || count <= 0) return false;

        int outputPerCraft = Math.max(1, pattern.output().getCount());
        int cyclesNeeded = (int) Math.ceil((double) count / outputPerCraft);

        // Recursive sub-craft checking: if an ingredient is missing, auto-order sub-craft if pattern exists
        for (ItemStack input : pattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                int totalRequired = input.getCount() * cyclesNeeded;
                int inNetwork = getStoredCount(input);
                if (inNetwork < totalRequired) {
                    int deficit = totalRequired - inNetwork;
                    for (io.github.c_like_900.simpleresourcenetwork.item.PatternData subPattern : getAllAvailablePatterns()) {
                        if (subPattern != null && subPattern.isValid() && ItemStack.isSameItemSameComponents(subPattern.output(), input)) {
                            requestCraft(subPattern, deficit);
                            break;
                        }
                    }
                }
            }
        }

        // Try idle crafter first
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && !crafter.isBusy() && crafter.canCraft(pattern)) {
                return crafter.startCraft(pattern, cyclesNeeded);
            }
        }

        // Otherwise queue in any matching crafter
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.canCraft(pattern)) {
                return crafter.startCraft(pattern, cyclesNeeded);
            }
        }

        return false;
    }

    public int getStoredCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) return 0;
        int total = 0;
        for (ItemStack st : getAllStoredItems()) {
            if (ItemStack.isSameItemSameComponents(st, target)) {
                total += st.getCount();
            }
        }
        return total;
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
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) continue;

            for (int slot = 0; slot < handler.size(); slot++) {
                ItemStack inSlot = ItemUtil.getStack(handler, slot);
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
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) continue;

            remaining = ItemUtil.insertItemReturnRemaining(handler, remaining, simulate, null);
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
        ItemResource targetResource = ItemResource.of(target);

        for (IStorageNode node : storageNodes) {
            if (!node.canExtract(target)) continue;
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) continue;

            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource inSlot = handler.getResource(slot);
                if (inSlot != null && inSlot.equals(targetResource)) {
                    try (Transaction tx = Transaction.openRoot()) {
                        int extracted = handler.extract(slot, targetResource, needed, tx);
                        if (extracted > 0) {
                            if (!simulate) {
                                tx.commit();
                            }
                            if (extractedTotal.isEmpty()) {
                                extractedTotal = targetResource.toStack(extracted);
                            } else {
                                extractedTotal.grow(extracted);
                            }
                            needed -= extracted;
                            if (needed <= 0) {
                                return extractedTotal;
                            }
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
