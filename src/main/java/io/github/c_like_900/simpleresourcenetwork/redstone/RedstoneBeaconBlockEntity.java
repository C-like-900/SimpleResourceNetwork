package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

/**
 * Network node that emits redstone power on a named channel when toggled or pulsed from a Monitor touch button or its
 * own configuration menu.
 */
public final class RedstoneBeaconBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static final int MAX_CHANNEL_LENGTH = 32;
    public static final String DEFAULT_CHANNEL = "Канал 1";
    public static final int MIN_STRENGTH = 1;
    public static final int MAX_STRENGTH = 15;

    private @Nullable ResourceNetwork network;
    private String channel = DEFAULT_CHANNEL;
    private RedstoneBeaconMode mode = RedstoneBeaconMode.TOGGLE;
    private int signalStrength = MAX_STRENGTH;
    private boolean active;
    private int pulseTicksRemaining;

    public RedstoneBeaconBlockEntity(BlockPos pos, BlockState state) {
        super(RedstoneFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public static String sanitizeChannel(@Nullable String raw) {
        if (raw == null) {
            return DEFAULT_CHANNEL;
        }
        String cleaned = raw.replace('\n', ' ').replace('\r', ' ').strip();
        if (cleaned.length() > MAX_CHANNEL_LENGTH) {
            cleaned = cleaned.substring(0, MAX_CHANNEL_LENGTH).strip();
        }
        return cleaned.isEmpty() ? DEFAULT_CHANNEL : cleaned;
    }

    public String getChannel() {
        return channel;
    }

    public RedstoneBeaconMode getMode() {
        return mode;
    }

    public int getSignalStrength() {
        return signalStrength;
    }

    public boolean isActive() {
        return active;
    }

    public int getPulseTicksRemaining() {
        return pulseTicksRemaining;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    /** Effective redstone output: shuts down cleanly if attached to a powerless network. */
    public boolean isEffectivelyPowered() {
        if (!active) {
            return false;
        }
        return network == null || network.isActive();
    }

    public int getEffectiveSignal() {
        return isEffectivelyPowered() ? signalStrength : 0;
    }

    public boolean matchesChannel(@Nullable String filter) {
        if (filter == null || filter.isBlank()) {
            return true;
        }
        return channel.equalsIgnoreCase(filter.strip());
    }

    public void applyConfig(String newChannel, RedstoneBeaconMode newMode, int newStrength) {
        if (level == null || level.isClientSide()) {
            return;
        }
        this.channel = sanitizeChannel(newChannel);
        this.mode = newMode == null ? RedstoneBeaconMode.TOGGLE : newMode;
        this.signalStrength = Math.clamp(newStrength, MIN_STRENGTH, MAX_STRENGTH);
        if (!this.mode.isPulse()) {
            this.pulseTicksRemaining = 0;
        }
        syncPowerAndState(true);
    }

    /** Toggles or fires a timed pulse depending on configured mode. */
    public boolean trigger() {
        if (level == null || level.isClientSide()) {
            return false;
        }
        if (mode.isPulse()) {
            active = true;
            pulseTicksRemaining = mode.pulseTicks();
        } else {
            active = !active;
            pulseTicksRemaining = 0;
        }
        syncPowerAndState(true);
        playClickSound(active);
        return active;
    }

    /** Forces a synchronized state for multi-beacon channels toggled from a Monitor button. */
    public void setSynchronizedState(boolean targetActive) {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (mode.isPulse()) {
            active = true;
            pulseTicksRemaining = mode.pulseTicks();
        } else {
            active = targetActive;
            pulseTicksRemaining = 0;
        }
        syncPowerAndState(true);
        playClickSound(active);
    }

    private void playClickSound(boolean enabled) {
        if (level != null) {
            level.playSound(
                    null,
                    worldPosition,
                    SoundEvents.COMPARATOR_CLICK,
                    SoundSource.BLOCKS,
                    0.5f,
                    enabled ? 1.15f : 0.8f);
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (pulseTicksRemaining > 0) {
            pulseTicksRemaining--;
            if (pulseTicksRemaining == 0 && active) {
                active = false;
                syncPowerAndState(true);
                return;
            }
        }
        boolean desiredPowered = isEffectivelyPowered();
        if (getBlockState().hasProperty(RedstoneBeaconBlock.POWERED)
                && getBlockState().getValue(RedstoneBeaconBlock.POWERED) != desiredPowered) {
            syncPowerAndState(false);
        }
    }

    public void syncPowerAndState(boolean alwaysNotifyNeighbors) {
        setChanged();
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        boolean desired = isEffectivelyPowered();
        boolean stateChanged = false;
        if (state.hasProperty(RedstoneBeaconBlock.POWERED) && state.getValue(RedstoneBeaconBlock.POWERED) != desired) {
            state = state.setValue(RedstoneBeaconBlock.POWERED, desired);
            level.setBlock(worldPosition, state, Block.UPDATE_ALL);
            stateChanged = true;
        } else {
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
        if (stateChanged || alwaysNotifyNeighbors) {
            Block block = state.getBlock();
            level.updateNeighborsAt(worldPosition, block);
            if (state.hasProperty(RedstoneBeaconBlock.FACING)) {
                Direction attached = state.getValue(RedstoneBeaconBlock.FACING);
                level.updateNeighborsAt(worldPosition.relative(attached), block);
            }
        }
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        buf.writeUtf(channel, MAX_CHANNEL_LENGTH);
        buf.writeVarInt(mode.id());
        buf.writeVarInt(signalStrength);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
    }

    public RedstoneBeaconStatePayload createStatePayload(int containerId) {
        return new RedstoneBeaconStatePayload(
                containerId, worldPosition, channel, mode.id(), signalStrength, active, isNetworkActive());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.redstone_beacon");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new RedstoneBeaconMenu(containerId, playerInventory, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Channel", channel);
        output.putString("Mode", mode.key());
        output.putInt("Strength", signalStrength);
        output.putBoolean("Active", active);
        output.putInt("PulseTicks", pulseTicksRemaining);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        channel = sanitizeChannel(input.getStringOr("Channel", DEFAULT_CHANNEL));
        mode = RedstoneBeaconMode.byKey(input.getStringOr("Mode", RedstoneBeaconMode.TOGGLE.key()));
        signalStrength = Math.clamp(input.getIntOr("Strength", MAX_STRENGTH), MIN_STRENGTH, MAX_STRENGTH);
        active = input.getBooleanOr("Active", false);
        pulseTicksRemaining = Math.max(0, input.getIntOr("PulseTicks", 0));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
