package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEmitter;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.UUID;

/** The provider stores identity and a scheduled pulse, never ingredients or crafting jobs. */
public final class EntangledProviderBlockEntity extends BlockEntity implements ProcessingEmitter {
    public static final int PULSE_TICKS = 4;
    private UUID owner = new UUID(0, 0);
    private long pulseUntil;

    public EntangledProviderBlockEntity(BlockPos pos, BlockState state) {
        super(EntangledFeature.PROVIDER_ENTITY.get(), pos, state);
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    @Override
    public UUID processingOwner() {
        return owner;
    }

    @Override
    public void pulseForProcessing() {
        if (level == null || level.isClientSide()) {
            return;
        }
        pulseUntil = level.getGameTime() + PULSE_TICKS;
        if (!getBlockState().getValue(EntangledProviderBlock.POWERED)) {
            level.setBlock(
                    worldPosition, getBlockState().setValue(EntangledProviderBlock.POWERED, true), Block.UPDATE_ALL);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        level.scheduleTick(worldPosition, getBlockState().getBlock(), PULSE_TICKS);
        setChanged();
    }

    public void finishPulse() {
        if (level == null || level.isClientSide()) {
            return;
        }
        long remaining = pulseUntil - level.getGameTime();
        if (remaining > 0) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.min(PULSE_TICKS, remaining));
            return;
        }
        if (getBlockState().getValue(EntangledProviderBlock.POWERED)) {
            level.setBlock(
                    worldPosition, getBlockState().setValue(EntangledProviderBlock.POWERED, false), Block.UPDATE_ALL);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("ProcessingOwner", owner.toString());
        output.putLong("PulseUntil", pulseUntil);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        try {
            owner = UUID.fromString(input.getStringOr("ProcessingOwner", "00000000-0000-0000-0000-000000000000"));
        } catch (IllegalArgumentException ignored) {
            owner = new UUID(0, 0);
        }
        pulseUntil = input.getLongOr("PulseUntil", 0);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide() && getBlockState().getValue(EntangledProviderBlock.POWERED)) {
            pulseUntil = Math.min(pulseUntil, level.getGameTime() + PULSE_TICKS);
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }
}
