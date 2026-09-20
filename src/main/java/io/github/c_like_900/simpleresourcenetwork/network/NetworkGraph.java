package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.*;

/**
 * Utility to discover and rebuild network connectivity graphs.
 */
public class NetworkGraph {

    private static final ThreadLocal<Boolean> IS_REBUILDING = ThreadLocal.withInitial(() -> false);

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

            Set<BlockPos> visited = new HashSet<>();
            Queue<BlockPos> queue = new ArrayDeque<>();
            List<io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity> controllers = new ArrayList<>();

            BlockEntity rootBe = level.getBlockEntity(controllerPos);
            if (rootBe instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity rootController) {
                controllers.add(rootController);
            }

            visited.add(controllerPos);
            queue.add(controllerPos);

            while (!queue.isEmpty()) {
                BlockPos currentPos = queue.poll();
                BlockEntity currentBe = level.getBlockEntity(currentPos);
                INetworkNode currentNode = currentBe instanceof INetworkNode n ? n : null;

                for (Direction dir : Direction.values()) {
                    if (currentNode != null && !currentNode.canConnectOnSide(dir)) continue;

                    BlockPos neighborPos = currentPos.relative(dir);
                    if (visited.contains(neighborPos)) continue;

                    BlockEntity be = level.getBlockEntity(neighborPos);
                    if (be instanceof INetworkNode neighborNode) {
                        if (!neighborNode.canConnectOnSide(dir.getOpposite())) continue;

                        if (be instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity otherController) {
                            visited.add(neighborPos);
                            controllers.add(otherController);
                            queue.add(neighborPos);
                        } else {
                            visited.add(neighborPos);
                            network.addNode(neighborNode);
                            queue.add(neighborPos);
                        }
                    }
                }
            }

            boolean hasConflict = controllers.size() > 1;
            for (io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity c : controllers) {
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

    public static io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity findController(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide()) return null;

        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        visited.add(startPos);
        queue.add(startPos);

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            BlockEntity be = level.getBlockEntity(current);
            if (be instanceof io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity controller) {
                return controller;
            }
            if (be instanceof INetworkNode currentNode) {
                for (Direction dir : Direction.values()) {
                    if (!currentNode.canConnectOnSide(dir)) continue;

                    BlockPos neighbor = current.relative(dir);
                    if (!visited.contains(neighbor)) {
                        BlockEntity neighborBe = level.getBlockEntity(neighbor);
                        if (neighborBe instanceof INetworkNode neighborNode) {
                            if (!neighborNode.canConnectOnSide(dir.getOpposite())) continue;
                            visited.add(neighbor);
                            queue.add(neighbor);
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

        io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity controller = findController(level, startPos);
        if (controller != null) {
            ResourceNetwork network = controller.getNetwork();
            if (network != null) {
                rebuildNetwork(level, controller.getBlockPos(), network);
            }
        }
    }
}
