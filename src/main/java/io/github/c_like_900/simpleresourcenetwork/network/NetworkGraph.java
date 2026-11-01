package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Utility to discover and rebuild network connectivity graphs across cables,
 * machine nodes, and wireless/dimensional transceivers.
 */
public class NetworkGraph {

    private static final ThreadLocal<Boolean> IS_REBUILDING = ThreadLocal.withInitial(() -> false);

    public record NodeLocation(ResourceKey<Level> dimension, BlockPos pos) {}

    /**
     * Traverses connected nodes starting from the controller and connects them to the given network.
     * If more than 1 controller is detected, sets conflict on all of them and disables the network.
     */
    public static void rebuildNetwork(Level level, BlockPos controllerPos, ResourceNetwork network) {
        if (level == null || level.isClientSide() || network == null) return;
        if (IS_REBUILDING.get()) return;

        IS_REBUILDING.set(true);
        try {
            network.clear();

            MinecraftServer server = level.getServer();
            NodeLocation rootLoc = new NodeLocation(level.dimension(), controllerPos);

            Set<NodeLocation> visited = new HashSet<>();
            Queue<NodeLocation> queue = new ArrayDeque<>();
            List<ControllerBlockEntity> controllers = new ArrayList<>();

            BlockEntity rootBe = level.getBlockEntity(controllerPos);
            if (rootBe instanceof ControllerBlockEntity rootController) {
                controllers.add(rootController);
            }

            visited.add(rootLoc);
            queue.add(rootLoc);

            while (!queue.isEmpty()) {
                NodeLocation currentLoc = queue.poll();
                Level currentLevel = currentLoc.dimension().equals(level.dimension())
                        ? level
                        : (server != null ? server.getLevel(currentLoc.dimension()) : null);

                if (currentLevel == null || !currentLevel.isLoaded(currentLoc.pos())) continue;

                BlockEntity currentBe = currentLevel.getBlockEntity(currentLoc.pos());
                INetworkNode currentNode = currentBe instanceof INetworkNode n ? n : null;
                BlockState currentState = currentLevel.getBlockState(currentLoc.pos());
                boolean isCraftingCable = currentState.getBlock() instanceof CraftingCableBlock;

                if (currentNode != null || isCraftingCable) {
                    // 1. Traverse 6 physical neighbors
                    for (Direction dir : Direction.values()) {
                        if (currentNode != null && !isCraftingCable && !currentNode.canConnectOnSide(dir)) continue;

                        BlockPos neighborPos = currentLoc.pos().relative(dir);
                        NodeLocation neighborLoc = new NodeLocation(currentLoc.dimension(), neighborPos);
                        if (visited.contains(neighborLoc)) continue;

                        BlockState neighborState = currentLevel.getBlockState(neighborPos);
                        if (neighborState.getBlock() instanceof CraftingCableBlock) {
                            if (isCraftingCable || currentBe instanceof CrafterBlockEntity || currentBe instanceof PatternStorageBlockEntity) {
                                visited.add(neighborLoc);
                                queue.add(neighborLoc);
                            }
                            continue;
                        }

                        BlockEntity be = currentLevel.getBlockEntity(neighborPos);
                        if (isCraftingCable) {
                            if (be instanceof CrafterBlockEntity crafterNode) {
                                visited.add(neighborLoc);
                                network.addNode(crafterNode);
                                queue.add(neighborLoc);
                            } else if (be instanceof PatternStorageBlockEntity storageNode) {
                                visited.add(neighborLoc);
                                network.addNode(storageNode);
                                queue.add(neighborLoc);
                            }
                        } else if (be instanceof INetworkNode neighborNode) {
                            if (!neighborNode.canConnectOnSide(dir.getOpposite())) continue;

                            visited.add(neighborLoc);
                            if (be instanceof ControllerBlockEntity otherController) {
                                controllers.add(otherController);
                                queue.add(neighborLoc);
                            } else {
                                network.addNode(neighborNode);
                                queue.add(neighborLoc);
                            }
                        }
                    }
                }

                // 2. Traverse wireless / dimensional links
                if (currentBe instanceof WirelessTransceiverBlockEntity transceiver) {
                    int range = rootBe instanceof ControllerBlockEntity root ? root.getWirelessRange() : 16;
                    for (WirelessTarget target : transceiver.resolveTargets(server, range)) {
                        if (target != null && target.level().isLoaded(target.pos())) {
                            BlockEntity targetBe = target.level().getBlockEntity(target.pos());
                            if (targetBe instanceof WirelessTransceiverBlockEntity targetTransceiver) {
                                NodeLocation targetLoc = new NodeLocation(target.level().dimension(), target.pos());
                                if (!visited.contains(targetLoc)) {
                                    visited.add(targetLoc);
                                    network.addNode(targetTransceiver);
                                    queue.add(targetLoc);
                                }
                            }
                        }
                    }
                }
            }

            boolean hasConflict = controllers.size() > 1;
            for (ControllerBlockEntity c : controllers) {
                c.setConflict(hasConflict);
            }

            if (hasConflict) {
                network.clear();
                network.setActive(false);
            }
        } finally {
            IS_REBUILDING.set(false);
        }
    }

    public static ControllerBlockEntity findController(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide()) return null;

        MinecraftServer server = level.getServer();
        NodeLocation rootLoc = new NodeLocation(level.dimension(), startPos);

        Set<NodeLocation> visited = new HashSet<>();
        Queue<NodeLocation> queue = new ArrayDeque<>();
        visited.add(rootLoc);
        queue.add(rootLoc);

        while (!queue.isEmpty()) {
            NodeLocation currentLoc = queue.poll();
            Level currentLevel = currentLoc.dimension().equals(level.dimension())
                    ? level
                    : (server != null ? server.getLevel(currentLoc.dimension()) : null);

            if (currentLevel == null || !currentLevel.isLoaded(currentLoc.pos())) continue;

            BlockEntity be = currentLevel.getBlockEntity(currentLoc.pos());
            if (be instanceof ControllerBlockEntity controller) {
                return controller;
            }

            BlockState currentState = currentLevel.getBlockState(currentLoc.pos());
            boolean isCraftingCable = currentState.getBlock() instanceof CraftingCableBlock;
            INetworkNode currentNode = be instanceof INetworkNode n ? n : null;

            if (currentNode != null || isCraftingCable) {
                // 1. Traverse 6 physical neighbors
                for (Direction dir : Direction.values()) {
                    if (currentNode != null && !isCraftingCable && !currentNode.canConnectOnSide(dir)) continue;

                    BlockPos neighbor = currentLoc.pos().relative(dir);
                    NodeLocation neighborLoc = new NodeLocation(currentLoc.dimension(), neighbor);
                    if (visited.contains(neighborLoc)) continue;

                    BlockState neighborState = currentLevel.getBlockState(neighbor);
                    if (neighborState.getBlock() instanceof CraftingCableBlock) {
                        if (isCraftingCable || be instanceof CrafterBlockEntity || be instanceof PatternStorageBlockEntity) {
                            visited.add(neighborLoc);
                            queue.add(neighborLoc);
                        }
                        continue;
                    }

                    BlockEntity neighborBe = currentLevel.getBlockEntity(neighbor);
                    if (isCraftingCable) {
                        if (neighborBe instanceof CrafterBlockEntity || neighborBe instanceof PatternStorageBlockEntity) {
                            visited.add(neighborLoc);
                            queue.add(neighborLoc);
                        }
                    } else if (neighborBe instanceof INetworkNode neighborNode) {
                        if (!neighborNode.canConnectOnSide(dir.getOpposite())) continue;
                        visited.add(neighborLoc);
                        queue.add(neighborLoc);
                    }
                }

                // 2. Traverse wireless links
                if (be instanceof WirelessTransceiverBlockEntity transceiver) {
                    for (WirelessTarget target : transceiver.resolveTargets(server)) {
                        if (target != null && target.level().isLoaded(target.pos())) {
                            NodeLocation targetLoc = new NodeLocation(target.level().dimension(), target.pos());
                            if (!visited.contains(targetLoc)) {
                                BlockEntity targetBe = target.level().getBlockEntity(target.pos());
                                if (targetBe instanceof WirelessTransceiverBlockEntity) {
                                    visited.add(targetLoc);
                                    queue.add(targetLoc);
                                }
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    public static void findControllerAndRebuild(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide()) return;
        if (IS_REBUILDING.get()) return;

        // 1. Remember old network at startPos if any
        ResourceNetwork oldNetwork = null;
        BlockEntity startBe = level.getBlockEntity(startPos);
        if (startBe instanceof INetworkNode node && node.getNetwork() != null) {
            oldNetwork = node.getNetwork();
        }

        // 2. Rebuild network for current controller reachable from startPos
        ControllerBlockEntity currentController = findController(level, startPos);
        if (currentController != null) {
            ResourceNetwork network = currentController.getNetwork();
            if (network != null) {
                rebuildNetwork(currentController.getLevel(), currentController.getBlockPos(), network);
            }
        } else if (startBe instanceof INetworkNode node) {
            node.setNetwork(null);
        }

        // 3. If startPos previously belonged to a network whose controller is no longer reachable, rebuild old network too!
        if (oldNetwork != null && (currentController == null || oldNetwork != currentController.getNetwork())) {
            ControllerBlockEntity oldController = oldNetwork.getController();
            if (oldController != null && !oldController.isRemoved()) {
                rebuildNetwork(oldController.getLevel(), oldController.getBlockPos(), oldNetwork);
            }
        }
    }
}
