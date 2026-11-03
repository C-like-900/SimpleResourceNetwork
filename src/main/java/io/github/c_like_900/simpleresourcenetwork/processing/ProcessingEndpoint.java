package io.github.c_like_900.simpleresourcenetwork.processing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** One loaded supplier face; list order is the routing order configured at its pattern source. */
public record ProcessingEndpoint(
        ServerLevel level, BlockPos providerPos, BlockPos targetPos, Direction targetFace, int orderIndex) {
    public ProcessingEndpoint(ServerLevel level, BlockPos providerPos, BlockPos targetPos, Direction targetFace) {
        this(level, providerPos, targetPos, targetFace, -1);
    }
}
