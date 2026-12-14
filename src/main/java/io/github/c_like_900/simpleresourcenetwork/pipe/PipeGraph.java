package io.github.c_like_900.simpleresourcenetwork.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * BFS graph traversal utilities for logistic pipe assemblies.
 *
 * <ul>
 *   <li>Channel traversal ({@link #findEndpoints}) walks ONLY pipes sharing the target {@link PipeChannel} bit,
 *       enabling natural physical channel splitting out of a Universal Pipe into specialized pipes.
 *   <li>Network-sync traversal ({@link #collectSyncBranch}) walks ALL physically connected pipes regardless of channel
 *       so touching a network cable once upgrades the entire connected pipe assembly.
 * </ul>
 */
public final class PipeGraph {
    private static final int MAX_PIPE_TRAVERSAL = 2048;

    private PipeGraph() {}

    public record Endpoint(
            LogisticPipeBlockEntity pipe,
            BlockPos pipePos,
            Direction face,
            BlockPos targetPos,
            Direction accessSide,
            int distance,
            PipeChannelConfig config) {}

    public record SyncBranch(List<LogisticPipeBlockEntity> pipes, int activeEndpoints) {}

    /**
     * Collects all reachable non-disconnected endpoints supporting {@code channel} along pipes carrying that channel.
     */
    public static List<Endpoint> findEndpoints(Level level, BlockPos startPos, PipeChannel channel) {
        if (level == null || level.isClientSide() || !level.isLoaded(startPos)) {
            return List.of();
        }
        if (!(level.getBlockEntity(startPos) instanceof LogisticPipeBlockEntity startPipe)
                || !startPipe.getPipeType().supports(channel)) {
            return List.of();
        }

        List<Endpoint> endpoints = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        Queue<Integer> distances = new ArrayDeque<>();

        visited.add(startPos);
        queue.add(startPos);
        distances.add(0);

        while (!queue.isEmpty() && visited.size() < MAX_PIPE_TRAVERSAL) {
            BlockPos currentPos = queue.poll();
            int dist = distances.poll();
            if (!level.isLoaded(currentPos)) {
                continue;
            }
            if (!(level.getBlockEntity(currentPos) instanceof LogisticPipeBlockEntity pipe)) {
                continue;
            }
            if (!pipe.getPipeType().supports(channel)) {
                continue;
            }

            for (Direction dir : Direction.values()) {
                if (pipe.isSideDisconnected(dir)) {
                    continue;
                }
                BlockPos neighborPos = currentPos.relative(dir);
                if (!level.isLoaded(neighborPos)) {
                    continue;
                }
                BlockEntity neighborBe = level.getBlockEntity(neighborPos);
                if (neighborBe instanceof LogisticPipeBlockEntity neighborPipe) {
                    if (neighborPipe.isSideDisconnected(dir.getOpposite())) {
                        continue;
                    }
                    if (pipe.getPipeType().connectsTo(neighborPipe.getPipeType())
                            && neighborPipe.getPipeType().supports(channel)
                            && visited.add(neighborPos)) {
                        queue.add(neighborPos);
                        distances.add(dist + 1);
                    }
                    continue;
                }

                PipeChannelConfig cfg = pipe.getChannelConfig(dir, channel);
                if (cfg.mode() == PipeFaceMode.DISABLED) {
                    continue;
                }
                if (PipeResourceAdapter.supportsChannel(level, neighborPos, dir.getOpposite(), channel)) {
                    endpoints.add(new Endpoint(pipe, currentPos, dir, neighborPos, dir.getOpposite(), dist + 1, cfg));
                }
            }
        }
        return endpoints;
    }

    /**
     * Flood-fills an entire physically connected pipe assembly (across any shared channel seam, including Universal ->
     * specialized splits) so a single network-cable contact propagates controller progression to every pipe in the
     * assembly and counts active EXTRACT/PULL endpoints for scaled FE upkeep.
     */
    public static SyncBranch collectSyncBranch(Level level, BlockPos startPos, Set<BlockPos> globalVisited) {
        if (level == null || level.isClientSide() || !level.isLoaded(startPos)) {
            return new SyncBranch(List.of(), 0);
        }
        if (!(level.getBlockEntity(startPos) instanceof LogisticPipeBlockEntity)) {
            return new SyncBranch(List.of(), 0);
        }
        if (!globalVisited.add(startPos)) {
            return new SyncBranch(List.of(), 0);
        }

        List<LogisticPipeBlockEntity> pipes = new ArrayList<>();
        int activeEndpoints = 0;
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(startPos);

        while (!queue.isEmpty() && pipes.size() < MAX_PIPE_TRAVERSAL) {
            BlockPos currentPos = queue.poll();
            if (!level.isLoaded(currentPos)) {
                continue;
            }
            if (!(level.getBlockEntity(currentPos) instanceof LogisticPipeBlockEntity pipe) || pipe.isRemoved()) {
                continue;
            }
            pipes.add(pipe);
            activeEndpoints += pipe.countActiveDriverChannels();

            for (Direction dir : Direction.values()) {
                if (pipe.isSideDisconnected(dir)) {
                    continue;
                }
                BlockPos neighborPos = currentPos.relative(dir);
                if (!level.isLoaded(neighborPos)) {
                    continue;
                }
                if (level.getBlockEntity(neighborPos) instanceof LogisticPipeBlockEntity neighborPipe
                        && !neighborPipe.isRemoved()
                        && !neighborPipe.isSideDisconnected(dir.getOpposite())
                        && pipe.getPipeType().connectsTo(neighborPipe.getPipeType())
                        && globalVisited.add(neighborPos)) {
                    queue.add(neighborPos);
                }
            }
        }
        return new SyncBranch(List.copyOf(pipes), activeEndpoints);
    }
}
