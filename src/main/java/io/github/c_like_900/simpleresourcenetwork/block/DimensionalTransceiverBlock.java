package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.DimensionalTransceiverBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Dimensional Transceiver Block (Tier 2).
 * Transmits resource network connectivity across different dimensions (Overworld, Nether, End).
 */
public class DimensionalTransceiverBlock extends WirelessTransceiverBlock {

    public DimensionalTransceiverBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DimensionalTransceiverBlockEntity(pos, state);
    }
}
