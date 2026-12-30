package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorConfig;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorEnergyCalculator;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEnergyCalculator;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentEnergy;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconKind;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.telemetry.NetworkTelemetryTracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/** Represents a single connected resource network managed by a Controller. */
public class ResourceNetwork {
    public static final int MAX_CRAFT_REQUEST_COUNT = 1000;
    private static final int MAX_CRAFT_PLAN_STEPS = 1024;
    private static final int MAX_CRAFT_DEPENDENCY_DEPTH = 64;
    private static final int GATEWAY_CACHE_TTL_TICKS = 5;
    private static final int GATEWAY_ENERGY_PER_BLOCK = 16;
    private static final ThreadLocal<Set<ResourceNetwork>> ACTIVE_GATEWAY_TRAVERSAL =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    public record GatewaySlot(ItemResource resource, long amount) {}

    public record FluidEntry(FluidResource resource, long amount) {}

    public record ChemicalEntry(ChemicalResource resource, long amount) {}

    public record PoolSummary(NetworkPoolType type, long stored, long capacity, long netRatePerTick, int nodeCount) {}

    public record RedstoneChannelSummary(int matchedBeacons, int activeBeacons) {}

    private record ResolvedFluidEndpoint(
            NetworkGraph.NodeLocation location,
            int priority,
            ResourceHandler<FluidResource> handler,
            @Nullable StorageBusBlockEntity sourceBus) {}

    private record ResolvedChemicalEndpoint(
            NetworkGraph.NodeLocation location,
            int priority,
            IChemicalStorageHandler handler,
            @Nullable StorageBusBlockEntity sourceBus) {}

    private final Level level;
    private final BlockPos controllerPos;
    private final Set<BlockPos> connectedNodes = new HashSet<>();
    private final Set<INetworkNode> allNodes = new HashSet<>();
    private final List<IStorageNode> storageNodes = new ArrayList<>();
    private final List<IFluidStorageNode> fluidStorageNodes = new ArrayList<>();
    private final List<IChemicalStorageNode> chemicalStorageNodes = new ArrayList<>();
    private final List<INetworkPoolNode> poolNodes = new ArrayList<>();
    private final List<ImportBusBlockEntity> importBuses = new ArrayList<>();
    private final List<ExportBusBlockEntity> exportBuses = new ArrayList<>();
    private final List<CrafterBlockEntity> crafters = new ArrayList<>();
    private final List<InterfaceBlockEntity> interfaces = new ArrayList<>();
    private final List<WirelessTransceiverBlockEntity> transceivers = new ArrayList<>();
    private final List<PatternStorageBlockEntity> patternStorages = new ArrayList<>();
    private final List<NetworkGatewayBlockEntity> gateways = new ArrayList<>();
    private final List<NetworkAnchorBlockEntity> anchors = new ArrayList<>();
    private final List<RedstoneBeaconBlockEntity> redstoneBeacons = new ArrayList<>();
    private final NetworkTelemetryTracker telemetry = new NetworkTelemetryTracker();
    private final Set<LogisticPipeBlockEntity> syncedPipes = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Integer> syncedPipeBranchActiveEndpoints = new ArrayList<>();
    private final Map<ResourceKey<Level>, Set<ChunkPos>> networkChunks = new LinkedHashMap<>();
    private List<GatewaySlot> gatewaySnapshotCache = List.of();
    private long gatewayCacheTick = Long.MIN_VALUE;
    private boolean gatewayCacheDirty = true;
    private final SnapshotJournal<Boolean> gatewayCacheJournal =
            new SnapshotJournal<>() {
                @Override
                protected Boolean createSnapshot() {
                    return Boolean.TRUE;
                }

                @Override
                protected void revertToSnapshot(Boolean snapshot) {}

                @Override
                protected void onRootCommit(Boolean snapshot) {
                    invalidateGatewayCache();
                }
            };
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
            if (!active) {
                for (NetworkAnchorBlockEntity anchor : List.copyOf(anchors)) {
                    if (anchor != null && !anchor.isRemoved()) {
                        anchor.onNetworkDeactivated();
                    }
                }
            }
            for (LogisticPipeBlockEntity pipe : List.copyOf(syncedPipes)) {
                if (pipe != null && !pipe.isRemoved()) {
                    pipe.syncToClient();
                }
            }
            for (RedstoneBeaconBlockEntity beacon : List.copyOf(redstoneBeacons)) {
                if (beacon != null && !beacon.isRemoved()) {
                    beacon.syncPowerAndState(true);
                }
            }
        }
    }

    public Set<BlockPos> getConnectedNodes() {
        return connectedNodes;
    }

    public List<INetworkNode> getAllNodesSnapshot() {
        return List.copyOf(allNodes);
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

    /** Sum native storage upkeep before rounding so fractional savings apply across all endpoints. */
    public double getFunctionalEnergyDrain() {
        int drawers = 0;
        int extraDrain = 0;
        for (INetworkNode node : allNodes) {
            if (node instanceof INetworkStorageEndpoint
                    || node instanceof IFluidStorageNode
                    || node instanceof IChemicalStorageNode
                    || node instanceof INetworkPoolNode) {
                drawers++;
            } else if (node instanceof SpawnSuppressorBlockEntity suppressor && !suppressor.isRemoved()) {
                extraDrain += suppressor.getEnergyDrainPerTick();
            }
        }
        var controller = getController();
        double discount = controller == null ? 0.0 : controller.getDrawerEnergyDiscount();
        return DevelopmentEnergy.nodeDrain(getFunctionalNodeCount(), drawers, discount) + extraDrain;
    }

    public int getWirelessDrain() {
        int total = 0;
        Set<String> processedLinks = new HashSet<>();
        for (WirelessTransceiverBlockEntity t : transceivers) {
            if (t != null && !t.isRemoved() && t.isLinkedAndActive() && t.getLevel() != null) {
                String dim1 = t.getLevel().dimension().identifier().toString();
                BlockPos p1 = t.getBlockPos();
                for (var resolved : t.resolveTargets(t.getLevel().getServer())) {
                    var target =
                            new WirelessTransceiverBlockEntity.TargetLink(resolved.level().dimension(), resolved.pos());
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

    public int getGatewayCount() {
        return (int) gateways.stream().filter(gateway -> gateway != null && !gateway.isRemoved()).count();
    }

    public int getGatewayDrain() {
        return getGatewayCount() * GATEWAY_ENERGY_PER_BLOCK;
    }

    public void recordNetworkChunk(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return;
        }
        networkChunks.computeIfAbsent(dimension, ignored -> new LinkedHashSet<>()).add(ChunkPos.containing(pos));
    }

    public Map<ResourceKey<Level>, Set<ChunkPos>> getNetworkChunks() {
        Map<ResourceKey<Level>, Set<ChunkPos>> copy = new LinkedHashMap<>();
        for (Map.Entry<ResourceKey<Level>, Set<ChunkPos>> entry : networkChunks.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableSet(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    public int getNetworkChunkCount() {
        int total = 0;
        for (Set<ChunkPos> chunks : networkChunks.values()) {
            total += chunks.size();
        }
        return total;
    }

    public int getCappedAnchorChunkCount() {
        return Math.min(getNetworkChunkCount(), AnchorConfig.maxChunksPerAnchor());
    }

    public List<NetworkAnchorBlockEntity> getAnchorsSnapshot() {
        return List.copyOf(anchors);
    }

    public List<RedstoneBeaconBlockEntity> getRedstoneBeaconsSnapshot() {
        return List.copyOf(redstoneBeacons);
    }

    public NetworkTelemetryTracker getTelemetry() {
        return telemetry;
    }

    public RedstoneChannelSummary getRedstoneChannelSummary(@Nullable String channelFilter) {
        int matched = 0;
        int activeCount = 0;
        for (RedstoneBeaconBlockEntity beacon : redstoneBeacons) {
            if (beacon == null || beacon.isRemoved() || !beacon.matchesChannel(channelFilter)) {
                continue;
            }
            matched++;
            if (beacon.isEffectivelyPowered()) {
                activeCount++;
            }
        }
        return new RedstoneChannelSummary(matched, activeCount);
    }

    /**
     * Synchronously toggles or pulses all connected Redstone Beacons matching {@code channelFilter} (blank = all).
     * Returns the updated channel summary after activation.
     */
    public RedstoneChannelSummary toggleRedstoneChannel(@Nullable String channelFilter) {
        List<RedstoneBeaconBlockEntity> targets = new ArrayList<>();
        boolean anyToggleOff = false;
        for (RedstoneBeaconBlockEntity beacon : redstoneBeacons) {
            if (beacon == null
                    || beacon.isRemoved()
                    || beacon.getLogicKind() != LogicBeaconKind.MANUAL
                    || !beacon.matchesChannel(channelFilter)) {
                continue;
            }
            targets.add(beacon);
            if (!beacon.getMode().isPulse() && !beacon.isActive()) {
                anyToggleOff = true;
            }
        }
        if (targets.isEmpty()) {
            return new RedstoneChannelSummary(0, 0);
        }
        for (RedstoneBeaconBlockEntity beacon : targets) {
            beacon.setSynchronizedState(anyToggleOff);
        }
        return getRedstoneChannelSummary(channelFilter);
    }

    /** Returns the highest incoming redstone level (0..15) broadcast on a wireless network radio channel. */
    public int getRadioChannelSignal(@Nullable String channelName) {
        if (!isActive() || channelName == null || channelName.isBlank()) {
            return 0;
        }
        String needle = channelName.strip();
        int maxSignal = 0;
        for (RedstoneBeaconBlockEntity beacon : redstoneBeacons) {
            if (beacon == null || beacon.isRemoved() || beacon.getLogicKind() != LogicBeaconKind.RADIO_TRANSMITTER) {
                continue;
            }
            if (beacon.getChannel().equalsIgnoreCase(needle)) {
                maxSignal = Math.max(maxSignal, beacon.getTransmittedRadioSignal());
                if (maxSignal >= 15) {
                    return 15;
                }
            }
        }
        return maxSignal;
    }

    /** Immediately updates all wireless Radio Receivers listening to {@code channelName} in this network. */
    public void notifyRadioChannelChanged(@Nullable String channelName) {
        if (channelName == null || channelName.isBlank()) {
            return;
        }
        String needle = channelName.strip();
        for (RedstoneBeaconBlockEntity beacon : List.copyOf(redstoneBeacons)) {
            if (beacon == null || beacon.isRemoved() || beacon.getLogicKind() != LogicBeaconKind.RADIO_RECEIVER) {
                continue;
            }
            if (beacon.listensToRadioChannel(needle)) {
                beacon.evaluateAutomaticNow(false);
            }
        }
    }

    public NetworkAnchorBlockEntity getPrimaryAnchor() {
        NetworkAnchorBlockEntity best = null;
        for (NetworkAnchorBlockEntity candidate : anchors) {
            if (candidate == null || candidate.isRemoved() || candidate.getLevel() == null) {
                continue;
            }
            if (best == null || compareAnchors(candidate, best) < 0) {
                best = candidate;
            }
        }
        return best;
    }

    private static int compareAnchors(NetworkAnchorBlockEntity first, NetworkAnchorBlockEntity second) {
        int dimCompare =
                first.getLevel()
                        .dimension()
                        .identifier()
                        .toString()
                        .compareTo(second.getLevel().dimension().identifier().toString());
        if (dimCompare != 0) {
            return dimCompare;
        }
        BlockPos posA = first.getBlockPos();
        BlockPos posB = second.getBlockPos();
        int xCompare = Integer.compare(posA.getX(), posB.getX());
        if (xCompare != 0) {
            return xCompare;
        }
        int yCompare = Integer.compare(posA.getY(), posB.getY());
        if (yCompare != 0) {
            return yCompare;
        }
        return Integer.compare(posA.getZ(), posB.getZ());
    }

    public int getAnchorDrain() {
        if (getPrimaryAnchor() == null) {
            return 0;
        }
        return AnchorEnergyCalculator.calculateDrain(getCappedAnchorChunkCount());
    }

    public void addSyncedPipeBranch(PipeGraph.SyncBranch branch) {
        if (branch == null || branch.pipes().isEmpty()) {
            return;
        }
        for (LogisticPipeBlockEntity pipe : branch.pipes()) {
            if (pipe != null && !pipe.isRemoved()) {
                syncedPipes.add(pipe);
                pipe.setSyncedNetwork(this);
            }
        }
        syncedPipeBranchActiveEndpoints.add(branch.activeEndpoints());
    }

    public int getSyncedPipeCount() {
        int count = 0;
        for (LogisticPipeBlockEntity pipe : syncedPipes) {
            if (pipe != null && !pipe.isRemoved()) {
                count++;
            }
        }
        return count;
    }

    /** Scaled FE/t upkeep for all synced logistic pipe branches: 0 when no pipe upgrades are unlocked. */
    public int getPipeDrain() {
        if (syncedPipeBranchActiveEndpoints.isEmpty()) {
            return 0;
        }
        ControllerBlockEntity controller = getController();
        if (controller == null) {
            return 0;
        }
        int speed = controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_SPEED);
        int throughput = controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_THROUGHPUT);
        int pull = controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_PULL_MODE);
        int smart = controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_SMART_LOGISTICS);
        long total = 0L;
        for (int activeEndpoints : syncedPipeBranchActiveEndpoints) {
            total += PipeEnergyCalculator.branchDrain(speed, throughput, pull, smart, activeEndpoints);
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public void invalidateGatewayCache() {
        gatewayCacheDirty = true;
    }

    public List<PatternStorageBlockEntity> getPatternStorages() {
        return Collections.unmodifiableList(patternStorages);
    }

    public void clear() {
        List<NetworkAnchorBlockEntity> previousAnchors = List.copyOf(anchors);
        clearForRebuild();
        for (NetworkAnchorBlockEntity anchor : previousAnchors) {
            if (anchor != null && !anchor.isRemoved()) {
                anchor.onNetworkDeactivated();
            }
        }
    }

    /** Resets graph membership prior to a rebuild without spuriously dropping active anchor chunk tickets. */
    public void clearForRebuild() {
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
        fluidStorageNodes.clear();
        chemicalStorageNodes.clear();
        poolNodes.clear();
        importBuses.clear();
        exportBuses.clear();
        crafters.clear();
        interfaces.clear();
        patternStorages.clear();
        transceivers.clear();
        gateways.clear();
        anchors.clear();
        redstoneBeacons.clear();
        for (LogisticPipeBlockEntity pipe : syncedPipes) {
            if (pipe != null && pipe.getSyncedNetwork() == this) {
                pipe.setSyncedNetwork(null);
            }
        }
        syncedPipes.clear();
        syncedPipeBranchActiveEndpoints.clear();
        networkChunks.clear();
        gatewaySnapshotCache = List.of();
        gatewayCacheDirty = true;
    }

    public void addNode(INetworkNode node) {
        allNodes.add(node);
        connectedNodes.add(node.getBlockPos());
        node.setNetwork(this);
        if (node instanceof IStorageNode storageNode) {
            addStorageNode(storageNode);
        }
        if (node instanceof IFluidStorageNode fluidNode) {
            if (!fluidStorageNodes.contains(fluidNode)) {
                fluidStorageNodes.add(fluidNode);
            }
        }
        if (node instanceof IChemicalStorageNode chemicalNode) {
            if (!chemicalStorageNodes.contains(chemicalNode)) {
                chemicalStorageNodes.add(chemicalNode);
            }
        }
        if (node instanceof INetworkPoolNode poolNode) {
            if (!poolNodes.contains(poolNode)) {
                poolNodes.add(poolNode);
            }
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
        if (node instanceof NetworkGatewayBlockEntity gateway) {
            if (!gateways.contains(gateway)) {
                gateways.add(gateway);
            }
        }
        if (node instanceof NetworkAnchorBlockEntity anchor) {
            if (!anchors.contains(anchor)) {
                anchors.add(anchor);
            }
        }
        if (node instanceof RedstoneBeaconBlockEntity beacon) {
            if (!redstoneBeacons.contains(beacon)) {
                redstoneBeacons.add(beacon);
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
        if (node instanceof IFluidStorageNode fluidNode) {
            fluidStorageNodes.remove(fluidNode);
        }
        if (node instanceof IChemicalStorageNode chemicalNode) {
            chemicalStorageNodes.remove(chemicalNode);
        }
        if (node instanceof INetworkPoolNode poolNode) {
            poolNodes.remove(poolNode);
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
        if (node instanceof NetworkGatewayBlockEntity gateway) {
            gateways.remove(gateway);
        }
        if (node instanceof NetworkAnchorBlockEntity anchor) {
            anchors.remove(anchor);
            if (!anchor.isRemoved()) {
                anchor.onNetworkDeactivated();
            }
        }
        if (node instanceof RedstoneBeaconBlockEntity beacon) {
            redstoneBeacons.remove(beacon);
        }
    }

    private static boolean samePrimaryOutput(PatternData first, PatternData second) {
        if (first == null || second == null) {
            return false;
        }
        if (first.hasItemOutputs() && second.hasItemOutputs()) {
            return ItemStack.isSameItemSameComponents(first.output(), second.output());
        }
        if (!first.hasItemOutputs() && !second.hasItemOutputs()) {
            PatternResourceEntry a = first.primaryResourceOutput();
            PatternResourceEntry b = second.primaryResourceOutput();
            return a != null && a.sameType(b);
        }
        return false;
    }

    /** Returns a non-empty display stack for any valid pattern, including fluid/gas-only processing patterns. */
    public static ItemStack representativeOutputStack(@Nullable PatternData pattern) {
        if (pattern == null) {
            return ItemStack.EMPTY;
        }
        if (pattern.hasItemOutputs()) {
            return pattern.output().copy();
        }
        PatternResourceEntry primary = pattern.primaryResourceOutput();
        if (primary == null) {
            return ItemStack.EMPTY;
        }
        ItemStack icon =
                primary.kind() == PatternResourceEntry.Kind.FLUID
                        ? new ItemStack(FluidFeature.DRAWER_ITEM.get(), 1)
                        : new ItemStack(GasFeature.DRAWER_ITEM.get(), 1);
        icon.set(
                DataComponents.CUSTOM_NAME,
                Component.literal(primary.displayName() + " (" + primary.formatAmount() + ")"));
        return icon;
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
                        if (samePrimaryOutput(existing, pattern)) {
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
                            if (samePrimaryOutput(existing, pattern)) {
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
        public final @Nullable PatternResourceEntry rootResourceOutput;
        public final int rootTotal;
        public int rootRemaining;
        public final Map<ItemKey, Integer> takenResources = new LinkedHashMap<>();
        public final Map<ItemKey, ItemStack> sampleResources = new LinkedHashMap<>();
        // Keep only positions and last known root work, never unloaded block entity references.
        public final Map<NetworkGraph.NodeLocation, Integer> participants = new LinkedHashMap<>();
        public boolean participantsKnown;
        public boolean cancelled;

        public CraftJob(int jobId, ItemStack rootOutput, int rootTotal) {
            this(jobId, rootOutput, rootTotal, null);
        }

        public CraftJob(
                int jobId, ItemStack rootOutput, int rootTotal, @Nullable PatternResourceEntry rootResourceOutput) {
            this.jobId = jobId;
            this.rootOutput = rootOutput;
            this.rootResourceOutput = rootResourceOutput;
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
            markJobsChanged();
        }
    }

    private void markJobsChanged() {
        ControllerBlockEntity controller = getController();
        if (controller != null) {
            controller.setChanged();
        }
    }

    public boolean hasConnectedCrafter() {
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                return true;
            }
        }
        return false;
    }

    public @Nullable PatternData findPatternForOutput(ItemStack target) {
        if (!active || target == null || target.isEmpty()) {
            return null;
        }
        for (PatternData pattern : getAllAvailablePatterns()) {
            if (pattern != null
                    && pattern.isValid()
                    && pattern.hasItemOutputs()
                    && ItemStack.isSameItemSameComponents(pattern.output(), target)) {
                return pattern;
            }
        }
        return null;
    }

    public @Nullable PatternData findPatternForResourceOutput(@Nullable PatternResourceEntry target) {
        if (!active || target == null) {
            return null;
        }
        PatternData secondaryMatch = null;
        for (PatternData pattern : getAllAvailablePatterns()) {
            if (pattern == null || !pattern.isValid() || !pattern.hasResourceOutputs()) {
                continue;
            }
            if (!pattern.hasItemOutputs() && target.sameType(pattern.primaryResourceOutput())) {
                return pattern;
            }
            if (secondaryMatch == null) {
                for (PatternResourceEntry out : pattern.resourceOutputs()) {
                    if (out.sameType(target)) {
                        secondaryMatch = pattern;
                        break;
                    }
                }
            }
        }
        return secondaryMatch;
    }

    public List<CraftResourceRecord> getAllTakenResources() {
        if (!active) {
            return Collections.emptyList();
        }
        List<CraftResourceRecord> list = new ArrayList<>();
        for (CraftJob job : activeJobs.values()) {
            if (!job.cancelled) {
                list.addAll(job.getTakenResourceRecords());
            }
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
                    PatternData cPattern = crafter.getCurrentJob();
                    int cPerCycle = cPattern.hasItemOutputs() ? Math.max(1, cPattern.output().getCount()) : 1;
                    activeJobs.putIfAbsent(
                            cJobId,
                            new CraftJob(
                                    cJobId,
                                    representativeOutputStack(cPattern),
                                    crafter.getTotalCount() * cPerCycle,
                                    cPattern.hasItemOutputs() ? null : cPattern.primaryResourceOutput()));
                    nextJobId = Math.max(nextJobId, cJobId + 1);
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.jobId() > 0 && queuedCraft.pattern() != null && queuedCraft.pattern().isValid()) {
                        PatternData qPattern = queuedCraft.pattern();
                        int qPerCycle = qPattern.hasItemOutputs() ? Math.max(1, qPattern.output().getCount()) : 1;
                        activeJobs.putIfAbsent(
                                queuedCraft.jobId(),
                                new CraftJob(
                                        queuedCraft.jobId(),
                                        representativeOutputStack(qPattern),
                                        queuedCraft.totalCount() * qPerCycle,
                                        qPattern.hasItemOutputs() ? null : qPattern.primaryResourceOutput()));
                        nextJobId = Math.max(nextJobId, queuedCraft.jobId() + 1);
                    }
                }
            }
        }

        // Discover participants before pruning. Chunk unload and cable removal are not job completion.
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJobId() > 0) {
                    rememberParticipant(activeJobs.get(crafter.getCurrentJobId()), crafter);
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.jobId() > 0) {
                        rememberParticipant(activeJobs.get(queuedCraft.jobId()), crafter);
                    }
                }
            }
        }

        for (CraftJob job : activeJobs.values()) {
            var iterator = job.participants.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                Level participantLevel =
                        entry.getKey().dimension().equals(level.dimension())
                                ? level
                                : level.getServer().getLevel(entry.getKey().dimension());
                if (participantLevel == null || !participantLevel.isLoaded(entry.getKey().pos())) {
                    continue;
                }
                if (participantLevel.getBlockEntity(entry.getKey().pos()) instanceof CrafterBlockEntity crafter
                        && hasJob(crafter, job.jobId)) {
                    if (job.cancelled) {
                        crafter.cancelJob(job.jobId);
                        iterator.remove();
                    } else {
                        entry.setValue(rootWork(crafter, job));
                    }
                } else {
                    iterator.remove();
                }
            }
            if (job.participantsKnown) {
                long remaining = job.participants.values().stream().mapToLong(Integer::longValue).sum();
                job.rootRemaining = (int) Math.min(job.rootTotal, remaining);
            }
        }
        activeJobs.values().removeIf(job -> job.participantsKnown && job.participants.isEmpty());

        List<ActiveCraftRecord> records = new ArrayList<>();

        for (CraftJob job : activeJobs.values()) {
            if (job.cancelled) {
                continue;
            }
            // 1. Add ALL crafters currently actively working on tasks for this job (parallel execution!)
            for (CrafterBlockEntity crafter : crafters) {
                if (crafter != null
                        && !crafter.isRemoved()
                        && crafter.isBusy()
                        && crafter.getCurrentJobId() == job.jobId
                        && crafter.getCurrentJob() != null) {
                    ItemStack currentStepOutput = representativeOutputStack(crafter.getCurrentJob());
                    boolean isSub = !patternMatchesJobRoot(crafter.getCurrentJob(), job);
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
                            ItemStack stepOutput = representativeOutputStack(queuedCraft.pattern());
                            boolean isSub = !patternMatchesJobRoot(queuedCraft.pattern(), job);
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
                ItemStack standaloneOutput = representativeOutputStack(crafter.getCurrentJob());
                records.add(
                        new ActiveCraftRecord(
                                0,
                                crafter.getBlockPos(),
                                standaloneOutput,
                                crafter.getRemainingCount(),
                                crafter.getTotalCount(),
                                standaloneOutput,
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

    private void rememberParticipant(CraftJob job, CrafterBlockEntity crafter) {
        if (job != null && crafter.getLevel() != null) {
            job.participantsKnown = true;
            job.participants.put(
                    new NetworkGraph.NodeLocation(crafter.getLevel().dimension(), crafter.getBlockPos()),
                    rootWork(crafter, job));
        }
    }

    private static boolean hasJob(CrafterBlockEntity crafter, int jobId) {
        return (crafter.isBusy() && crafter.getCurrentJobId() == jobId)
                || crafter.getJobQueue().stream().anyMatch(queued -> queued.jobId() == jobId);
    }

    private static boolean patternMatchesJobRoot(@Nullable PatternData pattern, CraftJob job) {
        if (pattern == null || !pattern.isValid()) {
            return false;
        }
        if (job.rootResourceOutput != null) {
            return !pattern.hasItemOutputs() && job.rootResourceOutput.sameType(pattern.primaryResourceOutput());
        }
        return pattern.hasItemOutputs() && ItemStack.isSameItemSameComponents(pattern.output(), job.rootOutput);
    }

    private static int rootWork(CrafterBlockEntity crafter, CraftJob job) {
        long cycles = 0;
        if (crafter.isBusy()
                && crafter.getCurrentJobId() == job.jobId
                && patternMatchesJobRoot(crafter.getCurrentJob(), job)) {
            cycles += crafter.getRemainingCount();
        }
        for (CrafterBlockEntity.QueuedCraft queued : crafter.getJobQueue()) {
            if (queued.jobId() == job.jobId && patternMatchesJobRoot(queued.pattern(), job)) {
                cycles += queued.count();
            }
        }
        long perCycle = job.rootResourceOutput != null ? 1L : Math.max(1, job.rootOutput.getCount());
        return (int) Math.min(Integer.MAX_VALUE, cycles * perCycle);
    }

    public boolean cancelJob(int jobId) {
        if (!active) {
            return false;
        }
        CraftJob job = activeJobs.get(jobId);
        boolean cancelled = job != null;
        if (job != null) {
            job.cancelled = true;
            var iterator = job.participants.keySet().iterator();
            while (iterator.hasNext()) {
                NetworkGraph.NodeLocation participant = iterator.next();
                Level participantLevel =
                        participant.dimension().equals(level.dimension())
                                ? level
                                : level.getServer().getLevel(participant.dimension());
                if (participantLevel == null || !participantLevel.isLoaded(participant.pos())) {
                    continue;
                }
                if (participantLevel.getBlockEntity(participant.pos()) instanceof CrafterBlockEntity crafter) {
                    crafter.cancelJob(jobId);
                }
                iterator.remove();
            }
        }
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelJob(jobId);
                cancelled = true;
            }
        }
        if (job != null && job.participants.isEmpty()) {
            activeJobs.remove(jobId);
        }
        markJobsChanged();
        return cancelled;
    }

    /** A cancelled unloaded owner must return its reservation before any saved processing step can resume. */
    public void applyPendingCancellations(CrafterBlockEntity crafter) {
        if (!active || crafter.getLevel() == null || crafter.getNetwork() != this) {
            return;
        }
        NetworkGraph.NodeLocation owner =
                new NetworkGraph.NodeLocation(crafter.getLevel().dimension(), crafter.getBlockPos());
        boolean changed = false;
        var iterator = activeJobs.values().iterator();
        while (iterator.hasNext()) {
            CraftJob job = iterator.next();
            if (!job.cancelled || !job.participants.containsKey(owner)) {
                continue;
            }
            crafter.cancelJob(job.jobId);
            job.participants.remove(owner);
            if (job.participants.isEmpty()) {
                iterator.remove();
            }
            changed = true;
        }
        if (changed) {
            markJobsChanged();
        }
    }

    public void cancelAllJobs() {
        if (!active) {
            return;
        }
        for (int jobId : List.copyOf(activeJobs.keySet())) {
            cancelJob(jobId);
        }
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                crafter.cancelCraft();
            }
        }
        markJobsChanged();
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
        if (!canAccessUpgradeResources()
                || pattern == null
                || !pattern.isValid()
                || count <= 0
                || count > MAX_CRAFT_REQUEST_COUNT) {
            return false;
        }

        CraftPlan plan = new CraftPlan();
        if (!planCraft(pattern, count, plan)) {
            return false;
        }

        // Recover persisted crafter IDs before allocating, even if no terminal has sampled the job list yet.
        getActiveCraftJobs();
        int jobId = nextJobId++;
        CraftJob job =
                new CraftJob(
                        jobId,
                        representativeOutputStack(pattern),
                        count,
                        pattern.hasItemOutputs() ? null : pattern.primaryResourceOutput());
        activeJobs.put(jobId, job);

        boolean scheduled = executePlan(jobId, plan);
        if (!scheduled) {
            activeJobs.remove(jobId);
        }
        markJobsChanged();
        return scheduled;
    }

    private boolean scheduleCraft(int jobId, PatternData pattern, int count) {
        CraftPlan plan = new CraftPlan();
        return planCraft(pattern, count, plan) && executePlan(jobId, plan);
    }

    private record PlannedCraft(PatternData pattern, int cycles, List<CrafterBlockEntity> crafters) {}

    private record PatternResourceKey(PatternResourceEntry.Kind kind, Identifier id) {}

    private static final class CraftPlan {
        private final List<PlannedCraft> steps = new ArrayList<>();
        private final List<PatternData> visiting = new ArrayList<>();
        private final Map<ItemKey, Long> outputs = new HashMap<>();
        private final Map<PatternResourceKey, Long> resourceOutputs = new HashMap<>();
        private int visited;
    }

    /** Validate the whole dependency graph before a machine can reserve even one real ingredient. */
    private boolean planCraft(PatternData pattern, int count, CraftPlan plan) {
        if (!canAccessUpgradeResources()
                || pattern == null
                || !pattern.isValid()
                || count <= 0
                || ++plan.visited > MAX_CRAFT_PLAN_STEPS
                || plan.visiting.size() >= MAX_CRAFT_DEPENDENCY_DEPTH
                || plan.visiting.stream().anyMatch(ancestor -> ancestor.sameRecipe(pattern))) {
            return false;
        }

        List<CrafterBlockEntity> availableCrafters = new ArrayList<>();
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null
                    && !crafter.isRemoved()
                    && crafter.getNetwork() == this
                    && crafter.getLevel() != null
                    && crafter.getLevel().isLoaded(crafter.getBlockPos())
                    && crafter.canCraft(pattern)) {
                availableCrafters.add(crafter);
            }
        }
        if (availableCrafters.isEmpty()) {
            return false;
        }
        int outputPerCraft = pattern.hasItemOutputs() ? Math.max(1, pattern.output().getCount()) : 1;
        int cyclesNeeded = (int) ((count + (long) outputPerCraft - 1) / outputPerCraft);

        // Group required item inputs across slots
        Map<ItemKey, Integer> consolidatedInputs = new LinkedHashMap<>();
        Map<ItemKey, ItemStack> sampleInputs = new LinkedHashMap<>();
        for (ItemStack input : pattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                ItemKey key = new ItemKey(input);
                long required = consolidatedInputs.getOrDefault(key, 0) + (long) input.getCount() * cyclesNeeded;
                if (required > Integer.MAX_VALUE) {
                    return false;
                }
                consolidatedInputs.put(key, (int) required);
                sampleInputs.putIfAbsent(key, input.copyWithCount(1));
            }
        }

        // Group required fluid & gas inputs across slots
        Map<PatternResourceKey, Long> consolidatedResources = new LinkedHashMap<>();
        Map<PatternResourceKey, PatternResourceEntry> sampleResources = new LinkedHashMap<>();
        for (PatternResourceEntry resInput : pattern.resourceInputs()) {
            if (resInput != null) {
                PatternResourceKey key = new PatternResourceKey(resInput.kind(), resInput.resourceId());
                long added = resInput.amount() * (long) cyclesNeeded;
                consolidatedResources.merge(key, added, ResourceNetwork::addSaturated);
                sampleResources.putIfAbsent(key, resInput);
            }
        }

        plan.visiting.add(pattern);
        // Missing raw resources may wait in the queue; a matching cyclic dependency must be rejected atomically.
        for (Map.Entry<ItemKey, Integer> entry : consolidatedInputs.entrySet()) {
            ItemStack sample = sampleInputs.get(entry.getKey());
            int totalRequired = entry.getValue();
            int inNetwork = getStoredCount(sample);
            int inFlight = getInFlightCraftCount(sample);
            long available = (long) inNetwork + inFlight + plan.outputs.getOrDefault(entry.getKey(), 0L);
            if (available < totalRequired) {
                int deficit = (int) (totalRequired - available);
                for (PatternData subPattern : getAllAvailablePatterns()) {
                    if (subPattern != null
                            && subPattern.isValid()
                            && subPattern.hasItemOutputs()
                            && (ItemStack.isSameItemSameComponents(subPattern.output(), sample)
                                    || (sample.isComponentsPatchEmpty() && subPattern.output().is(sample.getItem())))) {
                        if (!planCraft(subPattern, deficit, plan)) {
                            return false;
                        }
                        break;
                    }
                }
            }
        }

        // Resolve fluid & gas sub-craft dependencies
        for (Map.Entry<PatternResourceKey, Long> entry : consolidatedResources.entrySet()) {
            PatternResourceEntry sample = sampleResources.get(entry.getKey());
            long totalRequired = entry.getValue();
            long inNetwork = getStoredPatternResourceAmount(sample);
            long inFlight = getInFlightResourceCraftAmount(sample);
            long available =
                    addSaturated(
                            addSaturated(inNetwork, inFlight), plan.resourceOutputs.getOrDefault(entry.getKey(), 0L));
            if (available < totalRequired) {
                long deficit = totalRequired - available;
                PatternData subPattern = findPatternForResourceOutput(sample);
                if (subPattern != null) {
                    long producedPerCycle = 0L;
                    for (PatternResourceEntry resOut : subPattern.resourceOutputs()) {
                        if (resOut.sameType(sample)) {
                            producedPerCycle = addSaturated(producedPerCycle, resOut.amount());
                        }
                    }
                    if (producedPerCycle > 0L) {
                        long subCycles = (deficit + producedPerCycle - 1L) / producedPerCycle;
                        if (subCycles > Integer.MAX_VALUE) {
                            return false;
                        }
                        int subArg =
                                subPattern.hasItemOutputs()
                                        ? (int)
                                                Math.min(
                                                        Integer.MAX_VALUE,
                                                        subCycles * Math.max(1L, subPattern.output().getCount()))
                                        : (int) subCycles;
                        if (!planCraft(subPattern, subArg, plan)) {
                            return false;
                        }
                    }
                }
            }
        }

        plan.visiting.removeLast();
        plan.steps.add(new PlannedCraft(pattern, cyclesNeeded, availableCrafters));
        if (pattern.hasItemOutputs()) {
            plan.outputs.merge(new ItemKey(pattern.output()), (long) cyclesNeeded * outputPerCraft, Long::sum);
        }
        for (PatternResourceEntry resOut : pattern.resourceOutputs()) {
            if (resOut != null) {
                PatternResourceKey key = new PatternResourceKey(resOut.kind(), resOut.resourceId());
                plan.resourceOutputs.merge(key, resOut.amount() * (long) cyclesNeeded, ResourceNetwork::addSaturated);
            }
        }
        return true;
    }

    private boolean executePlan(int jobId, CraftPlan plan) {
        boolean scheduled = false;
        for (PlannedCraft step : plan.steps) {
            scheduled |= distributeCraft(jobId, step.pattern(), step.cycles(), step.crafters());
        }
        return scheduled;
    }

    private boolean distributeCraft(
            int jobId, PatternData pattern, int cyclesNeeded, List<CrafterBlockEntity> availableCrafters) {
        // Water filling gives the same balanced allocation without looping billions of times for a sub-order.
        int crafterCount = availableCrafters.size();
        long[] workloads = new long[crafterCount];
        int[] assignedCycles = new int[crafterCount];

        for (int i = 0; i < crafterCount; i++) {
            var crafter = availableCrafters.get(i);
            long currentWork = crafter.isBusy() ? crafter.getRemainingCount() : 0;
            for (var queuedCraft : crafter.getJobQueue()) {
                currentWork += queuedCraft.count();
            }
            workloads[i] = currentWork;
        }

        long low = Arrays.stream(workloads).min().orElse(0);
        long high = Arrays.stream(workloads).max().orElse(0) + cyclesNeeded + 1;
        while (low + 1 < high) {
            long middle = low + (high - low) / 2;
            long required = 0;
            for (long workload : workloads) {
                required += Math.max(0, middle - workload);
                if (required > cyclesNeeded) {
                    break;
                }
            }
            if (required <= cyclesNeeded) {
                low = middle;
            } else {
                high = middle;
            }
        }
        int remaining = cyclesNeeded;
        for (int i = 0; i < crafterCount; i++) {
            assignedCycles[i] = (int) Math.max(0, low - workloads[i]);
            remaining -= assignedCycles[i];
        }
        for (int i = 0; i < crafterCount && remaining > 0; i++) {
            if (workloads[i] <= low) {
                assignedCycles[i]++;
                remaining--;
            }
        }

        boolean anyScheduled = false;
        for (int i = 0; i < crafterCount; i++) {
            if (assignedCycles[i] > 0) {
                boolean started = availableCrafters.get(i).startCraft(jobId, pattern, assignedCycles[i]);
                if (started) {
                    anyScheduled = true;
                    rememberParticipant(activeJobs.get(jobId), availableCrafters.get(i));
                }
            }
        }

        return anyScheduled;
    }

    public int getStoredCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) {
            return 0;
        }
        long total = 0;
        for (ItemStack storedStack : getAllStoredItems()) {
            if (ItemStack.isSameItemSameComponents(storedStack, target)
                    || (target.isComponentsPatchEmpty() && storedStack.is(target.getItem()))) {
                total += storedStack.getCount();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public int getInFlightCraftCount(ItemStack target) {
        if (!active || target == null || target.isEmpty()) {
            return 0;
        }
        long count = 0;
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter != null && !crafter.isRemoved()) {
                if (crafter.isBusy() && crafter.getCurrentJob() != null) {
                    if (ItemStack.isSameItemSameComponents(crafter.getCurrentJob().output(), target)
                            || (target.isComponentsPatchEmpty()
                                    && crafter.getCurrentJob().output().is(target.getItem()))) {
                        count += (long) crafter.getRemainingCount() * crafter.getCurrentJob().output().getCount();
                    }
                }
                for (CrafterBlockEntity.QueuedCraft queuedCraft : crafter.getJobQueue()) {
                    if (queuedCraft.pattern() != null
                            && (ItemStack.isSameItemSameComponents(queuedCraft.pattern().output(), target)
                                    || (target.isComponentsPatchEmpty()
                                            && queuedCraft.pattern().output().is(target.getItem())))) {
                        count += (long) queuedCraft.count() * queuedCraft.pattern().output().getCount();
                    }
                }
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, count);
    }

    public long getStoredFluidAmount(@Nullable FluidResource fluid) {
        if (!active || fluid == null || fluid.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (FluidEntry entry : getAllStoredFluids()) {
            if (entry.resource().equals(fluid)) {
                total = addSaturated(total, entry.amount());
            }
        }
        return total;
    }

    public long getStoredChemicalAmount(@Nullable ChemicalResource chemical) {
        if (!active || chemical == null || chemical.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (ChemicalEntry entry : getAllStoredChemicals()) {
            if (entry.resource().equals(chemical)) {
                total = addSaturated(total, entry.amount());
            }
        }
        return total;
    }

    public long getStoredPatternResourceAmount(@Nullable PatternResourceEntry entry) {
        if (entry == null) {
            return 0L;
        }
        return entry.kind() == PatternResourceEntry.Kind.FLUID
                ? getStoredFluidAmount(entry.toFluidResource())
                : getStoredChemicalAmount(entry.toChemicalResource());
    }

    public long getInFlightResourceCraftAmount(@Nullable PatternResourceEntry target) {
        if (!active || target == null) {
            return 0L;
        }
        long total = 0L;
        for (CrafterBlockEntity crafter : crafters) {
            if (crafter == null || crafter.isRemoved()) {
                continue;
            }
            if (crafter.isBusy() && crafter.getCurrentJob() != null) {
                for (PatternResourceEntry resOut : crafter.getCurrentJob().resourceOutputs()) {
                    if (resOut.sameType(target)) {
                        total = addSaturated(total, resOut.amount() * (long) crafter.getRemainingCount());
                    }
                }
            }
            for (CrafterBlockEntity.QueuedCraft queued : crafter.getJobQueue()) {
                if (queued.pattern() != null) {
                    for (PatternResourceEntry resOut : queued.pattern().resourceOutputs()) {
                        if (resOut.sameType(target)) {
                            total = addSaturated(total, resOut.amount() * (long) queued.count());
                        }
                    }
                }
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

    public boolean isStorageExposed(Level targetLevel, BlockPos targetPos) {
        if (!active || targetLevel == null || targetPos == null || !targetLevel.isLoaded(targetPos)) {
            return false;
        }
        for (IStorageNode node : storageNodes) {
            if (!isAvailableStorage(node) || node.getLevel() != targetLevel || node.getItemHandler() == null) {
                continue;
            }
            if (node instanceof StorageBusBlockEntity && targetPos.equals(node.getCanonicalTargetPos())) {
                return true;
            }
            if (node instanceof INetworkStorageEndpoint && targetPos.equals(node.getBlockPos())) {
                return true;
            }
        }
        return false;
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
        List<AtomicResourcePayment.Source<ItemResource>> sources = new ArrayList<>(storagePaymentSources());
        for (var networkInterface : interfaces) {
            if (networkInterface == null
                    || networkInterface.isRemoved()
                    || networkInterface.getNetwork() != this
                    || networkInterface.getLevel() == null
                    || !networkInterface.getLevel().isLoaded(networkInterface.getBlockPos())) {
                continue;
            }
            sources.add(
                    new AtomicResourcePayment.Source<>(
                            VanillaContainerWrapper.of(networkInterface.getBufferInventory()), resource -> true));
        }
        return sources;
    }

    private List<AtomicResourcePayment.Source<ItemResource>> storagePaymentSources() {
        Map<InventoryLocation, List<AtomicResourcePayment.Source<ItemResource>>> inventories = new LinkedHashMap<>();
        for (IStorageNode node : storageNodes) {
            if (!isAvailableStorage(node)) {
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
        // Different faces may expose different subsets of one inventory. Retain
        // those views rather than treating the first face as the whole container.
        // The shared transaction sees already-decreased backing amounts, including
        // through aliases; repeated handler objects are additionally deduplicated.
        return inventories.values().stream().flatMap(Collection::stream).toList();
    }

    private boolean hasStorageBusTargeting(Level targetLevel, BlockPos targetPos) {
        for (IStorageNode candidate : storageNodes) {
            if (candidate instanceof StorageBusBlockEntity bus
                    && bus.getNetwork() == this
                    && !bus.isRemoved()
                    && bus.getLevel() == targetLevel
                    && targetLevel.isLoaded(bus.getBlockPos())
                    && (targetPos.equals(bus.getCanonicalTargetPos()) || targetPos.equals(bus.getFacingTargetPos()))) {
                return true;
            }
        }
        return false;
    }

    private boolean isAvailableStorage(IStorageNode node) {
        if (node.getNetwork() != this || node.getLevel() == null || !node.getLevel().isLoaded(node.getBlockPos())) {
            return false;
        }
        if (node instanceof net.minecraft.world.level.block.entity.BlockEntity entity && entity.isRemoved()) {
            return false;
        }
        if (node instanceof INetworkStorageEndpoint && hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
            return false;
        }
        BlockPos target = node.getCanonicalTargetPos();
        return target == null || node.getLevel().isLoaded(target);
    }

    /**
     * Aggregates all unique items available in connected storage nodes. Merges stacks of identical items into larger
     * counts. Deduplicates multiple storage buses connected to the same container or double chest.
     */
    public List<ItemStack> getAllStoredItems() {
        if (!active) {
            return Collections.emptyList();
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return Collections.emptyList();
        }
        try {
            List<AtomicResourcePayment.Source<ItemResource>> sources = storagePaymentSources();
            Set<ItemResource> resources = new LinkedHashSet<>();
            for (var source : sources) {
                for (int slot = 0; slot < source.handler().size(); slot++) {
                    ItemResource resource = source.handler().getResource(slot);
                    if (resource != null && !resource.isEmpty() && source.permitsExtraction().test(resource)) {
                        resources.add(resource);
                    }
                }
            }
            List<ItemStack> stored = new ArrayList<>();
            for (ItemResource resource : resources) {
                int count = AtomicResourcePayment.count(sources, resource);
                if (count > 0) {
                    stored.add(resource.toStack(count));
                }
            }
            return stored;
        } finally {
            traversal.remove(this);
        }
    }

    /**
     * Returns a cached single-pass snapshot of all extractable items for Network Gateways. Refreshes at most once per
     * cache window or after committed transfers, avoiding repeated network scans per virtual slot.
     */
    public List<GatewaySlot> getGatewaySlots() {
        if (!canAccessUpgradeResources()) {
            return List.of();
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return List.of();
        }
        try {
            long now = level.getGameTime();
            if (!gatewayCacheDirty && now - gatewayCacheTick < GATEWAY_CACHE_TTL_TICKS) {
                return gatewaySnapshotCache;
            }
            if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
                return buildReadOnlyGatewaySlots();
            }
            Map<ItemResource, Long> totals = new LinkedHashMap<>();
            try (Transaction transaction = Transaction.openRoot()) {
                try {
                    for (AtomicResourcePayment.Source<ItemResource> source : storagePaymentSources()) {
                        ResourceHandler<ItemResource> handler = source.handler();
                        for (int slot = 0, size = handler.size(); slot < size; slot++) {
                            ItemResource resource = handler.getResource(slot);
                            if (resource == null || resource.isEmpty() || !source.permitsExtraction().test(resource)) {
                                continue;
                            }
                            while (resource.equals(handler.getResource(slot))) {
                                long before = handler.getAmountAsLong(slot);
                                if (before <= 0) {
                                    break;
                                }
                                int requested = (int) Math.min(before, Integer.MAX_VALUE);
                                int extracted = handler.extract(slot, resource, requested, transaction);
                                if (extracted == 0) {
                                    break;
                                }
                                if (extracted < 0 || extracted > requested || handler.getAmountAsLong(slot) >= before) {
                                    throw new IllegalStateException(
                                            "Resource handler did not apply a valid tentative extraction");
                                }
                                totals.merge(resource, (long) extracted, Long::sum);
                            }
                        }
                    }
                } catch (RuntimeException unavailableHandler) {
                    return gatewaySnapshotCache;
                }
            }
            List<GatewaySlot> built = new ArrayList<>(totals.size());
            for (Map.Entry<ItemResource, Long> entry : totals.entrySet()) {
                if (entry.getValue() > 0) {
                    built.add(new GatewaySlot(entry.getKey(), entry.getValue()));
                }
            }
            gatewaySnapshotCache = List.copyOf(built);
            gatewayCacheTick = now;
            gatewayCacheDirty = false;
            return gatewaySnapshotCache;
        } finally {
            traversal.remove(this);
        }
    }

    /** Fallback when a caller queries gateway slots inside an already-open transaction before cache warm-up. */
    private List<GatewaySlot> buildReadOnlyGatewaySlots() {
        Map<ItemResource, Long> totals = new LinkedHashMap<>();
        Set<ResourceHandler<ItemResource>> visitedHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<InventoryLocation> visitedInventories = new HashSet<>();
        for (IStorageNode node : storageNodes) {
            if (!isAvailableStorage(node)) {
                continue;
            }
            ResourceHandler<ItemResource> handler = node.getItemHandler();
            if (handler == null || !visitedHandlers.add(handler)) {
                continue;
            }
            BlockPos canonicalPos = node.getCanonicalTargetPos();
            InventoryLocation location =
                    new InventoryLocation(node.getLevel(), canonicalPos != null ? canonicalPos : node.getBlockPos());
            if (!visitedInventories.add(location)) {
                continue;
            }
            for (int slot = 0, size = handler.size(); slot < size; slot++) {
                ItemResource resource = handler.getResource(slot);
                if (resource == null || resource.isEmpty() || !node.canExtract(resource.toStack())) {
                    continue;
                }
                long amount = handler.getAmountAsLong(slot);
                if (amount > 0) {
                    totals.merge(resource, amount, Long::sum);
                }
            }
        }
        List<GatewaySlot> built = new ArrayList<>(totals.size());
        for (Map.Entry<ItemResource, Long> entry : totals.entrySet()) {
            if (entry.getValue() > 0) {
                built.add(new GatewaySlot(entry.getKey(), entry.getValue()));
            }
        }
        return List.copyOf(built);
    }

    /**
     * Inserts an item into connected storage nodes, starting from highest priority. Deduplicates multiple storage buses
     * connected to the same container or double chest.
     */
    public ItemStack insertItem(ItemStack stack, boolean simulate) {
        if (!active || stack.isEmpty()) {
            return stack;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            ItemStack remaining = insertItem(stack, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return remaining;
        }
    }

    /** Inserts under the caller's transaction so a machine can atomically withdraw its finite output buffer. */
    public ItemStack insertItem(ItemStack stack, TransactionContext transaction) {
        if (!canAccessUpgradeResources() || stack.isEmpty()) {
            return stack.copy();
        }
        ItemResource resource = ItemResource.of(stack);
        int inserted = insertResource(resource, stack.getCount(), transaction);
        int remaining = stack.getCount() - inserted;
        return remaining == 0 ? ItemStack.EMPTY : resource.toStack(remaining);
    }

    /** Inserts an {@link ItemResource} directly under an existing transaction, returning the accepted count. */
    public int insertResource(ItemResource resource, int amount, TransactionContext transaction) {
        if (!canAccessUpgradeResources() || resource == null || resource.isEmpty() || amount <= 0) {
            return 0;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0;
        }
        try {
            int remaining = amount;
            Set<ResourceHandler<ItemResource>> visitedHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
            for (IStorageNode node : storageNodes) {
                if (!isAvailableStorage(node) || !node.canInsert(resource.toStack(remaining))) {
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
            int totalInserted = amount - remaining;
            if (totalInserted > 0) {
                gatewayCacheJournal.updateSnapshots(transaction);
            }
            return totalInserted;
        } finally {
            traversal.remove(this);
        }
    }

    /**
     * Extracts an item matching the target from storage nodes. Deduplicates multiple storage buses connected to the
     * same container or double chest.
     */
    public ItemStack extractItem(ItemStack target, int amount, boolean simulate) {
        if (!active || target.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            ItemStack extracted = extractItem(target, amount, transaction);
            if (!simulate && !extracted.isEmpty()) {
                transaction.commit();
            }
            return extracted;
        }
    }

    /** Exact extraction under a caller-owned transaction, including atomic network-to-player transfers. */
    public ItemStack extractItem(ItemStack target, int amount, TransactionContext transaction) {
        if (!canAccessUpgradeResources() || target.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemResource resource = ItemResource.of(target);
        int extracted = extractResource(resource, amount, transaction);
        return extracted == 0 ? ItemStack.EMPTY : resource.toStack(extracted);
    }

    /** Extracts an {@link ItemResource} directly under an existing transaction, returning the extracted count. */
    public int extractResource(ItemResource resource, int amount, TransactionContext transaction) {
        if (!canAccessUpgradeResources() || resource == null || resource.isEmpty() || amount <= 0) {
            return 0;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0;
        }
        try {
            int remaining = amount;
            ItemStack filterTarget = resource.toStack();
            Set<ResourceHandler<ItemResource>> visitedHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
            for (IStorageNode node : storageNodes) {
                if (!isAvailableStorage(node) || !node.canExtract(filterTarget)) {
                    continue;
                }
                ResourceHandler<ItemResource> handler = node.getItemHandler();
                if (handler == null || !visitedHandlers.add(handler)) {
                    continue;
                }
                for (int slot = 0; slot < handler.size() && remaining > 0; slot++) {
                    // Plain, named and enchanted variants remain separate network entries.
                    if (!resource.equals(handler.getResource(slot))) {
                        continue;
                    }
                    int extracted = handler.extract(slot, resource, remaining, transaction);
                    if (extracted < 0 || extracted > remaining) {
                        throw new IllegalStateException("Storage handler returned an invalid extraction amount");
                    }
                    remaining -= extracted;
                }
                if (remaining == 0) {
                    break;
                }
            }
            int totalExtracted = amount - remaining;
            if (totalExtracted > 0) {
                gatewayCacheJournal.updateSnapshots(transaction);
            }
            return totalExtracted;
        } finally {
            traversal.remove(this);
        }
    }

    /** Helper key for grouping identical items in network summary. */
    public record ItemKey(ItemStack stack) {
        public ItemKey {
            // Callers consume and empty their stacks after insertion; hash keys must keep a stable item and components.
            stack = stack.copyWithCount(1);
        }

        @Override
        public ItemStack stack() {
            return stack.copy();
        }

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

    public List<FluidEntry> getAllStoredFluids() {
        if (!active) {
            return List.of();
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return List.of();
        }
        try {
            Map<FluidResource, Long> totals = new LinkedHashMap<>();
            for (ResolvedFluidEndpoint endpoint : resolveFluidEndpoints(true)) {
                ResourceHandler<FluidResource> handler = endpoint.handler();
                StorageBusBlockEntity sourceBus = endpoint.sourceBus();
                try {
                    for (int slot = 0, size = handler.size(); slot < size; slot++) {
                        FluidResource resource = handler.getResource(slot);
                        if (resource == null || resource.isEmpty()) {
                            continue;
                        }
                        if (sourceBus != null && !sourceBus.canAccessFluid(resource)) {
                            continue;
                        }
                        long amount = handler.getAmountAsLong(slot);
                        if (amount > 0) {
                            totals.merge(resource, amount, ResourceNetwork::addSaturated);
                        }
                    }
                } catch (RuntimeException ignored) {
                    // Skip unavailable third-party fluid handlers instead of breaking network aggregation.
                }
            }
            List<FluidEntry> entries = new ArrayList<>(totals.size());
            for (Map.Entry<FluidResource, Long> entry : totals.entrySet()) {
                entries.add(new FluidEntry(entry.getKey(), entry.getValue()));
            }
            entries.sort(
                    Comparator.comparingLong(FluidEntry::amount)
                            .reversed()
                            .thenComparing(e -> BuiltInRegistries.FLUID.getKey(e.resource().getFluid()).toString()));
            return List.copyOf(entries);
        } finally {
            traversal.remove(this);
        }
    }

    public long getMonitorFluidAmount(Identifier fluidId) {
        if (!active || fluidId == null) {
            return 0L;
        }
        long total = 0L;
        for (FluidEntry entry : getAllStoredFluids()) {
            if (fluidId.equals(BuiltInRegistries.FLUID.getKey(entry.resource().getFluid()))) {
                total = addSaturated(total, entry.amount());
            }
        }
        return total;
    }

    public int insertFluid(FluidResource resource, int amount, TransactionContext transaction) {
        if (!active || resource == null || resource.isEmpty() || amount <= 0) {
            return 0;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0;
        }
        try {
            int remaining = amount;
            for (ResolvedFluidEndpoint endpoint : resolveFluidEndpoints(true)) {
                if (endpoint.sourceBus() != null && !endpoint.sourceBus().canAccessFluid(resource)) {
                    continue;
                }
                ResourceHandler<FluidResource> handler = endpoint.handler();
                try {
                    for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
                        int inserted = handler.insert(slot, resource, remaining, transaction);
                        if (inserted < 0 || inserted > remaining) {
                            throw new IllegalStateException("Fluid handler returned an invalid insertion amount");
                        }
                        remaining -= inserted;
                    }
                } catch (RuntimeException ignored) {
                    // Skip broken external fluid handlers; transaction handles atomic consistency.
                }
                if (remaining == 0) {
                    break;
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    public int extractFluid(FluidResource resource, int amount, TransactionContext transaction) {
        if (!active || resource == null || resource.isEmpty() || amount <= 0) {
            return 0;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0;
        }
        try {
            int remaining = amount;
            for (ResolvedFluidEndpoint endpoint : resolveFluidEndpoints(false)) {
                if (endpoint.sourceBus() != null && !endpoint.sourceBus().canAccessFluid(resource)) {
                    continue;
                }
                ResourceHandler<FluidResource> handler = endpoint.handler();
                try {
                    for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
                        int extracted = handler.extract(slot, resource, remaining, transaction);
                        if (extracted < 0 || extracted > remaining) {
                            throw new IllegalStateException("Fluid handler returned an invalid extraction amount");
                        }
                        remaining -= extracted;
                    }
                } catch (RuntimeException ignored) {
                    // Skip broken external fluid handlers.
                }
                if (remaining == 0) {
                    break;
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    public boolean isFluidStorageExposed(Level targetLevel, BlockPos targetPos) {
        if (!active || targetLevel == null || targetPos == null) {
            return false;
        }
        NetworkGraph.NodeLocation location = new NetworkGraph.NodeLocation(targetLevel.dimension(), targetPos);
        for (ResolvedFluidEndpoint endpoint : resolveFluidEndpoints(true)) {
            if (location.equals(endpoint.location())) {
                return true;
            }
        }
        return false;
    }

    public List<ChemicalEntry> getAllStoredChemicals() {
        if (!active) {
            return List.of();
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return List.of();
        }
        try {
            Map<ChemicalResource, Long> totals = new LinkedHashMap<>();
            for (ResolvedChemicalEndpoint endpoint : resolveChemicalEndpoints(true)) {
                IChemicalStorageHandler handler = endpoint.handler();
                StorageBusBlockEntity sourceBus = endpoint.sourceBus();
                try {
                    for (int slot = 0, size = handler.size(); slot < size; slot++) {
                        ChemicalResource resource = handler.getResource(slot);
                        if (resource == null || resource.isEmpty()) {
                            continue;
                        }
                        if (sourceBus != null && !sourceBus.canAccessChemical(resource)) {
                            continue;
                        }
                        long amount = handler.getAmount(slot);
                        if (amount > 0L) {
                            totals.merge(resource, amount, ResourceNetwork::addSaturated);
                        }
                    }
                } catch (RuntimeException ignored) {
                    // Skip unavailable third-party chemical handlers.
                }
            }
            List<ChemicalEntry> entries = new ArrayList<>(totals.size());
            for (Map.Entry<ChemicalResource, Long> entry : totals.entrySet()) {
                entries.add(new ChemicalEntry(entry.getKey(), entry.getValue()));
            }
            entries.sort(
                    Comparator.comparingLong(ChemicalEntry::amount)
                            .reversed()
                            .thenComparing(e -> e.resource().id().toString()));
            return List.copyOf(entries);
        } finally {
            traversal.remove(this);
        }
    }

    public long getMonitorChemicalAmount(Identifier chemicalId) {
        if (!active || chemicalId == null) {
            return 0L;
        }
        long total = 0L;
        for (ChemicalEntry entry : getAllStoredChemicals()) {
            if (chemicalId.equals(entry.resource().id())) {
                total = addSaturated(total, entry.amount());
            }
        }
        return total;
    }

    public long insertChemical(ChemicalResource resource, long amount, boolean simulate) {
        if (!active || resource == null || resource.isEmpty() || amount <= 0L) {
            return 0L;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0L;
        }
        try {
            long remaining = amount;
            for (ResolvedChemicalEndpoint endpoint : resolveChemicalEndpoints(true)) {
                if (endpoint.sourceBus() != null && !endpoint.sourceBus().canAccessChemical(resource)) {
                    continue;
                }
                try {
                    long inserted =
                            MekanismChemicalBridge.insertAcrossSlots(endpoint.handler(), resource, remaining, simulate);
                    if (inserted > 0L) {
                        remaining -= Math.min(remaining, inserted);
                    }
                } catch (RuntimeException ignored) {
                    // Skip broken external chemical handlers.
                }
                if (remaining == 0L) {
                    break;
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    public long extractChemical(ChemicalResource resource, long amount, boolean simulate) {
        if (!active || resource == null || resource.isEmpty() || amount <= 0L) {
            return 0L;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0L;
        }
        try {
            long remaining = amount;
            for (ResolvedChemicalEndpoint endpoint : resolveChemicalEndpoints(false)) {
                if (endpoint.sourceBus() != null && !endpoint.sourceBus().canAccessChemical(resource)) {
                    continue;
                }
                try {
                    long extracted =
                            MekanismChemicalBridge.extractAcrossSlots(
                                    endpoint.handler(), resource, remaining, simulate);
                    if (extracted > 0L) {
                        remaining -= Math.min(remaining, extracted);
                    }
                } catch (RuntimeException ignored) {
                    // Skip broken external chemical handlers.
                }
                if (remaining == 0L) {
                    break;
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    public boolean isChemicalStorageExposed(Level targetLevel, BlockPos targetPos) {
        if (!active || targetLevel == null || targetPos == null) {
            return false;
        }
        NetworkGraph.NodeLocation location = new NetworkGraph.NodeLocation(targetLevel.dimension(), targetPos);
        for (ResolvedChemicalEndpoint endpoint : resolveChemicalEndpoints(true)) {
            if (location.equals(endpoint.location())) {
                return true;
            }
        }
        return false;
    }

    public PoolSummary getPoolSummary(NetworkPoolType type) {
        if (!active || type == null) {
            return new PoolSummary(type == null ? NetworkPoolType.ENERGY : type, 0L, 0L, 0L, 0);
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return new PoolSummary(type, 0L, 0L, 0L, 0);
        }
        try {
            long stored = 0L;
            long capacity = 0L;
            long netRate = 0L;
            int count = 0;
            Set<NetworkGraph.NodeLocation> seen = new HashSet<>();
            for (INetworkPoolNode node : poolNodes) {
                if (node == null
                        || node.getNetwork() != this
                        || node.getPoolType() != type
                        || node.getLevel() == null
                        || !node.getLevel().isLoaded(node.getBlockPos())) {
                    continue;
                }
                if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                    continue;
                }
                if (hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
                    continue;
                }
                NetworkGraph.NodeLocation loc =
                        new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
                if (!seen.add(loc)) {
                    continue;
                }
                stored = addSaturated(stored, Math.max(0L, node.getPoolStored()));
                capacity = addSaturated(capacity, Math.max(0L, node.getPoolCapacity()));
                netRate = addSignedSaturated(netRate, node.getPoolNetRatePerTick());
                count++;
            }
            // Also aggregate compatible external storages (and any native pool nodes / gateways) behind a StorageBus.
            for (IStorageNode node : storageNodes) {
                if (!(node instanceof StorageBusBlockEntity bus)
                        || bus.getNetwork() != this
                        || bus.isRemoved()
                        || !bus.canAccessPool(type)
                        || bus.getLevel() == null
                        || !bus.getLevel().isLoaded(bus.getBlockPos())) {
                    continue;
                }
                BlockPos targetPos = bus.getFacingTargetPos();
                if (targetPos == null) {
                    continue;
                }
                Level busLevel = bus.getLevel();
                NetworkGraph.NodeLocation loc = new NetworkGraph.NodeLocation(busLevel.dimension(), targetPos);
                if (seen.contains(loc)) {
                    continue;
                }
                net.minecraft.world.level.block.entity.BlockEntity targetEntity = busLevel.getBlockEntity(targetPos);
                if (targetEntity instanceof NetworkGatewayBlockEntity gateway) {
                    if (gateway.getNetwork() != this && seen.add(loc)) {
                        long gwStored = gateway.getGatewayPoolStored(type);
                        long gwCap = gateway.getGatewayPoolCapacity(type);
                        if (gwStored > 0L || gwCap > 0L) {
                            stored = addSaturated(stored, gwStored);
                            capacity = addSaturated(capacity, gwCap);
                            count++;
                        }
                    }
                    continue;
                }
                if (targetEntity instanceof INetworkPoolNode poolTarget) {
                    if (poolTarget.getPoolType() == type && !targetEntity.isRemoved() && seen.add(loc)) {
                        stored = addSaturated(stored, Math.max(0L, poolTarget.getPoolStored()));
                        capacity = addSaturated(capacity, Math.max(0L, poolTarget.getPoolCapacity()));
                        netRate = addSignedSaturated(netRate, poolTarget.getPoolNetRatePerTick());
                        count++;
                    }
                    continue;
                }
                Direction inputSide = bus.getTargetInputSide();
                switch (type) {
                    case ENERGY -> {
                        EnergyHandler energy = bus.getEnergyHandler();
                        if (energy != null && seen.add(loc)) {
                            try {
                                stored = addSaturated(stored, Math.max(0L, energy.getAmountAsLong()));
                                capacity = addSaturated(capacity, Math.max(0L, energy.getCapacityAsLong()));
                                count++;
                            } catch (RuntimeException ignored) {
                                // Ignore broken external energy handlers.
                            }
                        }
                    }
                    case SOURCE -> {
                        ArsNouveauBridge.StorageStats stats =
                                ArsNouveauBridge.inspectBlock(busLevel, targetPos, inputSide);
                        if (stats != null && seen.add(loc)) {
                            stored = addSaturated(stored, Math.max(0L, stats.stored()));
                            capacity = addSaturated(capacity, Math.max(0L, stats.capacity()));
                            count++;
                        }
                    }
                    case SOULS -> {
                        IndustrialForegoingSoulsBridge.StorageStats stats =
                                IndustrialForegoingSoulsBridge.inspectBlock(busLevel, targetPos, inputSide);
                        if (stats != null && seen.add(loc)) {
                            stored = addSaturated(stored, Math.max(0L, stats.stored()));
                            capacity = addSaturated(capacity, Math.max(0L, stats.capacity()));
                            count++;
                        }
                    }
                    case EXPERIENCE -> {
                        // Native XpObelisk and NetworkGateway are handled above.
                    }
                }
            }
            return new PoolSummary(type, stored, capacity, netRate, count);
        } finally {
            traversal.remove(this);
        }
    }

    /** Inserts into a network resource pool (both direct cable nodes and StorageBus-attached storages). */
    public long insertPool(NetworkPoolType type, long amount) {
        if (!active || type == null || amount <= 0L) {
            return 0L;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0L;
        }
        try {
            long remaining = amount;
            Set<NetworkGraph.NodeLocation> seen = new HashSet<>();
            for (INetworkPoolNode node : poolNodes) {
                if (remaining <= 0L) {
                    break;
                }
                if (node == null
                        || node.getNetwork() != this
                        || node.getPoolType() != type
                        || node.getLevel() == null
                        || !node.getLevel().isLoaded(node.getBlockPos())) {
                    continue;
                }
                if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                    continue;
                }
                if (hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
                    continue;
                }
                NetworkGraph.NodeLocation loc =
                        new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
                if (!seen.add(loc)) {
                    continue;
                }
                long moved = Math.max(0L, node.insertPool(remaining));
                remaining -= Math.min(remaining, moved);
            }
            if (remaining <= 0L) {
                return amount;
            }
            List<StorageBusBlockEntity> buses = sortedStorageBuses(true);
            for (StorageBusBlockEntity bus : buses) {
                if (remaining <= 0L) {
                    break;
                }
                if (!bus.canAccessPool(type)) {
                    continue;
                }
                BlockPos targetPos = bus.getFacingTargetPos();
                if (targetPos == null) {
                    continue;
                }
                Level busLevel = bus.getLevel();
                NetworkGraph.NodeLocation loc = new NetworkGraph.NodeLocation(busLevel.dimension(), targetPos);
                if (!seen.add(loc)) {
                    continue;
                }
                net.minecraft.world.level.block.entity.BlockEntity targetEntity = busLevel.getBlockEntity(targetPos);
                if (targetEntity instanceof NetworkGatewayBlockEntity gateway) {
                    if (gateway.getNetwork() != this) {
                        long moved = Math.max(0L, gateway.insertGatewayPool(type, remaining));
                        remaining -= Math.min(remaining, moved);
                    }
                    continue;
                }
                if (targetEntity instanceof INetworkPoolNode poolTarget) {
                    if (poolTarget.getPoolType() == type && !targetEntity.isRemoved()) {
                        long moved = Math.max(0L, poolTarget.insertPool(remaining));
                        remaining -= Math.min(remaining, moved);
                    }
                    continue;
                }
                Direction inputSide = bus.getTargetInputSide();
                int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
                switch (type) {
                    case ENERGY -> {
                        EnergyHandler energy = bus.getEnergyHandler();
                        if (energy != null) {
                            try (Transaction tx = Transaction.openRoot()) {
                                int inserted = energy.insert(chunk, tx);
                                if (inserted > 0) {
                                    tx.commit();
                                    remaining -= inserted;
                                }
                            } catch (RuntimeException ignored) {
                                // Ignore broken external energy handlers.
                            }
                        }
                    }
                    case SOURCE -> {
                        int pushed = ArsNouveauBridge.pushToBlock(busLevel, targetPos, inputSide, chunk);
                        if (pushed > 0) {
                            remaining -= pushed;
                        }
                    }
                    case SOULS -> {
                        int pushed = IndustrialForegoingSoulsBridge.pushToBlock(busLevel, targetPos, inputSide, chunk);
                        if (pushed > 0) {
                            remaining -= pushed;
                        }
                    }
                    case EXPERIENCE -> {
                        // Native XpObelisk and NetworkGateway are handled above.
                    }
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    /** Extracts from a network resource pool (both direct cable nodes and StorageBus-attached storages). */
    public long extractPool(NetworkPoolType type, long amount) {
        if (!active || type == null || amount <= 0L) {
            return 0L;
        }
        Set<ResourceNetwork> traversal = ACTIVE_GATEWAY_TRAVERSAL.get();
        if (!traversal.add(this)) {
            return 0L;
        }
        try {
            long remaining = amount;
            Set<NetworkGraph.NodeLocation> seen = new HashSet<>();
            for (INetworkPoolNode node : poolNodes) {
                if (remaining <= 0L) {
                    break;
                }
                if (node == null
                        || node.getNetwork() != this
                        || node.getPoolType() != type
                        || node.getLevel() == null
                        || !node.getLevel().isLoaded(node.getBlockPos())) {
                    continue;
                }
                if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                    continue;
                }
                if (hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
                    continue;
                }
                NetworkGraph.NodeLocation loc =
                        new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
                if (!seen.add(loc)) {
                    continue;
                }
                long moved = Math.max(0L, node.extractPool(remaining));
                remaining -= Math.min(remaining, moved);
            }
            if (remaining <= 0L) {
                return amount;
            }
            List<StorageBusBlockEntity> buses = sortedStorageBuses(false);
            for (StorageBusBlockEntity bus : buses) {
                if (remaining <= 0L) {
                    break;
                }
                if (!bus.canAccessPool(type)) {
                    continue;
                }
                BlockPos targetPos = bus.getFacingTargetPos();
                if (targetPos == null) {
                    continue;
                }
                Level busLevel = bus.getLevel();
                NetworkGraph.NodeLocation loc = new NetworkGraph.NodeLocation(busLevel.dimension(), targetPos);
                if (!seen.add(loc)) {
                    continue;
                }
                net.minecraft.world.level.block.entity.BlockEntity targetEntity = busLevel.getBlockEntity(targetPos);
                if (targetEntity instanceof NetworkGatewayBlockEntity gateway) {
                    if (gateway.getNetwork() != this) {
                        long moved = Math.max(0L, gateway.extractGatewayPool(type, remaining));
                        remaining -= Math.min(remaining, moved);
                    }
                    continue;
                }
                if (targetEntity instanceof INetworkPoolNode poolTarget) {
                    if (poolTarget.getPoolType() == type && !targetEntity.isRemoved()) {
                        long moved = Math.max(0L, poolTarget.extractPool(remaining));
                        remaining -= Math.min(remaining, moved);
                    }
                    continue;
                }
                Direction inputSide = bus.getTargetInputSide();
                int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
                switch (type) {
                    case ENERGY -> {
                        EnergyHandler energy = bus.getEnergyHandler();
                        if (energy != null) {
                            try (Transaction tx = Transaction.openRoot()) {
                                int extracted = energy.extract(chunk, tx);
                                if (extracted > 0) {
                                    tx.commit();
                                    remaining -= extracted;
                                }
                            } catch (RuntimeException ignored) {
                                // Ignore broken external energy handlers.
                            }
                        }
                    }
                    case SOURCE -> {
                        int pulled = ArsNouveauBridge.pullFromBlock(busLevel, targetPos, inputSide, chunk);
                        if (pulled > 0) {
                            remaining -= pulled;
                        }
                    }
                    case SOULS -> {
                        int pulled =
                                IndustrialForegoingSoulsBridge.pullFromBlock(busLevel, targetPos, inputSide, chunk);
                        if (pulled > 0) {
                            remaining -= pulled;
                        }
                    }
                    case EXPERIENCE -> {
                        // Native XpObelisk and NetworkGateway are handled above.
                    }
                }
            }
            return amount - remaining;
        } finally {
            traversal.remove(this);
        }
    }

    /** Returns true if this network actively exposes the given block's energy via a StorageBus. */
    public boolean isStorageBusEnergyTarget(Level targetLevel, BlockPos targetPos) {
        if (!active || targetLevel == null || targetPos == null) {
            return false;
        }
        for (StorageBusBlockEntity bus : sortedStorageBuses(false)) {
            BlockPos busTarget = bus.getFacingTargetPos();
            if (busTarget != null && bus.getLevel() == targetLevel && busTarget.equals(targetPos)) {
                net.minecraft.world.level.block.entity.BlockEntity targetEntity = targetLevel.getBlockEntity(targetPos);
                if (targetEntity instanceof INetworkPoolNode poolNode
                        && poolNode.getPoolType() == NetworkPoolType.ENERGY) {
                    return true;
                }
                if (bus.getEnergyHandler() != null) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Counts connected devices by upgrade hub family (including native storage blocks behind StorageBuses). */
    public List<Integer> getUpgradeDeviceHubCounts() {
        int[] counts = new int[UpgradeDeviceHub.COUNT];
        counts[UpgradeDeviceHub.CONTROLLER.ordinal()] = 1;
        Set<NetworkGraph.NodeLocation> seen = new HashSet<>();
        for (INetworkNode node : allNodes) {
            if (node == null || node.getLevel() == null || !node.getLevel().isLoaded(node.getBlockPos())) {
                continue;
            }
            if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                continue;
            }
            NetworkGraph.NodeLocation loc =
                    new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
            if (!seen.add(loc)) {
                continue;
            }
            classifyDeviceHub(node, counts);
            if (node instanceof StorageBusBlockEntity bus) {
                BlockPos targetPos = bus.getFacingTargetPos();
                if (targetPos != null) {
                    Level busLevel = bus.getLevel();
                    NetworkGraph.NodeLocation targetLoc =
                            new NetworkGraph.NodeLocation(busLevel.dimension(), targetPos);
                    if (seen.add(targetLoc)) {
                        net.minecraft.world.level.block.entity.BlockEntity targetEntity =
                                busLevel.getBlockEntity(targetPos);
                        if (targetEntity != null && !targetEntity.isRemoved()) {
                            classifyStorageBusTargetHub(targetEntity, counts);
                        }
                    }
                }
            }
        }
        counts[UpgradeDeviceHub.BUSES.ordinal()] =
                counts[UpgradeDeviceHub.IMPORT_BUS.ordinal()]
                        + counts[UpgradeDeviceHub.EXPORT_BUS.ordinal()]
                        + counts[UpgradeDeviceHub.STORAGE_BUS.ordinal()];
        counts[UpgradeDeviceHub.PIPES.ordinal()] = getSyncedPipeCount();
        List<Integer> result = new ArrayList<>(UpgradeDeviceHub.COUNT);
        for (int count : counts) {
            result.add(count);
        }
        return List.copyOf(result);
    }

    private static void classifyDeviceHub(Object entity, int[] counts) {
        if (entity instanceof EnergyCellBlockEntity) {
            counts[UpgradeDeviceHub.ENERGY_CELL.ordinal()]++;
        } else if (entity instanceof StorageDrawerBlockEntity) {
            counts[UpgradeDeviceHub.STORAGE_DRAWER.ordinal()]++;
        } else if (entity instanceof BulkStorageBlockEntity) {
            counts[UpgradeDeviceHub.BULK_STORAGE.ordinal()]++;
        } else if (entity instanceof FluidDrawerBlockEntity) {
            counts[UpgradeDeviceHub.FLUID_DRAWER.ordinal()]++;
        } else if (entity instanceof FluidVaultBlockEntity) {
            counts[UpgradeDeviceHub.FLUID_VAULT.ordinal()]++;
        } else if (entity instanceof GasDrawerBlockEntity) {
            counts[UpgradeDeviceHub.GAS_DRAWER.ordinal()]++;
        } else if (entity instanceof GasVaultBlockEntity) {
            counts[UpgradeDeviceHub.GAS_VAULT.ordinal()]++;
        } else if (entity instanceof XpObeliskBlockEntity) {
            counts[UpgradeDeviceHub.XP_OBELISK.ordinal()]++;
        } else if (entity instanceof SourceVesselBlockEntity) {
            counts[UpgradeDeviceHub.SOURCE_VESSEL.ordinal()]++;
        } else if (entity instanceof SoulPhylacteryBlockEntity) {
            counts[UpgradeDeviceHub.SOUL_PHYLACTERY.ordinal()]++;
        } else if (entity instanceof CrafterBlockEntity) {
            counts[UpgradeDeviceHub.CRAFTER.ordinal()]++;
        } else if (entity instanceof MatterSynthesizerBlockEntity) {
            counts[UpgradeDeviceHub.SYNTHESIZER.ordinal()]++;
        } else if (entity instanceof AntimatterCondenserBlockEntity) {
            counts[UpgradeDeviceHub.CONDENSER.ordinal()]++;
        } else if (entity instanceof WirelessTransceiverBlockEntity relay) {
            if (relay.isDimensional()) {
                counts[UpgradeDeviceHub.DIMENSIONAL_RELAY.ordinal()]++;
            } else {
                counts[UpgradeDeviceHub.WIRELESS_RELAY.ordinal()]++;
            }
        } else if (entity instanceof InterfaceBlockEntity) {
            counts[UpgradeDeviceHub.INTERFACE.ordinal()]++;
        } else if (entity instanceof NetworkGatewayBlockEntity) {
            counts[UpgradeDeviceHub.GATEWAY.ordinal()]++;
        } else if (entity instanceof ImportBusBlockEntity) {
            counts[UpgradeDeviceHub.IMPORT_BUS.ordinal()]++;
        } else if (entity instanceof ExportBusBlockEntity) {
            counts[UpgradeDeviceHub.EXPORT_BUS.ordinal()]++;
        } else if (entity instanceof StorageBusBlockEntity) {
            counts[UpgradeDeviceHub.STORAGE_BUS.ordinal()]++;
        } else if (entity instanceof MatterProjectorBlockEntity) {
            counts[UpgradeDeviceHub.MATTER_PROJECTOR.ordinal()]++;
        } else if (entity instanceof QuantumDeconstructorBlockEntity) {
            counts[UpgradeDeviceHub.DECONSTRUCTOR.ordinal()]++;
        }
    }

    private static void classifyStorageBusTargetHub(
            net.minecraft.world.level.block.entity.BlockEntity targetEntity, int[] counts) {
        if (targetEntity instanceof EnergyCellBlockEntity
                || targetEntity instanceof StorageDrawerBlockEntity
                || targetEntity instanceof BulkStorageBlockEntity
                || targetEntity instanceof FluidDrawerBlockEntity
                || targetEntity instanceof FluidVaultBlockEntity
                || targetEntity instanceof GasDrawerBlockEntity
                || targetEntity instanceof GasVaultBlockEntity
                || targetEntity instanceof XpObeliskBlockEntity
                || targetEntity instanceof SourceVesselBlockEntity
                || targetEntity instanceof SoulPhylacteryBlockEntity) {
            classifyDeviceHub(targetEntity, counts);
        }
    }

    private List<StorageBusBlockEntity> sortedStorageBuses(boolean highestPriorityFirst) {
        List<StorageBusBlockEntity> buses = new ArrayList<>();
        for (IStorageNode node : storageNodes) {
            if (node instanceof StorageBusBlockEntity bus
                    && bus.getNetwork() == this
                    && !bus.isRemoved()
                    && bus.getLevel() != null
                    && bus.getLevel().isLoaded(bus.getBlockPos())) {
                buses.add(bus);
            }
        }
        buses.sort(
                highestPriorityFirst
                        ? Comparator.comparingInt(StorageBusBlockEntity::getPriority).reversed()
                        : Comparator.comparingInt(StorageBusBlockEntity::getPriority));
        return buses;
    }

    private List<ResolvedFluidEndpoint> resolveFluidEndpoints(boolean highestPriorityFirst) {
        List<ResolvedFluidEndpoint> endpoints = new ArrayList<>();
        Set<NetworkGraph.NodeLocation> seenLocations = new HashSet<>();
        Set<ResourceHandler<FluidResource>> seenHandlers = Collections.newSetFromMap(new IdentityHashMap<>());

        // Collect native fluid nodes first, then storage buses pointing at external or native tanks.
        List<IFluidStorageNode> nativeNodes = new ArrayList<>(fluidStorageNodes);
        nativeNodes.sort(
                highestPriorityFirst
                        ? Comparator.comparingInt(IFluidStorageNode::getFluidPriority).reversed()
                        : Comparator.comparingInt(IFluidStorageNode::getFluidPriority));
        for (IFluidStorageNode node : nativeNodes) {
            if (node == null
                    || node.getNetwork() != this
                    || node.getLevel() == null
                    || !node.getLevel().isLoaded(node.getBlockPos())) {
                continue;
            }
            if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                continue;
            }
            if (hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
                continue;
            }
            ResourceHandler<FluidResource> handler = node.getFluidHandler();
            if (handler == null) {
                continue;
            }
            NetworkGraph.NodeLocation loc =
                    new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
            if (seenLocations.add(loc) && seenHandlers.add(handler)) {
                endpoints.add(new ResolvedFluidEndpoint(loc, node.getFluidPriority(), handler, null));
            }
        }

        for (IStorageNode node : storageNodes) {
            if (!(node instanceof StorageBusBlockEntity bus)
                    || bus.getNetwork() != this
                    || bus.isRemoved()
                    || bus.getLevel() == null
                    || !bus.getLevel().isLoaded(bus.getBlockPos())) {
                continue;
            }
            BlockPos targetPos = bus.getFluidTargetPos();
            ResourceHandler<FluidResource> handler = bus.getFluidHandler();
            if (targetPos == null || handler == null) {
                continue;
            }
            NetworkGraph.NodeLocation loc = new NetworkGraph.NodeLocation(bus.getLevel().dimension(), targetPos);
            if (seenLocations.add(loc) && seenHandlers.add(handler)) {
                int effectivePriority = bus.getPriority();
                if (effectivePriority == 0
                        && bus.getLevel().getBlockEntity(targetPos) instanceof IFluidStorageNode nativeFluid) {
                    effectivePriority = nativeFluid.getFluidPriority();
                }
                endpoints.add(new ResolvedFluidEndpoint(loc, effectivePriority, handler, bus));
            }
        }

        endpoints.sort(
                highestPriorityFirst
                        ? Comparator.comparingInt(ResolvedFluidEndpoint::priority).reversed()
                        : Comparator.comparingInt(ResolvedFluidEndpoint::priority));
        return endpoints;
    }

    private List<ResolvedChemicalEndpoint> resolveChemicalEndpoints(boolean highestPriorityFirst) {
        List<ResolvedChemicalEndpoint> endpoints = new ArrayList<>();
        Set<NetworkGraph.NodeLocation> seenLocations = new HashSet<>();
        Set<IChemicalStorageHandler> seenHandlers = Collections.newSetFromMap(new IdentityHashMap<>());

        List<IChemicalStorageNode> nativeNodes = new ArrayList<>(chemicalStorageNodes);
        nativeNodes.sort(
                highestPriorityFirst
                        ? Comparator.comparingInt(IChemicalStorageNode::getChemicalPriority).reversed()
                        : Comparator.comparingInt(IChemicalStorageNode::getChemicalPriority));
        for (IChemicalStorageNode node : nativeNodes) {
            if (node == null
                    || node.getNetwork() != this
                    || node.getLevel() == null
                    || !node.getLevel().isLoaded(node.getBlockPos())) {
                continue;
            }
            if (node instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) {
                continue;
            }
            if (hasStorageBusTargeting(node.getLevel(), node.getBlockPos())) {
                continue;
            }
            IChemicalStorageHandler handler = node.getChemicalHandler();
            if (handler == null) {
                continue;
            }
            NetworkGraph.NodeLocation loc =
                    new NetworkGraph.NodeLocation(node.getLevel().dimension(), node.getBlockPos());
            if (seenLocations.add(loc) && seenHandlers.add(handler)) {
                endpoints.add(new ResolvedChemicalEndpoint(loc, node.getChemicalPriority(), handler, null));
            }
        }

        for (IStorageNode node : storageNodes) {
            if (!(node instanceof StorageBusBlockEntity bus)
                    || bus.getNetwork() != this
                    || bus.isRemoved()
                    || bus.getLevel() == null
                    || !bus.getLevel().isLoaded(bus.getBlockPos())) {
                continue;
            }
            BlockPos targetPos = bus.getChemicalTargetPos();
            IChemicalStorageHandler handler = bus.getChemicalHandler();
            if (targetPos == null || handler == null) {
                continue;
            }
            NetworkGraph.NodeLocation loc = new NetworkGraph.NodeLocation(bus.getLevel().dimension(), targetPos);
            if (seenLocations.add(loc) && seenHandlers.add(handler)) {
                int effectivePriority = bus.getPriority();
                if (effectivePriority == 0
                        && bus.getLevel().getBlockEntity(targetPos) instanceof IChemicalStorageNode nativeChem) {
                    effectivePriority = nativeChem.getChemicalPriority();
                }
                endpoints.add(new ResolvedChemicalEndpoint(loc, effectivePriority, handler, bus));
            }
        }

        endpoints.sort(
                highestPriorityFirst
                        ? Comparator.comparingInt(ResolvedChemicalEndpoint::priority).reversed()
                        : Comparator.comparingInt(ResolvedChemicalEndpoint::priority));
        return endpoints;
    }

    private static long addSaturated(long a, long b) {
        if (b <= 0L) {
            return a;
        }
        return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b;
    }

    private static long addSignedSaturated(long a, long b) {
        if (b > 0L && Long.MAX_VALUE - a < b) {
            return Long.MAX_VALUE;
        }
        if (b < 0L && Long.MIN_VALUE - a > b) {
            return Long.MIN_VALUE;
        }
        return a + b;
    }
}
