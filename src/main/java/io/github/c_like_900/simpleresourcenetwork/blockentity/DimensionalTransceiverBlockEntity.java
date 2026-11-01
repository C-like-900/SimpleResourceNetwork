package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block Entity for Tier 2 Cross-Dimensional Network Transceiver. Can transmit resource network connections across
 * different dimensions (Overworld, Nether, End).
 */
public class DimensionalTransceiverBlockEntity extends WirelessTransceiverBlockEntity {

    public DimensionalTransceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIMENSIONAL_TRANSCEIVER.get(), pos, state);
    }

    @Override
    public boolean isDimensional() {
        return true;
    }
}
