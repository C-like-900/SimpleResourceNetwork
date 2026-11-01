package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.*;

/**
 * Represents a single connected resource network managed by a Controller.
 */
public class ResourceNetwork {
    private final Level level;
    private final BlockPos controllerPos;
    private final Set<BlockPos> connectedNodes = new HashSet<>();
    private final Set<INetworkNode> allNodes = new HashSet<>();
    private final List<IStorageNode> storageNodes = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity> importBuses = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity> exportBuses = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity> crafters = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity> interfaces = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity> transceivers = new ArrayList<>();
    private final List<io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity> patternStorages = new ArrayList<>();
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
        if (level != null && level.isLoaded(controllerPos)) {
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
        if (this.active != active) {
            this.active = active;
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity t : transceivers) {
                if (t != null && !t.isRemoved() && t.getLevel() != null && !t.getLevel().isClientSide()) {
                    t.setChanged();
                    t.getLevel().sendBlockUpdated(t.getBlockPos(), t.getBlockState(), t.getBlockState(), 3);
                }
            }
        }
    }

    public Set<BlockPos> getConnectedNodes() {
        return connectedNodes;
    }

    public int getFunctionalNodeCount() {
        int count = 0;
        for (INetworkNode node : allNodes) {
            if (node != null && !(node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity)) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    /** Sum drawer upkeep before rounding: a fractional saving applies across every drawer. */
    public double getFunctionalEnergyDrain() {
        int drawers = 0;
        for (INetworkNode node : allNodes) {
            if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity) drawers++;
        }
        var controller = getController();
        double discount = controller == null ? 0.0 : controller.getDrawerEnergyDiscount();
        return io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentEnergy.nodeDrain(getFunctionalNodeCount(), drawers, discount);
    }
    public int getWirelessDrain() {
        int total = 0;
        Set<String> processedLinks = new HashSet<>();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity t : transceivers) {
            if (t != null && !t.isRemoved() && t.isLinkedAndActive() && t.getLevel() != null) {
                String dim1 = t.getLevel().dimension().identifier().toString();
                BlockPos p1 = t.getBlockPos();
                for (io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity.TargetLink target : t.getTargets()) {
                    String dim2 = target.dimension().identifier().toString();
                    BlockPos p2 = target.pos();
                    String node1 = dim1 + "/" + p1.toShortString();
                    String node2 = dim2 + "/" + p2.toShortString();
                    String linkKey = node1.compareTo(node2) <= 0 ? (node1 + "<->" + node2) : (node2 + "<->" + node1);
                    if (processedLinks.add(linkKey)) {
                        total += t.getDrainForLink(target);
                    }
                }
            }
        }
        return total;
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

    public int getInterfaceCount() {
        return (int) interfaces.stream().filter(i -> i != null && !i.isRemoved()).count();
    }

    public int getTransceiverCount() {
        return (int) transceivers.stream().filter(t -> t != null && !t.isRemoved()).count();
    }

    public int getDimensionalTransceiverCount() {
        return (int) transceivers.stream().filter(t -> t != null && !t.isRemoved() && t.isDimensional()).count();
    }

    public int getPatternStorageCount() {
        return (int) patternStorages.stream().filter(p -> p != null && !p.isRemoved()).count();
    }

    public List<io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity> getPatternStorages() {
        return Collections.unmodifiableList(patternStorages);
    }


    public void clear() {
        for (INetworkNode node : allNodes) {
            if (node != null && node != getController()) {
                if (node.getNetwork() == this) {
                    node.setNetwork(null);
                }
            }
        }
        allNodes.clear();
        connectedNodes.clear();
        connectedNodes.add(controllerPos);
        storageNodes.clear();
        importBuses.clear();
        exportBuses.clear();
        crafters.clear();
        interfaces.clear();
        patternStorages.clear();
        transceivers.clear();
    }

    public void addNode(INetworkNode node) {
        allNodes.add(node);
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
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity iface) {
            if (!interfaces.contains(iface)) {
                interfaces.add(iface);
            }
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity transceiver) {
            if (!transceivers.contains(transceiver)) {
                transceivers.add(transceiver);
            }
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity storage) {
            if (!patternStorages.contains(storage)) {
                patternStorages.add(storage);
            }
        }
    }

    public void removeNode(INetworkNode node) {
        allNodes.remove(node);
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
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity iface) {
            interfaces.remove(iface);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity transceiver) {
            transceivers.remove(transceiver);
        }
        if (node instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity storage) {
            patternStorages.remove(storage);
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
        // Also ensure patterns from connected Pattern Storages are included if there is at least one active crafter
        if (!crafters.isEmpty()) {
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity storage : patternStorages) {
                if (storage != null && !storage.isRemoved()) {
                    for (io.github.c_like_900.simpleresourcenetwork.item.PatternData p : storage.getValidPatterns()) {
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
        }
        return list;
    }

    public static class CraftJob {
        public final int jobId;
        public final ItemStack rootOutput;
        public final int rootTotal;
        public int rootRemaining;
        public final Map<ItemKey, Integer> takenResources = new LinkedHashMap<>();
        public final Map<ItemKey, ItemStack> sampleResources = new LinkedHashMap<>();

        public CraftJob(int jobId, ItemStack rootOutput, int rootTotal) {
            this.jobId = jobId;
            this.rootOutput = rootOutput;
            this.rootTotal = rootTotal;
            this.rootRemaining = rootTotal;
        }

        public void addTakenResource(ItemStack stack, int count) {
            if (stack == null || stack.isEmpty() || count <= 0) return;
            ItemKey key = new ItemKey(stack);
            takenResources.put(key, takenResources.getOrDefault(key, 0) + count);
            sampleResources.putIfAbsent(key, stack.copyWithCount(1));
        }

        public List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> getTakenResourceRecords() {
            List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> list = new ArrayList<>();
            for (Map.Entry<ItemKey, Integer> entry : takenResources.entrySet()) {
                ItemStack sample = sampleResources.get(entry.getKey());
                if (sample != null && !sample.isEmpty()) {
                    list.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord(
                            jobId, sample.copyWithCount(entry.getValue()), entry.getValue()
                    ));
                }
            }
            return list;
        }
    }

    private int nextJobId = 1;
    private final Map<Integer, CraftJob> activeJobs = new LinkedHashMap<>();

    public void recordResourceTakenForJob(int jobId, ItemStack stack, int count) {
        if (jobId <= 0 || stack == null || stack.isEmpty() || count <= 0) return;
        CraftJob job = activeJobs.get(jobId);
        if (job != null) {
            job.addTakenResource(stack, count);
        }
    }

    public List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> getAllTakenResources() {
        if (!active) return Collections.emptyList();
        List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> list = new ArrayList<>();
        for (CraftJob job : activeJobs.values()) {
            list.addAll(job.getTakenResourceRecords());
        }
        return list;
    }

    public Map<Integer, CraftJob> getActiveJobsMap() {
        return activeJobs;
    }

    public int getNextJobId() {
        return nextJobId;
    }

    public void setNextJobId(int nextJobId) {
        this.nextJobId = Math.max(this.nextJobId, nextJobId);
    }

    public List<io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord> getActiveCraftJobs() {
        if (!active) return Collections.emptyList();

        // 0. Auto-recover any jobs from crafters that might be missing from activeJobs (e.g. after world reload)
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJobId() > 0 && crafter.getCurrentJob() != null) {
                    int cJobId = crafter.getCurrentJobId();
                    activeJobs.putIfAbsent(cJobId, new CraftJob(cJobId, crafter.getCurrentJob().output(), crafter.getTotalCount() * Math.max(1, crafter.getCurrentJob().output().getCount())));
                    nextJobId = Math.max(nextJobId, cJobId + 1);
                }
                for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : crafter.getJobQueue()) {
                    if (q.jobId() > 0 && q.pattern() != null && q.pattern().isValid()) {
                        activeJobs.putIfAbsent(q.jobId(), new CraftJob(q.jobId(), q.pattern().output(), q.totalCount() * Math.max(1, q.pattern().output().getCount())));
                        nextJobId = Math.max(nextJobId, q.jobId() + 1);
                    }
                }
            }
        }

        // Check which jobs still have active or queued tasks across crafters
        Set<Integer> activeJobIds = new HashSet<>();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJobId() > 0) {
                    activeJobIds.add(crafter.getCurrentJobId());
                }
                for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : crafter.getJobQueue()) {
                    if (q.jobId() > 0) {
                        activeJobIds.add(q.jobId());
                    }
                }
            }
        }

        // Clean up completed jobs
        activeJobs.keySet().removeIf(id -> !activeJobIds.contains(id));

        // Dynamically compute rootRemaining for each job based on active and queued crafts
        for (CraftJob job : activeJobs.values()) {
            int rootRem = 0;
            int rootPerCraft = Math.max(1, job.rootOutput.getCount());
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity c : crafters) {
                if (c != null && !c.isRemoved()) {
                    if (c.isBusy() && c.getCurrentJobId() == job.jobId && c.getCurrentJob() != null) {
                        if (ItemStack.isSameItemSameComponents(c.getCurrentJob().output(), job.rootOutput)) {
                            rootRem += c.getRemainingCount() * rootPerCraft;
                        }
                    }
                    for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : c.getJobQueue()) {
                        if (q.jobId() == job.jobId && q.pattern() != null) {
                            if (ItemStack.isSameItemSameComponents(q.pattern().output(), job.rootOutput)) {
                                rootRem += q.count() * rootPerCraft;
                            }
                        }
                    }
                }
            }
            job.rootRemaining = Math.min(job.rootTotal, rootRem);
        }

        List<io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord> records = new ArrayList<>();

        for (CraftJob job : activeJobs.values()) {
            // 1. Add ALL crafters currently actively working on tasks for this job (parallel execution!)
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity c : crafters) {
                if (c != null && !c.isRemoved() && c.isBusy() && c.getCurrentJobId() == job.jobId && c.getCurrentJob() != null) {
                    ItemStack currentStepOutput = c.getCurrentJob().output();
                    boolean isSub = !ItemStack.isSameItemSameComponents(currentStepOutput, job.rootOutput);
                    int status;
                    if (c.isWaitingForResources()) {
                        status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                    } else if (c.isWaitingForMachine()) {
                        status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_MACHINE;
                    } else if (c.isWaitingForOutput()) {
                        status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_RETURN;
                    } else if (c.getCurrentJob() != null && c.getCurrentJob().isProcessing()) {
                        status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                    } else {
                        status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_ACTIVE;
                    }
                    records.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord(
                            job.jobId,
                            c.getBlockPos(),
                            job.rootOutput,
                            job.rootRemaining,
                            job.rootTotal,
                            currentStepOutput,
                            c.getRemainingCount(),
                            c.getTotalCount(),
                            c.getProgress(),
                            c.getSpeedDelay(),
                            isSub,
                            status
                    ));
                }
            }

            // 2. Add ALL queued tasks waiting for this job across crafters
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity c : crafters) {
                if (c != null && !c.isRemoved()) {
                    for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : c.getJobQueue()) {
                        if (q.jobId() == job.jobId && q.pattern() != null && q.pattern().isValid()) {
                            ItemStack stepOutput = q.pattern().output();
                            boolean isSub = !ItemStack.isSameItemSameComponents(stepOutput, job.rootOutput);
                            records.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord(
                                    job.jobId,
                                    c.getBlockPos(),
                                    job.rootOutput,
                                    job.rootRemaining,
                                    job.rootTotal,
                                    stepOutput,
                                    q.count(),
                                    q.totalCount(),
                                    0,
                                    c.getSpeedDelay(),
                                    isSub,
                                    io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_QUEUED
                            ));
                        }
                    }
                }
            }
        }

        // 3. Standalone crafters not associated with a specific job
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.isBusy() && crafter.getCurrentJob() != null && crafter.getCurrentJobId() == 0) {
                int status;
                if (crafter.isWaitingForResources()) {
                    status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                } else if (crafter.isWaitingForMachine()) {
                    status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_MACHINE;
                } else if (crafter.isWaitingForOutput()) {
                    status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_WAITING_RETURN;
                } else if (crafter.getCurrentJob() != null && crafter.getCurrentJob().isProcessing()) {
                    status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                } else {
                    status = io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord.STATUS_ACTIVE;
                }
                records.add(new io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord(
                        0,
                        crafter.getBlockPos(),
                        crafter.getCurrentJob().output(),
                        crafter.getRemainingCount(),
                        crafter.getTotalCount(),
                        crafter.getCurrentJob().output(),
                        crafter.getRemainingCount(),
                        crafter.getTotalCount(),
                        crafter.getProgress(),
                        crafter.getSpeedDelay(),
                        false,
                        status
                ));
            }
        }

        return records;
    }

    public boolean cancelJob(int jobId) {
        if (!active) return false;
        activeJobs.remove(jobId);
        boolean cancelled = false;
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelJob(jobId);
                cancelled = true;
            }
        }
        return cancelled;
    }

    public void cancelAllJobs() {
        if (!active) return;
        activeJobs.clear();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelCraft();
            }
        }
    }

    public boolean cancelCraft(BlockPos crafterPos) {
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.getBlockPos().equals(crafterPos)) {
                int jobId = crafter.getCurrentJobId();
                if (jobId > 0) {
                    return cancelJob(jobId);
                }
                crafter.cancelCraft();
                return true;
            }
        }
        return false;
    }

    public boolean requestSubCraftForJob(int jobId, ItemStack targetItem, int count) {
        if (!active || targetItem == null || targetItem.isEmpty() || count <= 0) return false;
        for (io.github.c_like_900.simpleresourcenetwork.item.PatternData subPattern : getAllAvailablePatterns()) {
            if (subPattern != null && subPattern.isValid() && ItemStack.isSameItemSameComponents(subPattern.output(), targetItem)) {
                return scheduleCraft(jobId, subPattern, count);
            }
        }
        return false;
    }

    public boolean requestCraft(io.github.c_like_900.simpleresourcenetwork.item.PatternData pattern, int count) {
        if (!active || pattern == null || !pattern.isValid() || count <= 0) return false;

        int jobId = nextJobId++;
        CraftJob job = new CraftJob(jobId, pattern.output().copy(), count);
        activeJobs.put(jobId, job);

        boolean scheduled = scheduleCraft(jobId, pattern, count);
        if (!scheduled) {
            activeJobs.remove(jobId);
        }
        return scheduled;
    }

    private boolean scheduleCraft(int jobId, io.github.c_like_900.simpleresourcenetwork.item.PatternData pattern, int count) {
        if (!active || pattern == null || !pattern.isValid() || count <= 0) return false;

        int outputPerCraft = Math.max(1, pattern.output().getCount());
        int cyclesNeeded = (int) Math.ceil((double) count / outputPerCraft);

        // Group required inputs across slots so recipes with multiple of same item (e.g. 4 Oak Planks)
        // are correctly calculated against inventory and sub-crafted
        Map<ItemKey, Integer> consolidatedInputs = new LinkedHashMap<>();
        Map<ItemKey, ItemStack> sampleInputs = new LinkedHashMap<>();
        for (ItemStack input : pattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                ItemKey key = new ItemKey(input);
                consolidatedInputs.put(key, consolidatedInputs.getOrDefault(key, 0) + input.getCount() * cyclesNeeded);
                sampleInputs.putIfAbsent(key, input.copyWithCount(1));
            }
        }

        // Recursive sub-craft checking: if an ingredient is missing, auto-order sub-craft with SAME jobId
        for (Map.Entry<ItemKey, Integer> entry : consolidatedInputs.entrySet()) {
            ItemStack sample = sampleInputs.get(entry.getKey());
            int totalRequired = entry.getValue();
            int inNetwork = getStoredCount(sample);
            int inFlight = getInFlightCraftCount(sample);
            int available = inNetwork + inFlight;
            if (available < totalRequired) {
                int deficit = totalRequired - available;
                for (io.github.c_like_900.simpleresourcenetwork.item.PatternData subPattern : getAllAvailablePatterns()) {
                    if (subPattern != null && subPattern.isValid() &&
                        (ItemStack.isSameItemSameComponents(subPattern.output(), sample) ||
                         (sample.isComponentsPatchEmpty() && subPattern.output().is(sample.getItem())))) {
                        scheduleCraft(jobId, subPattern, deficit);
                        break;
                    }
                }
            }
        }

        // Parallel crafting distribution: find all crafters with this pattern
        List<io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity> availableCrafters = new ArrayList<>();
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.canCraft(pattern)) {
                availableCrafters.add(crafter);
            }
        }

        if (availableCrafters.isEmpty()) {
            return false;
        }

        // Evenly balance cycles across available crafters based on their current workload (greedy min-workload)
        int numCrafters = availableCrafters.size();
        int[] workloads = new int[numCrafters];
        int[] toAssign = new int[numCrafters];

        for (int i = 0; i < numCrafters; i++) {
            var c = availableCrafters.get(i);
            int currentWork = c.isBusy() ? c.getRemainingCount() : 0;
            for (var q : c.getJobQueue()) {
                currentWork += q.count();
            }
            workloads[i] = currentWork;
        }

        for (int step = 0; step < cyclesNeeded; step++) {
            int bestIdx = 0;
            int minLoad = Integer.MAX_VALUE;
            for (int i = 0; i < numCrafters; i++) {
                int totalLoad = workloads[i] + toAssign[i];
                if (totalLoad < minLoad) {
                    minLoad = totalLoad;
                    bestIdx = i;
                }
            }
            toAssign[bestIdx]++;
        }

        boolean anyScheduled = false;
        for (int i = 0; i < numCrafters; i++) {
            if (toAssign[i] > 0) {
                boolean ok = availableCrafters.get(i).startCraft(jobId, pattern, toAssign[i]);
                if (ok) {
                    anyScheduled = true;
                }
            }
        }

        return anyScheduled;
    }

    public int getStoredCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) return 0;
        int total = 0;
        for (ItemStack st : getAllStoredItems()) {
            if (ItemStack.isSameItemSameComponents(st, target) ||
                (target.isComponentsPatchEmpty() && st.is(target.getItem()))) {
                total += st.getCount();
            }
        }
        return total;
    }

    public int getInFlightCraftCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) return 0;
        int count = 0;
        for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJob() != null) {
                    if (ItemStack.isSameItemSameComponents(crafter.getCurrentJob().output(), target) ||
                        (target.isComponentsPatchEmpty() && crafter.getCurrentJob().output().is(target.getItem()))) {
                        count += crafter.getRemainingCount() * crafter.getCurrentJob().output().getCount();
                    }
                }
                for (io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity.QueuedCraft q : crafter.getJobQueue()) {
                    if (q.pattern() != null && (ItemStack.isSameItemSameComponents(q.pattern().output(), target) ||
                        (target.isComponentsPatchEmpty() && q.pattern().output().is(target.getItem())))) {
                        count += q.count() * q.pattern().output().getCount();
                    }
                }
            }
        }
        return count;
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
     * Pays an entire server-provided controller upgrade cost, or pays nothing.
     * Unlike extractItem, this always requires exact components and never commits
     * a partial result. The caller must validate the menu, upgrade and current level.
     */
    public boolean consumeUpgradeCost(List<ItemStack> costs, boolean simulate) {
        if (!canAccessUpgradeResources() || costs == null || costs.size() > 128) return false;
        List<AtomicResourcePayment.Requirement<ItemResource>> requirements = new ArrayList<>();
        for (ItemStack cost : costs) {
            if (cost == null || cost.isEmpty() || cost.getCount() <= 0) return false;
            requirements.add(new AtomicResourcePayment.Requirement<>(ItemResource.of(cost), cost.getCount()));
        }
        List<AtomicResourcePayment.Source<ItemResource>> sources;
        try {
            sources = upgradePaymentSources();
        } catch (RuntimeException unavailableHandler) {
            return false;
        }
        return AtomicResourcePayment.consume(requirements, sources, simulate);
    }

    /** Exact, server-side availability for upgrade GUI costs, including interface buffers. */
    public int getUpgradeResourceCount(ItemStack target) {
        if (!canAccessUpgradeResources() || target == null || target.isEmpty()) return 0;
        List<AtomicResourcePayment.Source<ItemResource>> sources;
        try {
            sources = upgradePaymentSources();
        } catch (RuntimeException unavailableHandler) {
            return 0;
        }
        return AtomicResourcePayment.count(sources, ItemResource.of(target));
    }

    /** Monitor-only count of an item type, including all components and interface buffers. */
    public long getMonitorItemCount(net.minecraft.resources.Identifier itemId) {
        if (!canAccessUpgradeResources() || itemId == null
                || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(itemId)) return 0;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(itemId);
        if (item == net.minecraft.world.item.Items.AIR) return 0;
        List<AtomicResourcePayment.Source<ItemResource>> sources;
        try {
            sources = upgradePaymentSources();
        } catch (RuntimeException unavailableHandler) {
            return 0;
        }
        return AtomicResourcePayment.countMatching(sources, resource -> resource.getItem() == item);
    }

    private boolean canAccessUpgradeResources() {
        return active && level != null && !level.isClientSide() && level.getServer() != null
                && level.getServer().isSameThread() && level.isLoaded(controllerPos) && getController() != null;
    }

    private record InventoryLocation(Level level, BlockPos canonicalPos) {}

    private List<AtomicResourcePayment.Source<ItemResource>> upgradePaymentSources() {
        Map<InventoryLocation, List<AtomicResourcePayment.Source<ItemResource>>> inventories = new LinkedHashMap<>();
        for (IStorageNode node : storageNodes) {
            if (node.getNetwork() != this || node.getLevel() == null
                    || !node.getLevel().isLoaded(node.getBlockPos())) continue;
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) continue;
            BlockPos canonicalPos = node.getCanonicalTargetPos();
            InventoryLocation inventory = new InventoryLocation(node.getLevel(),
                    canonicalPos != null ? canonicalPos : node.getBlockPos());
            inventories.computeIfAbsent(inventory, ignored -> new ArrayList<>()).add(
                    new AtomicResourcePayment.Source<>(handler, resource -> node.canExtract(resource.toStack())));
        }
        for (var iface : interfaces) {
            if (iface == null || iface.isRemoved() || iface.getNetwork() != this || iface.getLevel() == null
                    || !iface.getLevel().isLoaded(iface.getBlockPos())) continue;
            InventoryLocation inventory = new InventoryLocation(iface.getLevel(), iface.getBlockPos());
            inventories.computeIfAbsent(inventory, ignored -> new ArrayList<>()).add(
                    new AtomicResourcePayment.Source<>(VanillaContainerWrapper.of(iface.getBufferInventory()), resource -> true));
        }
        // Different faces may expose different subsets of one inventory. Retain
        // those views rather than treating the first face as the whole container.
        // The shared transaction sees already-decreased backing amounts, including
        // through aliases; repeated handler objects are additionally deduplicated.
        return inventories.values().stream().flatMap(Collection::stream).toList();
    }

    /**
     * Aggregates all unique items available in connected storage nodes.
     * Merges stacks of identical items into larger counts.
     * Deduplicates multiple storage buses connected to the same container or double chest.
     */
    public List<ItemStack> getAllStoredItems() {
        if (!active) return Collections.emptyList();

        Map<ItemKey, ItemStack> merged = new LinkedHashMap<>();
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        for (IStorageNode node : storageNodes) {
            BlockPos canonical = node.getCanonicalTargetPos();
            if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                continue; // Skip duplicate storage bus attached to the same container / double chest
            }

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
     * Deduplicates multiple storage buses connected to the same container or double chest.
     */
    public ItemStack insertItem(ItemStack stack, boolean simulate) {
        if (!active || stack.isEmpty()) return stack;

        ItemStack remaining = stack.copy();
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        for (IStorageNode node : storageNodes) {
            BlockPos canonical = node.getCanonicalTargetPos();
            if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                continue;
            }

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
     * Deduplicates multiple storage buses connected to the same container or double chest.
     */
    public ItemStack extractItem(ItemStack target, int amount, boolean simulate) {
        if (!active || target.isEmpty() || amount <= 0) return ItemStack.EMPTY;

        int needed = amount;
        ItemStack extractedTotal = ItemStack.EMPTY;
        ItemResource targetResource = ItemResource.of(target);
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        try (Transaction tx = Transaction.openRoot()) {
            for (IStorageNode node : storageNodes) {
                BlockPos canonical = node.getCanonicalTargetPos();
                if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                    continue;
                }

                if (!node.canExtract(target)) continue;
                ResourceHandler<ItemResource> handler = node.getItemHandler();
                if (handler == null) continue;

                for (int slot = 0; slot < handler.size(); slot++) {
                    ItemResource inSlot = handler.getResource(slot);
                    if (inSlot != null && !inSlot.isEmpty()) {
                        boolean matches = inSlot.equals(targetResource) ||
                                (target.isComponentsPatchEmpty() && inSlot.getItem() == target.getItem());
                        if (matches) {
                            int extracted = handler.extract(slot, inSlot, needed, tx);
                            if (extracted > 0) {
                                if (extractedTotal.isEmpty()) {
                                    extractedTotal = inSlot.toStack(extracted);
                                } else {
                                    extractedTotal.grow(extracted);
                                }
                                needed -= extracted;
                                if (needed <= 0) {
                                    break;
                                }
                            }
                        }
                    }
                }
                if (needed <= 0) break;
            }

            if (!simulate && !extractedTotal.isEmpty()) {
                tx.commit();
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
