package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTarget;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Utility to discover and rebuild network connectivity graphs across cables, machine nodes, and wireless/dimensional
 * transceivers.
 */
public class NetworkGraph {
    private static final int DEFAULT_WIRELESS_RANGE_BLOCKS = 16;

    // Updating node membership can trigger another rebuild on the same server thread.
    private static final ThreadLocal<Boolean> IS_REBUILDING = ThreadLocal.withInitial(() -> false);

    public record NodeLocation(ResourceKey<Level> dimension, BlockPos pos) {}

    /**
     * Traverses connected nodes starting from the controller and connects them to the given network. If more than 1
     * controller is detected, sets conflict on all of them and disables the network.
     */
    public static void rebuildNetwork(Level level, BlockPos controllerPos, ResourceNetwork network) {
        if (level == null || level.isClientSide() || network == null) {
            return;
        }
        if (!level.isLoaded(controllerPos)) {
            network.clear();
            network.setActive(false);
            return;
        }
        if (IS_REBUILDING.get()) {
            return;
        }

        IS_REBUILDING.set(true);
        try {
            List<NetworkAnchorBlockEntity> previousAnchors = network.getAnchorsSnapshot();
            network.clearForRebuild();

            MinecraftServer server = level.getServer();
            NodeLocation rootLocation = new NodeLocation(level.dimension(), controllerPos);

            Set<NodeLocation> visited = new HashSet<>();
            Queue<NodeLocation> queue = new ArrayDeque<>();
            List<ControllerBlockEntity> controllers = new ArrayList<>();
            Map<ResourceKey<Level>, Set<BlockPos>> visitedSyncPipes = new HashMap<>();

            BlockEntity rootEntity = level.getBlockEntity(controllerPos);
            if (rootEntity instanceof ControllerBlockEntity rootController) {
                controllers.add(rootController);
            }

            visited.add(rootLocation);
            queue.add(rootLocation);

            while (!queue.isEmpty()) {
                NodeLocation currentLocation = queue.poll();
                Level currentLevel =
                        currentLocation.dimension().equals(level.dimension())
                                ? level
                                : (server != null ? server.getLevel(currentLocation.dimension()) : null);

                if (currentLevel == null || !currentLevel.isLoaded(currentLocation.pos())) {
                    continue;
                }

                BlockEntity currentEntity = currentLevel.getBlockEntity(currentLocation.pos());
                INetworkNode currentNode = currentEntity instanceof INetworkNode node ? node : null;
                BlockState currentState = currentLevel.getBlockState(currentLocation.pos());
                boolean isCraftingCable = currentState.getBlock() instanceof CraftingCableBlock;

                if (currentNode != null || isCraftingCable) {
                    // 1. Traverse 6 physical neighbors
                    for (Direction direction : Direction.values()) {
                        BlockPos neighborPos = currentLocation.pos().relative(direction);
                        NodeLocation neighborLocation = new NodeLocation(currentLocation.dimension(), neighborPos);
                        if (!currentLevel.isLoaded(neighborPos) || visited.contains(neighborLocation)) {
                            continue;
                        }

                        BlockState neighborState = currentLevel.getBlockState(neighborPos);
                        if (neighborState.getBlock() instanceof CraftingCableBlock) {
                            if (isCraftingCable || connectsCraftingCable(currentEntity, direction)) {
                                visited.add(neighborLocation);
                                queue.add(neighborLocation);
                            }
                            continue;
                        }

                        BlockEntity blockEntity = currentLevel.getBlockEntity(neighborPos);
                        if (isCraftingCable) {
                            if (blockEntity instanceof INetworkNode node
                                    && connectsCraftingCable(blockEntity, direction.getOpposite())) {
                                visited.add(neighborLocation);
                                network.addNode(node);
                                queue.add(neighborLocation);
                            }
                        } else if (blockEntity instanceof LogisticPipeBlockEntity neighborPipe
                                && (currentEntity instanceof CableBlockEntity
                                        || currentEntity instanceof ControllerBlockEntity)
                                && !neighborPipe.isSideDisconnected(direction.getOpposite())) {
                            Set<BlockPos> dimVisited =
                                    visitedSyncPipes.computeIfAbsent(
                                            currentLocation.dimension(), ignored -> new HashSet<>());
                            PipeGraph.SyncBranch branch =
                                    PipeGraph.collectSyncBranch(currentLevel, neighborPos, dimVisited);
                            network.addSyncedPipeBranch(branch);
                        } else if (blockEntity instanceof INetworkNode neighborNode) {
                            if (!canConnect(currentNode, neighborNode, direction)) {
                                continue;
                            }

                            visited.add(neighborLocation);
                            if (blockEntity instanceof ControllerBlockEntity otherController) {
                                controllers.add(otherController);
                                queue.add(neighborLocation);
                            } else {
                                network.addNode(neighborNode);
                                queue.add(neighborLocation);
                            }
                        }
                    }
                }

                // 2. Traverse wireless / dimensional links
                if (currentEntity instanceof WirelessTransceiverBlockEntity transceiver
                        && transceiver.getRelayChannel() != RelayChannel.ENTANGLED) {
                    int range =
                            rootEntity instanceof ControllerBlockEntity root
                                    ? root.getWirelessRange()
                                    : DEFAULT_WIRELESS_RANGE_BLOCKS;
                    for (WirelessTarget target : transceiver.resolveTargets(server, range)) {
                        if (target != null && target.level().isLoaded(target.pos())) {
                            BlockEntity targetEntity = target.level().getBlockEntity(target.pos());
                            if (targetEntity instanceof WirelessTransceiverBlockEntity targetTransceiver) {
                                NodeLocation targetLocation =
                                        new NodeLocation(target.level().dimension(), target.pos());
                                if (!visited.contains(targetLocation)) {
                                    visited.add(targetLocation);
                                    network.addNode(targetTransceiver);
                                    queue.add(targetLocation);
                                }
                            }
                        }
                    }
                }
            }

            boolean hasConflict = controllers.size() > 1;
            for (ControllerBlockEntity controller : controllers) {
                controller.setConflict(hasConflict);
            }

            if (hasConflict) {
                Set<NetworkAnchorBlockEntity> affectedAnchors = new LinkedHashSet<>(previousAnchors);
                affectedAnchors.addAll(network.getAnchorsSnapshot());
                network.clear();
                network.setActive(false);
                for (NetworkAnchorBlockEntity anchor : affectedAnchors) {
                    if (anchor != null && !anchor.isRemoved()) {
                        anchor.onConflictDetected();
                    }
                }
            } else {
                for (NodeLocation location : visited) {
                    network.recordNetworkChunk(location.dimension(), location.pos());
                }
                for (NetworkAnchorBlockEntity previousAnchor : previousAnchors) {
                    if (previousAnchor != null
                            && !previousAnchor.isRemoved()
                            && previousAnchor.getNetwork() != network) {
                        previousAnchor.onNetworkDeactivated();
                    }
                }
            }
        } finally {
            IS_REBUILDING.set(false);
        }
    }

    public static ControllerBlockEntity findController(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide()) {
            return null;
        }

        MinecraftServer server = level.getServer();
        NodeLocation rootLocation = new NodeLocation(level.dimension(), startPos);

        Set<NodeLocation> visited = new HashSet<>();
        Queue<NodeLocation> queue = new ArrayDeque<>();
        visited.add(rootLocation);
        queue.add(rootLocation);

        while (!queue.isEmpty()) {
            NodeLocation currentLocation = queue.poll();
            Level currentLevel =
                    currentLocation.dimension().equals(level.dimension())
                            ? level
                            : (server != null ? server.getLevel(currentLocation.dimension()) : null);

            if (currentLevel == null || !currentLevel.isLoaded(currentLocation.pos())) {
                continue;
            }

            BlockEntity blockEntity = currentLevel.getBlockEntity(currentLocation.pos());
            if (blockEntity instanceof ControllerBlockEntity controller) {
                return controller;
            }

            BlockState currentState = currentLevel.getBlockState(currentLocation.pos());
            boolean isCraftingCable = currentState.getBlock() instanceof CraftingCableBlock;
            INetworkNode currentNode = blockEntity instanceof INetworkNode node ? node : null;

            if (currentNode != null || isCraftingCable) {
                // 1. Traverse 6 physical neighbors
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = currentLocation.pos().relative(direction);
                    NodeLocation neighborLocation = new NodeLocation(currentLocation.dimension(), neighbor);
                    if (!currentLevel.isLoaded(neighbor) || visited.contains(neighborLocation)) {
                        continue;
                    }

                    BlockState neighborState = currentLevel.getBlockState(neighbor);
                    if (neighborState.getBlock() instanceof CraftingCableBlock) {
                        if (isCraftingCable || connectsCraftingCable(blockEntity, direction)) {
                            visited.add(neighborLocation);
                            queue.add(neighborLocation);
                        }
                        continue;
                    }

                    BlockEntity neighborEntity = currentLevel.getBlockEntity(neighbor);
                    if (isCraftingCable) {
                        if (neighborEntity instanceof INetworkNode
                                && connectsCraftingCable(neighborEntity, direction.getOpposite())) {
                            visited.add(neighborLocation);
                            queue.add(neighborLocation);
                        }
                    } else if (neighborEntity instanceof INetworkNode neighborNode) {
                        if (!canConnect(currentNode, neighborNode, direction)) {
                            continue;
                        }
                        visited.add(neighborLocation);
                        queue.add(neighborLocation);
                    }
                }

                // 2. Traverse wireless links
                if (blockEntity instanceof WirelessTransceiverBlockEntity transceiver
                        && transceiver.getRelayChannel() != RelayChannel.ENTANGLED) {
                    for (WirelessTarget target : transceiver.resolveTargets(server)) {
                        if (target != null && target.level().isLoaded(target.pos())) {
                            NodeLocation targetLocation = new NodeLocation(target.level().dimension(), target.pos());
                            if (!visited.contains(targetLocation)) {
                                BlockEntity targetEntity = target.level().getBlockEntity(target.pos());
                                if (targetEntity instanceof WirelessTransceiverBlockEntity) {
                                    visited.add(targetLocation);
                                    queue.add(targetLocation);
                                }
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean canConnect(INetworkNode first, INetworkNode second, Direction direction) {
        if (first == null) {
            return false;
        }
        if (isCraftingRelay(first) || isCraftingRelay(second)) {
            return (isCraftingRelay(first) && craftingRelayEndpoint(second, direction.getOpposite()))
                    || (isCraftingRelay(second) && craftingRelayEndpoint(first, direction));
        }
        if (first.canConnectOnSide(direction) && second.canConnectOnSide(direction.getOpposite())) {
            return true;
        }
        // A storage bus grants native storage controller membership on its inventory face too.
        // Only native endpoints conduct this bridge; a vanilla inventory never carries a network.
        return (isFrontEndpoint(first, second, direction) && second.canConnectOnSide(direction.getOpposite()))
                || (isFrontEndpoint(second, first, direction.getOpposite()) && first.canConnectOnSide(direction));
    }

    private static boolean isCraftingRelay(INetworkNode node) {
        return node instanceof WirelessTransceiverBlockEntity relay && relay.getRelayChannel() == RelayChannel.CRAFTING;
    }

    private static boolean craftingRelayEndpoint(INetworkNode node, Direction outputSide) {
        return isCraftingRelay(node)
                || (node instanceof BlockEntity entity && connectsCraftingCable(entity, outputSide));
    }

    /** A vault has exactly one orange output; unrelated INetworkNode blocks never conduct orange data. */
    private static boolean connectsCraftingCable(BlockEntity entity, Direction side) {
        if (entity instanceof PatternStorageBlockEntity) {
            return entity.getBlockState().getValue(PatternStorageBlock.FACING) == side;
        }
        if (entity instanceof WirelessTransceiverBlockEntity relay) {
            return relay.getRelayChannel() == RelayChannel.CRAFTING;
        }
        return entity instanceof CrafterBlockEntity && !(entity instanceof RelayChannelSource);
    }

    private static boolean isFrontEndpoint(INetworkNode bus, INetworkNode endpoint, Direction direction) {
        return bus instanceof StorageBusBlockEntity storageBus
                && (endpoint instanceof INetworkStorageEndpoint
                        || endpoint instanceof IFluidStorageNode
                        || endpoint instanceof IChemicalStorageNode
                        || endpoint instanceof INetworkPoolNode)
                && storageBus.getBlockState().getValue(StorageBusBlock.FACING) == direction;
    }

    public static void findControllerAndRebuild(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide() || !level.isLoaded(startPos)) {
            return;
        }
        if (IS_REBUILDING.get()) {
            return;
        }

        // 1. Remember old network at startPos if any
        ResourceNetwork oldNetwork = null;
        BlockEntity startEntity = level.getBlockEntity(startPos);
        if (startEntity instanceof INetworkNode node && node.getNetwork() != null) {
            oldNetwork = node.getNetwork();
        }

        // 2. Rebuild network for current controller reachable from startPos
        ControllerBlockEntity currentController = findController(level, startPos);
        if (currentController != null) {
            ResourceNetwork network = currentController.getNetwork();
            if (network != null) {
                rebuildNetwork(currentController.getLevel(), currentController.getBlockPos(), network);
            }
        } else if (startEntity instanceof INetworkNode node) {
            node.setNetwork(null);
        }

        // Rebuild the detached old network too, so its former nodes cannot keep a stale connection.
        if (oldNetwork != null && (currentController == null || oldNetwork != currentController.getNetwork())) {
            ControllerBlockEntity oldController = oldNetwork.getController();
            if (oldController != null && !oldController.isRemoved()) {
                rebuildNetwork(oldController.getLevel(), oldController.getBlockPos(), oldNetwork);
            }
        }
    }
}
