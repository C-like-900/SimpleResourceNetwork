package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannelSource;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEndpoint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Loaded-only traversal with finite work, even for cycles or a cross-dimensional relay mesh. */
public final class EntangledTopology {
    public static final int MAX_VISITED = 4096;

    private record Visit(ServerLevel level, BlockPos pos) {}

    private EntangledTopology() {}

    public static Map<ProviderAddress, ProcessingEndpoint> scan(ServerLevel level, BlockPos source, Direction output) {
        Map<ProviderAddress, ProcessingEndpoint> found = new LinkedHashMap<>();
        BlockPos first = source.relative(output);
        if (!level.isLoaded(first)) {
            return found;
        }
        if (providerFacing(level.getBlockEntity(first)) == output.getOpposite()) {
            return found;
        }
        var queue = new ArrayDeque<Visit>();
        var visited = new HashSet<ProviderAddress>();
        queue.add(new Visit(level, first));
        while (!queue.isEmpty() && visited.size() < MAX_VISITED && found.size() < ProviderOrder.MAX_PROVIDERS) {
            Visit current = queue.removeFirst();
            ServerLevel world = current.level();
            BlockPos pos = current.pos();
            if (!world.isLoaded(pos) || !visited.add(new ProviderAddress(world.dimension(), pos))) {
                continue;
            }
            var state = world.getBlockState(pos);
            Direction facing = providerFacing(world.getBlockEntity(pos));
            if (facing != null) {
                BlockPos target = pos.relative(facing);
                if (world.isLoaded(target)) {
                    found.put(
                            new ProviderAddress(world.dimension(), pos),
                            new ProcessingEndpoint(world, pos, target, facing.getOpposite()));
                }
                continue;
            }
            boolean cable = state.getBlock() instanceof EntangledCableBlock;
            var entity = world.getBlockEntity(pos);
            boolean relay =
                    entity instanceof WirelessTransceiverBlockEntity transceiver
                            && transceiver.getRelayChannel() == RelayChannel.ENTANGLED;
            if (!cable && !relay) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos adjacent = pos.relative(direction);
                if (!world.isLoaded(adjacent)) {
                    continue;
                }
                // An attachment's machine-facing side is not a cable port.
                if (providerFacing(world.getBlockEntity(adjacent)) == direction.getOpposite()) {
                    continue;
                }
                queue.add(new Visit(world, adjacent));
            }
            if (relay) {
                var transceiver = (WirelessTransceiverBlockEntity) entity;
                for (var target : transceiver.resolveTargets(world.getServer())) {
                    if (target.level() instanceof ServerLevel remote && remote.isLoaded(target.pos())) {
                        queue.add(new Visit(remote, target.pos()));
                    }
                }
            }
        }
        return found;
    }

    /** Ordinary crafters provide the processing faces; the former attachment ID remains readable in old worlds. */
    public static @Nullable Direction providerFacing(@Nullable BlockEntity entity) {
        if (entity instanceof CrafterBlockEntity && !(entity instanceof RelayChannelSource)) {
            return entity.getBlockState().getValue(CrafterBlock.FACING);
        }
        if (entity instanceof EntangledProviderBlockEntity) {
            return entity.getBlockState().getValue(EntangledProviderBlock.FACING);
        }
        return null;
    }
}
