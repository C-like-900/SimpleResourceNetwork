package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.Optional;

/** A missing neighbor is unknown, never a reason to fetch a chunk or assume that a signal is absent. */
public final class LoadedRedstoneSignal {
    private LoadedRedstoneSignal() {}

    public static Optional<Boolean> sample(Level level, BlockPos position) {
        boolean unknown = false;
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = position.relative(direction);
            if (!level.isLoaded(neighbor)) {
                unknown = true;
                continue;
            }
            var state = level.getBlockState(neighbor);
            if (state.getSignal(level, neighbor, direction) > 0) {
                return Optional.of(true);
            }
            if (state.isRedstoneConductor(level, neighbor)) {
                for (Direction direct : Direction.values()) {
                    BlockPos source = neighbor.relative(direct);
                    if (!level.isLoaded(source)) {
                        unknown = true;
                    } else if (level.getBlockState(source).getDirectSignal(level, source, direct) > 0) {
                        return Optional.of(true);
                    }
                }
            }
        }
        return unknown ? Optional.empty() : Optional.of(false);
    }
}
