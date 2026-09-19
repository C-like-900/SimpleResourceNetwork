package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.energy.EnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Master Controller tile entity managing network state and FE power.
 */
public class ControllerBlockEntity extends BlockEntity implements INetworkNode {
    private final EnergyStorage energy = new EnergyStorage(50_000, 1_000, 1_000, 50_000);
    private ResourceNetwork network;
    private int tickCount = 0;

    public ControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROLLER.get(), pos, state);
    }

    public EnergyStorage getEnergyStorage() {
        return energy;
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Nullable
    @Override
    public ResourceNetwork getNetwork() {
        if (network == null && level != null && !level.isClientSide()) {
            network = new ResourceNetwork(level, worldPosition);
            NetworkGraph.rebuildNetwork(level, worldPosition, network);
        }
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;

        tickCount++;

        // Initialize or periodic graph refresh (every 40 ticks = 2 seconds)
        if (network == null || tickCount % 40 == 0) {
            if (network == null) {
                network = new ResourceNetwork(level, worldPosition);
            }
            NetworkGraph.rebuildNetwork(level, worldPosition, network);
        }

        // Energy consumption (10 FE/t)
        boolean hasPower = energy.getEnergyStored() >= 10;
        if (hasPower) {
            energy.extractEnergy(10, false);
        }

        // Always keep network active if there's power or for creative testing
        boolean isActive = hasPower || energy.getMaxEnergyStored() == 0;
        if (network != null) {
            network.setActive(isActive);
        }

        // Sync visual lit state
        boolean currentLit = getBlockState().getValue(ControllerBlock.LIT);
        if (currentLit != isActive) {
            level.setBlock(worldPosition, getBlockState().setValue(ControllerBlock.LIT, isActive), 3);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Energy", energy.getEnergyStored());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        int savedEnergy = input.getIntOr("Energy", 0);
        energy.extractEnergy(energy.getEnergyStored(), false);
        energy.receiveEnergy(savedEnergy, false);
    }
}
