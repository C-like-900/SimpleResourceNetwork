package io.github.c_like_900.simpleresourcenetwork.relay;

import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph.NodeLocation;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Orange pattern references, including loaded mutual wireless edges; never traverses black or green cables. */
public final class CraftingRelayRoutes {
    private record Position(Level level, BlockPos pos) {}

    private CraftingRelayRoutes() {}

    public static List<PatternStorageBlockEntity> referencedStorages(Level level, BlockPos crafterPos) {
        if (level == null || !level.isLoaded(crafterPos)) {
            return List.of();
        }
        var queue = new ArrayDeque<Position>();
        Set<NodeLocation> visited = new LinkedHashSet<>();
        Set<PatternStorageBlockEntity> result = new LinkedHashSet<>();
        queue.add(new Position(level, crafterPos.immutable()));
        while (!queue.isEmpty() && visited.size() < 8192) {
            Position current = queue.removeFirst();
            Level currentLevel = current.level();
            if (!currentLevel.isLoaded(current.pos())
                    || !visited.add(new NodeLocation(currentLevel.dimension(), current.pos()))) {
                continue;
            }
            var currentEntity = currentLevel.getBlockEntity(current.pos());
            if (currentEntity instanceof PatternStorageBlockEntity storage) {
                result.add(storage);
                continue;
            }
            boolean cable = currentLevel.getBlockState(current.pos()).getBlock() instanceof CraftingCableBlock;
            boolean relay =
                    currentEntity instanceof WirelessTransceiverBlockEntity transceiver
                            && transceiver.getRelayChannel() == RelayChannel.CRAFTING;
            if (!cable && !relay && !current.pos().equals(crafterPos)) {
                continue;
            }
            if (relay) {
                var transceiver = (WirelessTransceiverBlockEntity) currentEntity;
                for (var target : transceiver.resolveTargets(currentLevel.getServer())) {
                    queue.add(new Position(target.level(), target.pos()));
                }
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.pos().relative(direction);
                if (!currentLevel.isLoaded(next)) {
                    continue;
                }
                var state = currentLevel.getBlockState(next);
                if (state.getBlock() instanceof CraftingCableBlock) {
                    queue.add(new Position(currentLevel, next));
                    continue;
                }
                var nextEntity = currentLevel.getBlockEntity(next);
                if (nextEntity instanceof PatternStorageBlockEntity
                        && state.getValue(PatternStorageBlock.FACING) == direction.getOpposite()) {
                    queue.add(new Position(currentLevel, next));
                } else if (nextEntity instanceof WirelessTransceiverBlockEntity transceiver
                        && transceiver.getRelayChannel() == RelayChannel.CRAFTING) {
                    queue.add(new Position(currentLevel, next));
                }
            }
        }
        return List.copyOf(result);
    }
}
