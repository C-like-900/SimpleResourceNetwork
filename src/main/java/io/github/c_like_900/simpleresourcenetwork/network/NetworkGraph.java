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

    /**
     * Traverses connected nodes starting from the controller and connects them to the given network.
     */
    public static void rebuildNetwork(Level level, BlockPos controllerPos, ResourceNetwork network) {
        if (level == null || level.isClientSide()) return;

        network.clear();

        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();

        visited.add(controllerPos);
        queue.add(controllerPos);

        while (!queue.isEmpty()) {
            BlockPos currentPos = queue.poll();

            for (Direction dir : Direction.values()) {
                BlockPos neighborPos = currentPos.relative(dir);
                if (visited.contains(neighborPos)) continue;

                BlockEntity be = level.getBlockEntity(neighborPos);
                if (be instanceof INetworkNode neighborNode) {
                    visited.add(neighborPos);
                    network.addNode(neighborNode);
                    queue.add(neighborPos);
                }
            }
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
            if (be instanceof INetworkNode) {
                for (Direction dir : Direction.values()) {
                    BlockPos neighbor = current.relative(dir);
                    if (!visited.contains(neighbor)) {
                        visited.add(neighbor);
                        queue.add(neighbor);
                    }
                }
            }
        }
        return null;
    }

    public static void findControllerAndRebuild(Level level, BlockPos startPos) {
        io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity controller = findController(level, startPos);
        if (controller != null) {
            ResourceNetwork network = controller.getNetwork();
            if (network != null) {
                rebuildNetwork(level, controller.getBlockPos(), network);
            }
        }
    }
}
