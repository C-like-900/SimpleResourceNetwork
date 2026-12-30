package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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

/** Network node suppressing natural mob spawns in a configurable cubic radius without placing light sources. */
public final class SpawnSuppressorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private @Nullable ResourceNetwork network;
    private SpawnControlMath.SuppressorConfig config = SpawnControlMath.SuppressorConfig.DEFAULT;
    private long blockedCount;
    private boolean suppressionActive;

    public SpawnSuppressorBlockEntity(BlockPos pos, BlockState state) {
        super(SpawnControlFeature.SUPPRESSOR_ENTITY.get(), pos, state);
    }

    public SpawnControlMath.SuppressorConfig getConfig() {
        return config;
    }

    public long getBlockedCount() {
        return blockedCount;
    }

    public boolean isSuppressionActive() {
        return suppressionActive;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public int getEnergyDrainPerTick() {
        return suppressionActive ? SpawnControlMath.suppressorDrainPerTick(config.radius()) : 0;
    }

    public void recordBlockedSpawn() {
        blockedCount++;
    }

    public void applyConfig(SpawnControlMath.SuppressorConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        updateRuntimeState();
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) {
            updateRuntimeState();
        }
    }

    public void updateRuntimeState() {
        if (level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        SpawnControlRegistry.registerSuppressor(this);
        boolean hasRs = level.hasNeighborSignal(worldPosition);
        boolean next = isNetworkActive() && SpawnControlMath.redstoneAllows(config.redstoneMode(), hasRs);
        if (next != suppressionActive) {
            suppressionActive = next;
            BlockState st = getBlockState();
            if (st.hasProperty(SpawnSuppressorBlock.ACTIVE) && st.getValue(SpawnSuppressorBlock.ACTIVE) != next) {
                level.setBlock(worldPosition, st.setValue(SpawnSuppressorBlock.ACTIVE, next), Block.UPDATE_ALL);
            }
        }
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        updateRuntimeState();
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        buf.writeBoolean(suppressionActive);
        buf.writeBoolean(isNetworkActive());
        buf.writeVarInt(SpawnControlMath.suppressorDrainPerTick(config.radius()));
        buf.writeVarLong(blockedCount);
    }

    public SpawnControlFeature.SuppressorStatePayload createStatePayload(int containerId) {
        return new SpawnControlFeature.SuppressorStatePayload(
                containerId,
                worldPosition,
                config,
                suppressionActive,
                isNetworkActive(),
                SpawnControlMath.suppressorDrainPerTick(config.radius()),
                blockedCount);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            SpawnControlRegistry.registerSuppressor(this);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        SpawnControlRegistry.unregisterSuppressor(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        SpawnControlRegistry.unregisterSuppressor(this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.spawn_suppressor");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new SpawnSuppressorMenu(containerId, inv, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
        if (level != null && !level.isClientSide() && !isRemoved()) {
            SpawnControlRegistry.registerSuppressor(this);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Radius", config.radius());
        output.putInt("FilterMode", config.filterMode());
        output.putInt("RedstoneMode", config.redstoneMode());
        output.putBoolean("ShowBounds", config.showBounds());
        output.putLong("BlockedCount", blockedCount);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new SpawnControlMath.SuppressorConfig(
                        input.getIntOr("Radius", SpawnControlMath.DEFAULT_SUPPRESSOR_RADIUS),
                        input.getIntOr("FilterMode", SpawnControlMath.FILTER_HOSTILE),
                        input.getIntOr("RedstoneMode", SpawnControlMath.RS_ALWAYS),
                        input.getBooleanOr("ShowBounds", false));
        blockedCount = Math.max(0L, input.getLongOr("BlockedCount", 0L));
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
