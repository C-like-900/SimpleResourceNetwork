package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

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

                // 1. Traverse 6 physical neighbors
                for (Direction dir : Direction.values()) {
                    if (currentNode != null && !currentNode.canConnectOnSide(dir)) continue;

                    BlockPos neighborPos = currentLoc.pos().relative(dir);
                    NodeLocation neighborLoc = new NodeLocation(currentLoc.dimension(), neighborPos);
                    if (visited.contains(neighborLoc)) continue;

                    BlockEntity be = currentLevel.getBlockEntity(neighborPos);
                    if (be instanceof INetworkNode neighborNode) {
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

                // 2. Traverse wireless / dimensional links
                if (currentBe instanceof WirelessTransceiverBlockEntity transceiver) {
                    WirelessTarget target = transceiver.resolveTarget(server);
                    if (target != null && target.level().isLoaded(target.pos())) {
                        BlockEntity targetBe = target.level().getBlockEntity(target.pos());
                        if (targetBe instanceof WirelessTransceiverBlockEntity targetTransceiver) {
                            // Register reverse link for bidirectional pathfinding
                            targetTransceiver.setIncomingLink(currentLoc.dimension(), currentLoc.pos());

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

            if (be instanceof INetworkNode currentNode) {
                // 1. Traverse 6 physical neighbors
                for (Direction dir : Direction.values()) {
                    if (!currentNode.canConnectOnSide(dir)) continue;

                    BlockPos neighbor = currentLoc.pos().relative(dir);
                    NodeLocation neighborLoc = new NodeLocation(currentLoc.dimension(), neighbor);
                    if (!visited.contains(neighborLoc)) {
                        BlockEntity neighborBe = currentLevel.getBlockEntity(neighbor);
                        if (neighborBe instanceof INetworkNode neighborNode) {
                            if (!neighborNode.canConnectOnSide(dir.getOpposite())) continue;
                            visited.add(neighborLoc);
                            queue.add(neighborLoc);
                        }
                    }
                }

                // 2. Traverse wireless links (both outgoing card link and incoming reverse link)
                if (be instanceof WirelessTransceiverBlockEntity transceiver) {
                    // Outgoing target from card
                    WirelessTarget target = transceiver.resolveTarget(server);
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

                    // Incoming link from a remote transceiver pointing to this one
                    if (transceiver.getIncomingDim() != null && transceiver.getIncomingPos() != null) {
                        Level inLevel = transceiver.getIncomingDim().equals(level.dimension())
                                ? level
                                : (server != null ? server.getLevel(transceiver.getIncomingDim()) : null);
                        if (inLevel != null && inLevel.isLoaded(transceiver.getIncomingPos())) {
                            NodeLocation inLoc = new NodeLocation(inLevel.dimension(), transceiver.getIncomingPos());
                            if (!visited.contains(inLoc)) {
                                BlockEntity inBe = inLevel.getBlockEntity(transceiver.getIncomingPos());
                                if (inBe instanceof WirelessTransceiverBlockEntity) {
                                    visited.add(inLoc);
                                    queue.add(inLoc);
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

        ControllerBlockEntity controller = findController(level, startPos);
        if (controller != null) {
            ResourceNetwork network = controller.getNetwork();
            if (network != null) {
                rebuildNetwork(controller.getLevel(), controller.getBlockPos(), network);
            }
        }
    }
}
