package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentEnergy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.*;

/** Represents a single connected resource network managed by a Controller. */
public class ResourceNetwork {
    private final Level level;
    private final BlockPos controllerPos;
    private final Set<BlockPos> connectedNodes = new HashSet<>();
    private final Set<INetworkNode> allNodes = new HashSet<>();
    private final List<IStorageNode> storageNodes = new ArrayList<>();
    private final List<ImportBusBlockEntity> importBuses = new ArrayList<>();
    private final List<ExportBusBlockEntity> exportBuses = new ArrayList<>();
    private final List<CrafterBlockEntity> crafters = new ArrayList<>();
    private final List<InterfaceBlockEntity> interfaces = new ArrayList<>();
    private final List<WirelessTransceiverBlockEntity> transceivers = new ArrayList<>();
    private final List<PatternStorageBlockEntity> patternStorages = new ArrayList<>();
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

    public ControllerBlockEntity getController() {
        if (level != null && level.isLoaded(controllerPos)) {
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = level.getBlockEntity(controllerPos);
            if (blockEntity instanceof ControllerBlockEntity controller) {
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
            for (WirelessTransceiverBlockEntity t : transceivers) {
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
            if (node != null && !(node instanceof CableBlockEntity)) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    /** Sum drawer upkeep before rounding: a fractional saving applies across every drawer. */
    public double getFunctionalEnergyDrain() {
        int drawers = 0;
        for (INetworkNode node : allNodes) {
            if (node instanceof StorageDrawerBlockEntity) {
                drawers++;
            }
        }
        var controller = getController();
        double discount = controller == null ? 0.0 : controller.getDrawerEnergyDiscount();
        return DevelopmentEnergy.nodeDrain(getFunctionalNodeCount(), drawers, discount);
    }

    public int getWirelessDrain() {
        int total = 0;
        Set<String> processedLinks = new HashSet<>();
        for (WirelessTransceiverBlockEntity t : transceivers) {
            if (t != null && !t.isRemoved() && t.isLinkedAndActive() && t.getLevel() != null) {
                String dim1 = t.getLevel().dimension().identifier().toString();
                BlockPos p1 = t.getBlockPos();
                for (WirelessTransceiverBlockEntity.TargetLink target : t.getTargets()) {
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
        return (int) crafters.stream().filter(crafter -> crafter != null && !crafter.isRemoved()).count();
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
        return (int) patternStorages.stream().filter(pattern -> pattern != null && !pattern.isRemoved()).count();
    }

    public List<PatternStorageBlockEntity> getPatternStorages() {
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
        if (node instanceof ImportBusBlockEntity importBus) {
            if (!importBuses.contains(importBus)) {
                importBuses.add(importBus);
            }
        }
        if (node instanceof ExportBusBlockEntity exportBus) {
            if (!exportBuses.contains(exportBus)) {
                exportBuses.add(exportBus);
            }
        }
        if (node instanceof CrafterBlockEntity crafter) {
            if (!crafters.contains(crafter)) {
                crafters.add(crafter);
            }
        }
        if (node instanceof InterfaceBlockEntity networkInterface) {
            if (!interfaces.contains(networkInterface)) {
                interfaces.add(networkInterface);
            }
        }
        if (node instanceof WirelessTransceiverBlockEntity transceiver) {
            if (!transceivers.contains(transceiver)) {
                transceivers.add(transceiver);
            }
        }
        if (node instanceof PatternStorageBlockEntity storage) {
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
        if (node instanceof ImportBusBlockEntity importBus) {
            importBuses.remove(importBus);
        }
        if (node instanceof ExportBusBlockEntity exportBus) {
            exportBuses.remove(exportBus);
        }
        if (node instanceof CrafterBlockEntity crafter) {
            crafters.remove(crafter);
        }
        if (node instanceof InterfaceBlockEntity networkInterface) {
            interfaces.remove(networkInterface);
        }
        if (node instanceof WirelessTransceiverBlockEntity transceiver) {
            transceivers.remove(transceiver);
        }
        if (node instanceof PatternStorageBlockEntity storage) {
            patternStorages.remove(storage);
        }
    }

    public List<PatternData> getAllAvailablePatterns() {
        if (!active) {
            return Collections.emptyList();
        }
        List<PatternData> list = new ArrayList<>();
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                for (PatternData pattern : crafter.getAvailablePatterns()) {
                    boolean duplicate = false;
                    for (PatternData existing : list) {
                        if (ItemStack.isSameItemSameComponents(existing.output(), pattern.output())) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) {
                        list.add(pattern);
                    }
                }
            }
        }
        // Also ensure patterns from connected Pattern Storages are included if there is at least one active crafter
        if (!crafters.isEmpty()) {
            for (PatternStorageBlockEntity storage : patternStorages) {
                if (storage != null && !storage.isRemoved()) {
                    for (PatternData pattern : storage.getValidPatterns()) {
                        boolean duplicate = false;
                        for (PatternData existing : list) {
                            if (ItemStack.isSameItemSameComponents(existing.output(), pattern.output())) {
                                duplicate = true;
                                break;
                            }
                        }
                        if (!duplicate) {
                            list.add(pattern);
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
            if (stack == null || stack.isEmpty() || count <= 0) {
                return;
            }
            ItemKey key = new ItemKey(stack);
            takenResources.put(key, takenResources.getOrDefault(key, 0) + count);
            sampleResources.putIfAbsent(key, stack.copyWithCount(1));
        }

        public List<CraftResourceRecord> getTakenResourceRecords() {
            List<CraftResourceRecord> list = new ArrayList<>();
            for (Map.Entry<ItemKey, Integer> entry : takenResources.entrySet()) {
                ItemStack sample = sampleResources.get(entry.getKey());
                if (sample != null && !sample.isEmpty()) {
                    list.add(new CraftResourceRecord(jobId, sample.copyWithCount(entry.getValue()), entry.getValue()));
                }
            }
            return list;
        }
    }

    private int nextJobId = 1;
    private final Map<Integer, CraftJob> activeJobs = new LinkedHashMap<>();

    public void recordResourceTakenForJob(int jobId, ItemStack stack, int count) {
        if (jobId <= 0 || stack == null || stack.isEmpty() || count <= 0) {
            return;
        }
        CraftJob job = activeJobs.get(jobId);
        if (job != null) {
            job.addTakenResource(stack, count);
        }
    }

    public List<CraftResourceRecord> getAllTakenResources() {
        if (!active) {
            return Collections.emptyList();
        }
        List<CraftResourceRecord> list = new ArrayList<>();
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

    public List<ActiveCraftRecord> getActiveCraftJobs() {
        if (!active) {
            return Collections.emptyList();
        }

        // 0. Auto-recover any jobs from crafters that might be missing from activeJobs (e.g. after world reload)
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJobId() > 0 && crafter.getCurrentJob() != null) {
                    int cJobId = crafter.getCurrentJobId();
                    activeJobs.putIfAbsent(
                            cJobId,
                            new CraftJob(
                                    cJobId,
                                    crafter.getCurrentJob().output(),
                                    crafter.getTotalCount()
                                            * Math.max(1, crafter.getCurrentJob().output().getCount())));
                    nextJobId = Math.max(nextJobId, cJobId + 1);
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.jobId() > 0 && queuedCraft.pattern() != null && queuedCraft.pattern().isValid()) {
                        activeJobs.putIfAbsent(
                                queuedCraft.jobId(),
                                new CraftJob(
                                        queuedCraft.jobId(),
                                        queuedCraft.pattern().output(),
                                        queuedCraft.totalCount()
                                                * Math.max(1, queuedCraft.pattern().output().getCount())));
                        nextJobId = Math.max(nextJobId, queuedCraft.jobId() + 1);
                    }
                }
            }
        }

        // Check which jobs still have active or queued tasks across crafters
        Set<Integer> activeJobIds = new HashSet<>();
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJobId() > 0) {
                    activeJobIds.add(crafter.getCurrentJobId());
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.jobId() > 0) {
                        activeJobIds.add(queuedCraft.jobId());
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
            for (CrafterBlockEntity crafter : crafters) {
                if (crafter != null && !crafter.isRemoved()) {
                    if (crafter.isBusy() && crafter.getCurrentJobId() == job.jobId && crafter.getCurrentJob() != null) {
                        if (ItemStack.isSameItemSameComponents(crafter.getCurrentJob().output(), job.rootOutput)) {
                            rootRem += crafter.getRemainingCount() * rootPerCraft;
                        }
                    }
                    for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                        if (queuedCraft.jobId() == job.jobId && queuedCraft.pattern() != null) {
                            if (ItemStack.isSameItemSameComponents(queuedCraft.pattern().output(), job.rootOutput)) {
                                rootRem += queuedCraft.count() * rootPerCraft;
                            }
                        }
                    }
                }
            }
            job.rootRemaining = Math.min(job.rootTotal, rootRem);
        }

        List<ActiveCraftRecord> records = new ArrayList<>();

        for (CraftJob job : activeJobs.values()) {
            // 1. Add ALL crafters currently actively working on tasks for this job (parallel execution!)
            for (CrafterBlockEntity crafter : crafters) {
                if (crafter != null
                        && !crafter.isRemoved()
                        && crafter.isBusy()
                        && crafter.getCurrentJobId() == job.jobId
                        && crafter.getCurrentJob() != null) {
                    ItemStack currentStepOutput = crafter.getCurrentJob().output();
                    boolean isSub = !ItemStack.isSameItemSameComponents(currentStepOutput, job.rootOutput);
                    int status;
                    if (crafter.isWaitingForResources()) {
                        status = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                    } else if (crafter.isWaitingForMachine()) {
                        status = ActiveCraftRecord.STATUS_WAITING_MACHINE;
                    } else if (crafter.isWaitingForOutput()) {
                        status = ActiveCraftRecord.STATUS_WAITING_RETURN;
                    } else if (crafter.getCurrentJob() != null && crafter.getCurrentJob().isProcessing()) {
                        status = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                    } else {
                        status = ActiveCraftRecord.STATUS_ACTIVE;
                    }
                    records.add(
                            new ActiveCraftRecord(
                                    job.jobId,
                                    crafter.getBlockPos(),
                                    job.rootOutput,
                                    job.rootRemaining,
                                    job.rootTotal,
                                    currentStepOutput,
                                    crafter.getRemainingCount(),
                                    crafter.getTotalCount(),
                                    crafter.getProgress(),
                                    crafter.getSpeedDelay(),
                                    isSub,
                                    status));
                }
            }

            // 2. Add ALL queued tasks waiting for this job across crafters
            for (CrafterBlockEntity crafter : crafters) {
                if (crafter != null && !crafter.isRemoved()) {
                    for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                        if (queuedCraft.jobId() == job.jobId
                                && queuedCraft.pattern() != null
                                && queuedCraft.pattern().isValid()) {
                            ItemStack stepOutput = queuedCraft.pattern().output();
                            boolean isSub = !ItemStack.isSameItemSameComponents(stepOutput, job.rootOutput);
                            records.add(
                                    new ActiveCraftRecord(
                                            job.jobId,
                                            crafter.getBlockPos(),
                                            job.rootOutput,
                                            job.rootRemaining,
                                            job.rootTotal,
                                            stepOutput,
                                            queuedCraft.count(),
                                            queuedCraft.totalCount(),
                                            0,
                                            crafter.getSpeedDelay(),
                                            isSub,
                                            ActiveCraftRecord.STATUS_QUEUED));
                        }
                    }
                }
            }
        }

        // 3. Standalone crafters not associated with a specific job
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null
                    && !crafter.isRemoved()
                    && crafter.isBusy()
                    && crafter.getCurrentJob() != null
                    && crafter.getCurrentJobId() == 0) {
                int status;
                if (crafter.isWaitingForResources()) {
                    status = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                } else if (crafter.isWaitingForMachine()) {
                    status = ActiveCraftRecord.STATUS_WAITING_MACHINE;
                } else if (crafter.isWaitingForOutput()) {
                    status = ActiveCraftRecord.STATUS_WAITING_RETURN;
                } else if (crafter.getCurrentJob() != null && crafter.getCurrentJob().isProcessing()) {
                    status = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                } else {
                    status = ActiveCraftRecord.STATUS_ACTIVE;
                }
                records.add(
                        new ActiveCraftRecord(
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
                                status));
            }
        }

        return records;
    }

    public boolean cancelJob(int jobId) {
        if (!active) {
            return false;
        }
        activeJobs.remove(jobId);
        boolean cancelled = false;
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelJob(jobId);
                cancelled = true;
            }
        }
        return cancelled;
    }

    public void cancelAllJobs() {
        if (!active) {
            return;
        }
        activeJobs.clear();
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelCraft();
            }
        }
    }

    public boolean cancelCraft(BlockPos crafterPos) {
        for (CrafterBlockEntity crafter : crafters) {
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
        if (!active || targetItem == null || targetItem.isEmpty() || count <= 0) {
            return false;
        }
        for (PatternData subPattern : getAllAvailablePatterns()) {
            if (subPattern != null
                    && subPattern.isValid()
                    && ItemStack.isSameItemSameComponents(subPattern.output(), targetItem)) {
                return scheduleCraft(jobId, subPattern, count);
            }
        }
        return false;
    }

    public boolean requestCraft(PatternData pattern, int count) {
        if (!active || pattern == null || !pattern.isValid() || count <= 0) {
            return false;
        }

        int jobId = nextJobId++;
        CraftJob job = new CraftJob(jobId, pattern.output().copy(), count);
        activeJobs.put(jobId, job);

        boolean scheduled = scheduleCraft(jobId, pattern, count);
        if (!scheduled) {
            activeJobs.remove(jobId);
        }
        return scheduled;
    }

    private boolean scheduleCraft(int jobId, PatternData pattern, int count) {
        if (!active || pattern == null || !pattern.isValid() || count <= 0) {
            return false;
        }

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
                for (PatternData subPattern : getAllAvailablePatterns()) {
                    if (subPattern != null
                            && subPattern.isValid()
                            && (ItemStack.isSameItemSameComponents(subPattern.output(), sample)
                                    || (sample.isComponentsPatchEmpty() && subPattern.output().is(sample.getItem())))) {
                        scheduleCraft(jobId, subPattern, deficit);
                        break;
                    }
                }
            }
        }

        // Parallel crafting distribution: find all crafters with this pattern
        List<CrafterBlockEntity> availableCrafters = new ArrayList<>();
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved() && crafter.canCraft(pattern)) {
                availableCrafters.add(crafter);
            }
        }

        if (availableCrafters.isEmpty()) {
            return false;
        }

        // Evenly balance cycles across available crafters based on their current workload (greedy min-workload)
        int crafterCount = availableCrafters.size();
        int[] workloads = new int[crafterCount];
        int[] assignedCycles = new int[crafterCount];

        for (int i = 0; i < crafterCount; i++) {
            var crafter = availableCrafters.get(i);
            int currentWork = crafter.isBusy() ? crafter.getRemainingCount() : 0;
            for (var queuedCraft : crafter.getJobQueue()) {
                currentWork += queuedCraft.count();
            }
            workloads[i] = currentWork;
        }

        for (int step = 0; step < cyclesNeeded; step++) {
            int leastBusyCrafterIndex = 0;
            int lowestWorkload = Integer.MAX_VALUE;
            for (int i = 0; i < crafterCount; i++) {
                int totalLoad = workloads[i] + assignedCycles[i];
                if (totalLoad < lowestWorkload) {
                    lowestWorkload = totalLoad;
                    leastBusyCrafterIndex = i;
                }
            }
            assignedCycles[leastBusyCrafterIndex]++;
        }

        boolean anyScheduled = false;
        for (int i = 0; i < crafterCount; i++) {
            if (assignedCycles[i] > 0) {
                boolean started = availableCrafters.get(i).startCraft(jobId, pattern, assignedCycles[i]);
                if (started) {
                    anyScheduled = true;
                }
            }
        }

        return anyScheduled;
    }

    public int getStoredCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ItemStack storedStack : getAllStoredItems()) {
            if (ItemStack.isSameItemSameComponents(storedStack, target)
                    || (target.isComponentsPatchEmpty() && storedStack.is(target.getItem()))) {
                total += storedStack.getCount();
            }
        }
        return total;
    }

    public int getInFlightCraftCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJob() != null) {
                    if (ItemStack.isSameItemSameComponents(crafter.getCurrentJob().output(), target)
                            || (target.isComponentsPatchEmpty()
                                    && crafter.getCurrentJob().output().is(target.getItem()))) {
                        count += crafter.getRemainingCount() * crafter.getCurrentJob().output().getCount();
                    }
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.pattern() != null
                            && (ItemStack.isSameItemSameComponents(queuedCraft.pattern().output(), target)
                                    || (target.isComponentsPatchEmpty()
                                            && queuedCraft.pattern().output().is(target.getItem())))) {
                        count += queuedCraft.count() * queuedCraft.pattern().output().getCount();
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
     * Pays an entire server-provided controller upgrade cost, or pays nothing. Unlike extractItem, this always requires
     * exact components and never commits a partial result. The caller must validate the menu, upgrade and current
     * level.
     */
    public boolean consumeUpgradeCost(List<ItemStack> costs, boolean simulate) {
        if (!canAccessUpgradeResources() || costs == null || costs.size() > 128) {
            return false;
        }
        List<AtomicResourcePayment.Requirement<ItemResource>> requirements = new ArrayList<>();
        for (ItemStack cost : costs) {
            if (cost == null || cost.isEmpty() || cost.getCount() <= 0) {
                return false;
            }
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
        if (!canAccessUpgradeResources() || target == null || target.isEmpty()) {
            return 0;
        }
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
        if (!canAccessUpgradeResources()
                || itemId == null
                || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(itemId)) {
            return 0;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(itemId);
        if (item == net.minecraft.world.item.Items.AIR) {
            return 0;
        }
        List<AtomicResourcePayment.Source<ItemResource>> sources;
        try {
            sources = upgradePaymentSources();
        } catch (RuntimeException unavailableHandler) {
            return 0;
        }
        return AtomicResourcePayment.countMatching(sources, resource -> resource.getItem() == item);
    }

    private boolean canAccessUpgradeResources() {
        return active
                && level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && level.isLoaded(controllerPos)
                && getController() != null;
    }

    private record InventoryLocation(Level level, BlockPos canonicalPos) {}

    /** Loaded, extraction-policy-aware handler views; only available on the owning server thread. */
    public List<AtomicResourcePayment.Source<ItemResource>> getContributionSources() {
        return canAccessUpgradeResources() ? upgradePaymentSources() : List.of();
    }

    private List<AtomicResourcePayment.Source<ItemResource>> upgradePaymentSources() {
        Map<InventoryLocation, List<AtomicResourcePayment.Source<ItemResource>>> inventories = new LinkedHashMap<>();
        for (IStorageNode node : storageNodes) {
            if (node.getNetwork() != this || node.getLevel() == null || !node.getLevel().isLoaded(node.getBlockPos())) {
                continue;
            }
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) {
                continue;
            }
            BlockPos canonicalPos = node.getCanonicalTargetPos();
            InventoryLocation inventory =
                    new InventoryLocation(node.getLevel(), canonicalPos != null ? canonicalPos : node.getBlockPos());
            inventories
                    .computeIfAbsent(inventory, ignored -> new ArrayList<>())
                    .add(new AtomicResourcePayment.Source<>(handler, resource -> node.canExtract(resource.toStack())));
        }
        for (var networkInterface : interfaces) {
            if (networkInterface == null
                    || networkInterface.isRemoved()
                    || networkInterface.getNetwork() != this
                    || networkInterface.getLevel() == null
                    || !networkInterface.getLevel().isLoaded(networkInterface.getBlockPos())) {
                continue;
            }
            InventoryLocation inventory =
                    new InventoryLocation(networkInterface.getLevel(), networkInterface.getBlockPos());
            inventories
                    .computeIfAbsent(inventory, ignored -> new ArrayList<>())
                    .add(
                            new AtomicResourcePayment.Source<>(
                                    VanillaContainerWrapper.of(networkInterface.getBufferInventory()),
                                    resource -> true));
        }
        // Different faces may expose different subsets of one inventory. Retain
        // those views rather than treating the first face as the whole container.
        // The shared transaction sees already-decreased backing amounts, including
        // through aliases; repeated handler objects are additionally deduplicated.
        return inventories.values().stream().flatMap(Collection::stream).toList();
    }

    /**
     * Aggregates all unique items available in connected storage nodes. Merges stacks of identical items into larger
     * counts. Deduplicates multiple storage buses connected to the same container or double chest.
     */
    public List<ItemStack> getAllStoredItems() {
        if (!active) {
            return Collections.emptyList();
        }

        Map<ItemKey, ItemStack> merged = new LinkedHashMap<>();
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        for (IStorageNode node : storageNodes) {
            BlockPos canonical = node.getCanonicalTargetPos();
            if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                continue; // Skip duplicate storage bus attached to the same container / double chest
            }

            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) {
                continue;
            }

            for (int slot = 0; slot < handler.size(); slot++) {
                ItemStack inSlot = ItemUtil.getStack(handler, slot);
                if (inSlot.isEmpty()) {
                    continue;
                }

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
     * Inserts an item into connected storage nodes, starting from highest priority. Deduplicates multiple storage buses
     * connected to the same container or double chest.
     */
    public ItemStack insertItem(ItemStack stack, boolean simulate) {
        if (!active || stack.isEmpty()) {
            return stack;
        }

        ItemStack remaining = stack.copy();
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        for (IStorageNode node : storageNodes) {
            BlockPos canonical = node.getCanonicalTargetPos();
            if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                continue;
            }

            if (!node.canInsert(remaining)) {
                continue;
            }
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null) {
                continue;
            }

            remaining = ItemUtil.insertItemReturnRemaining(handler, remaining, simulate, null);
            if (remaining.isEmpty()) {
                break;
            }
        }

        return remaining;
    }

    /** Inserts under the caller's transaction so a machine can atomically withdraw its finite output buffer. */
    public ItemStack insertItem(ItemStack stack, TransactionContext transaction) {
        if (!canAccessUpgradeResources() || stack.isEmpty()) {
            return stack.copy();
        }
        ItemResource resource = ItemResource.of(stack);
        int remaining = stack.getCount();
        Set<ResourceHandler<ItemResource>> visitedHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IStorageNode node : storageNodes) {
            if (node.getNetwork() != this
                    || node.getLevel() == null
                    || !node.getLevel().isLoaded(node.getBlockPos())
                    || !node.canInsert(resource.toStack(remaining))) {
                continue;
            }
            BlockPos canonical = node.getCanonicalTargetPos();
            if (canonical != null && !node.getLevel().isLoaded(canonical)) {
                continue;
            }
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null || !visitedHandlers.add(handler)) {
                continue;
            }
            // Faces may expose different slots. The shared transaction sees prior insertions
            // through aliases, so retaining those views cannot overfill the inventory.
            for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
                int inserted = handler.insert(slot, resource, remaining, transaction);
                if (inserted < 0 || inserted > remaining) {
                    throw new IllegalStateException("Storage handler returned an invalid insertion amount");
                }
                remaining -= inserted;
            }
            if (remaining == 0) {
                break;
            }
        }
        return remaining == 0 ? ItemStack.EMPTY : resource.toStack(remaining);
    }

    /**
     * Extracts an item matching the target from storage nodes. Deduplicates multiple storage buses connected to the
     * same container or double chest.
     */
    public ItemStack extractItem(ItemStack target, int amount, boolean simulate) {
        if (!active || target.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }

        int needed = amount;
        ItemStack extractedTotal = ItemStack.EMPTY;
        ItemResource targetResource = ItemResource.of(target);
        Set<InventoryLocation> visitedInventories = new HashSet<>();

        try (Transaction transaction = Transaction.openRoot()) {
            for (IStorageNode node : storageNodes) {
                BlockPos canonical = node.getCanonicalTargetPos();
                if (canonical != null && !visitedInventories.add(new InventoryLocation(node.getLevel(), canonical))) {
                    continue;
                }

                if (!node.canExtract(target)) {
                    continue;
                }
                ResourceHandler<ItemResource> handler = node.getItemHandler();
                if (handler == null) {
                    continue;
                }

                for (int slot = 0; slot < handler.size(); slot++) {
                    ItemResource inSlot = handler.getResource(slot);
                    if (inSlot != null && !inSlot.isEmpty()) {
                        boolean matches =
                                inSlot.equals(targetResource)
                                        || (target.isComponentsPatchEmpty() && inSlot.getItem() == target.getItem());
                        if (matches) {
                            int extracted = handler.extract(slot, inSlot, needed, transaction);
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
                if (needed <= 0) {
                    break;
                }
            }

            if (!simulate && !extractedTotal.isEmpty()) {
                transaction.commit();
            }
        }

        return extractedTotal;
    }

    /** Helper key for grouping identical items in network summary. */
    public record ItemKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }
            ItemKey itemKey = (ItemKey) o;
            return ItemStack.isSameItemSameComponents(stack, itemKey.stack);
        }

        @Override
        public int hashCode() {
            return Objects.hash(stack.getItem(), stack.getComponents());
        }
    }
}
