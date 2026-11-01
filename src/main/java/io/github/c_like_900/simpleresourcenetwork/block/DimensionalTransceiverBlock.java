package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.DimensionalTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.NetworkLinkerRenderer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * Dimensional Transceiver Block (Tier 2). Transmits resource network connectivity across different dimensions
 * (Overworld, Nether, End).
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

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof WirelessTransceiverBlockEntity transceiver && transceiver.isNetworkActive()) {
            for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                if (!target.dimension().equals(level.dimension())) {
                    int color = NetworkLinkerRenderer.getDimensionColor(target.dimension()) & 0x00FFFFFF;
                    if (random.nextInt(3) == 0) {
                        double px = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
                        double py = pos.getY() + 1.02;
                        double pz = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
                        level.addParticle(new DustParticleOptions(color, 0.85F), px, py, pz, 0.0, 0.025, 0.0);
                    }
                    if (random.nextInt(5) == 0) {
                        double px = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.5;
                        double py = pos.getY() + 0.6 + (random.nextDouble() - 0.5) * 0.4;
                        double pz = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.5;
                        level.addParticle(
                                ParticleTypes.PORTAL,
                                px,
                                py,
                                pz,
                                (random.nextDouble() - 0.5) * 0.2,
                                (random.nextDouble() - 0.5) * 0.2,
                                (random.nextDouble() - 0.5) * 0.2);
                    }
                }
            }
        }
    }
}
