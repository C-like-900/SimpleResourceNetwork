package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Wireless and dimensional links between network nodes. Each transceiver keeps one target; adding another replaces the
 * old link. Wireless range comes from controller development. Dimensional links ignore range and can cross dimensions.
 */
public class WirelessTransceiverBlockEntity extends BlockEntity implements INetworkNode {
    private static final int DEFAULT_WIRELESS_RANGE_BLOCKS = 16;
    private static final int DIMENSIONAL_LINK_ENERGY_DRAIN = 1000;
    private static final int WIRELESS_LINK_BASE_ENERGY_DRAIN = 50;
    private static final int BLOCKS_PER_DISTANCE_ENERGY = 2;
    private static final int STATUS_UNLINKED = 0;
    private static final int STATUS_CONNECTED = 1;
    private static final int STATUS_OUT_OF_RANGE = 3;
    private static final int STATUS_TARGET_UNAVAILABLE = 4;

    public static final int MAX_CONNECTIONS = 1;

    public record TargetLink(ResourceKey<Level> dimension, BlockPos pos) {}

    private ResourceNetwork network;
    private final List<TargetLink> targets = new ArrayList<>(MAX_CONNECTIONS);
    private boolean clientNetworkActive = false;
    private int clientEnergyDrain = 0;
    private int clientConnectionStatus = 0;

    public WirelessTransceiverBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.WIRELESS_TRANSCEIVER.get(), pos, state);
    }

    public WirelessTransceiverBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public boolean isDimensional() {
        return false;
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
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        boolean wasActive = isNetworkActive();
        this.network = network;
        boolean nowActive = isNetworkActive();
        if (wasActive != nowActive && level != null && !level.isClientSide()) {
            setChanged();
            level.sendBlockUpdated(
                    worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    public boolean isNetworkActive() {
        if (level != null && level.isClientSide()) {
            return clientNetworkActive;
        }
        return network != null && network.isActive() && !targets.isEmpty();
    }

    public List<TargetLink> getTargets() {
        return Collections.unmodifiableList(targets);
    }

    public int getConnectionCount() {
        return targets.size();
    }

    public boolean canAddConnection() {
        return targets.size() < MAX_CONNECTIONS;
    }

    public boolean hasTarget(ResourceKey<Level> dimension, BlockPos pos) {
        for (TargetLink target : targets) {
            if (target.dimension().equals(dimension) && target.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public boolean addConnection(ResourceKey<Level> dimension, BlockPos pos) {
        if (hasTarget(dimension, pos)) {
            return true;
        }
        if (!targets.isEmpty()) {
            unlinkAll();
        }
        targets.add(new TargetLink(dimension, pos));
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(
                    worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
        return true;
    }

    public boolean removeConnection(ResourceKey<Level> dimension, BlockPos pos) {
        boolean removed = removeConnectionInternal(dimension, pos);
        if (removed) {
            setChanged();
            if (level != null && !level.isClientSide()) {
                level.sendBlockUpdated(
                        worldPosition,
                        getBlockState(),
                        getBlockState(),
                        net.minecraft.world.level.block.Block.UPDATE_ALL);
                NetworkGraph.findControllerAndRebuild(level, worldPosition);

                // Reciprocal removal on target transceiver
                MinecraftServer server = level.getServer();
                Level targetLevel =
                        dimension.equals(level.dimension())
                                ? level
                                : (server != null ? server.getLevel(dimension) : null);
                if (targetLevel != null && targetLevel.isLoaded(pos)) {
                    BlockEntity targetEntity = targetLevel.getBlockEntity(pos);
                    if (targetEntity instanceof WirelessTransceiverBlockEntity other) {
                        if (other.removeConnectionInternal(level.dimension(), worldPosition)) {
                            other.setChanged();
                            targetLevel.sendBlockUpdated(
                                    other.getBlockPos(),
                                    other.getBlockState(),
                                    other.getBlockState(),
                                    net.minecraft.world.level.block.Block.UPDATE_ALL);
                            NetworkGraph.findControllerAndRebuild(targetLevel, other.getBlockPos());
                        }
                    }
                }
            }
        }
        return removed;
    }

    private boolean removeConnectionInternal(ResourceKey<Level> dimension, BlockPos pos) {
        return targets.removeIf(target -> target.dimension().equals(dimension) && target.pos().equals(pos));
    }

    public void unlinkAll() {
        if (level != null && !level.isClientSide()) {
            MinecraftServer server = level.getServer();
            List<TargetLink> oldTargets = new ArrayList<>(targets);
            targets.clear();
            setChanged();
            level.sendBlockUpdated(
                    worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);

            for (TargetLink target : oldTargets) {
                Level targetLevel =
                        target.dimension().equals(level.dimension())
                                ? level
                                : (server != null ? server.getLevel(target.dimension()) : null);
                if (targetLevel != null && targetLevel.isLoaded(target.pos())) {
                    BlockEntity targetEntity = targetLevel.getBlockEntity(target.pos());
                    if (targetEntity instanceof WirelessTransceiverBlockEntity other) {
                        if (other.removeConnectionInternal(level.dimension(), worldPosition)) {
                            other.setChanged();
                            targetLevel.sendBlockUpdated(
                                    other.getBlockPos(),
                                    other.getBlockState(),
                                    other.getBlockState(),
                                    net.minecraft.world.level.block.Block.UPDATE_ALL);
                            NetworkGraph.findControllerAndRebuild(targetLevel, other.getBlockPos());
                        }
                    }
                }
            }
        } else {
            targets.clear();
        }
    }

    // Backwards-compatible methods
    public void linkTo(ResourceKey<Level> dimension, BlockPos pos) {
        addConnection(dimension, pos);
    }

    public void unlink() {
        unlinkAll();
    }

    @Nullable
    public BlockPos getTargetPos() {
        return targets.isEmpty() ? null : targets.get(0).pos();
    }

    @Nullable
    public ResourceKey<Level> getTargetDim() {
        return targets.isEmpty() ? null : targets.get(0).dimension();
    }

    public List<WirelessTarget> resolveTargets(MinecraftServer server) {
        return resolveTargets(server, getLinkRange());
    }

    public int getLinkRange() {
        return network != null && network.getController() != null
                ? network.getController().getWirelessRange()
                : DEFAULT_WIRELESS_RANGE_BLOCKS;
    }

    public List<WirelessTarget> resolveTargets(MinecraftServer server, int range) {
        if (level == null || targets.isEmpty()) {
            return Collections.emptyList();
        }

        List<WirelessTarget> resolved = new ArrayList<>();
        for (TargetLink target : targets) {
            boolean sameDim = level.dimension().equals(target.dimension());
            if (!sameDim && !isDimensional()) {
                continue; // Tier 1 cannot cross dimensions
            }

            if (!isDimensional() && worldPosition.distSqr(target.pos()) > (double) range * range) {
                continue; // Range is developed independently on the controller.
            }

            Level targetLevel = sameDim ? level : (server != null ? server.getLevel(target.dimension()) : null);
            if (targetLevel == null) {
                continue;
            }

            resolved.add(new WirelessTarget(targetLevel, target.pos(), sameDim));
        }
        return resolved;
    }

    @Nullable
    public WirelessTarget resolveTarget(MinecraftServer server) {
        List<WirelessTarget> list = resolveTargets(server);
        return list.isEmpty() ? null : list.get(0);
    }

    public int getDistance(TargetLink target) {
        if (level != null && !level.dimension().equals(target.dimension())) {
            return -1;
        }
        return (int) Math.round(Math.sqrt(worldPosition.distSqr(target.pos())));
    }

    public int getDistance() {
        return targets.isEmpty() ? -1 : getDistance(targets.get(0));
    }

    public int getDrainForLink(TargetLink target) {
        if (isDimensional()) {
            return DIMENSIONAL_LINK_ENERGY_DRAIN;
        }
        int distanceBlocks = getDistance(target);
        if (distanceBlocks < 0) {
            return 0;
        }
        return WIRELESS_LINK_BASE_ENERGY_DRAIN + (distanceBlocks / BLOCKS_PER_DISTANCE_ENERGY);
    }

    public int getEnergyDrain() {
        if (level != null && level.isClientSide()) {
            if (clientEnergyDrain > 0) {
                return clientEnergyDrain;
            }
            if (!isNetworkActive()) {
                return 0;
            }
            int total = 0;
            for (TargetLink target : targets) {
                total += getDrainForLink(target);
            }
            return total;
        }
        if (!isLinkedAndActive()) {
            return 0;
        }
        int total = 0;
        for (TargetLink target : targets) {
            total += getDrainForLink(target);
        }
        if (network != null && network.getController() instanceof ControllerBlockEntity controller) {
            double discount = controller.getTransceiverDiscount();
            if (discount > 0.0) {
                total = (int) Math.round(total * (1.0 - discount));
            }
        }
        return total;
    }

    public int getConnectionStatus() {
        if (targets.isEmpty()) {
            return STATUS_UNLINKED;
        } // Not linked
        if (level != null && level.isClientSide()) {
            if (clientConnectionStatus > 0) {
                return clientConnectionStatus;
            }
            return isNetworkActive() ? STATUS_CONNECTED : STATUS_UNLINKED;
        }
        if (level == null) {
            return STATUS_UNLINKED;
        }

        MinecraftServer server = level.getServer();
        List<WirelessTarget> resolved = resolveTargets(server);
        if (resolved.isEmpty()) {
            return isDimensional() ? STATUS_TARGET_UNAVAILABLE : STATUS_OUT_OF_RANGE;
        }

        for (WirelessTarget resolvedTarget : resolved) {
            if (resolvedTarget.level().isLoaded(resolvedTarget.pos())
                    && resolvedTarget.level().getBlockEntity(resolvedTarget.pos())
                            instanceof WirelessTransceiverBlockEntity) {
                return STATUS_CONNECTED; // Connected
            }
        }
        return STATUS_TARGET_UNAVAILABLE; // Target unloaded or missing
    }

    public boolean isLinkedAndActive() {
        if (level == null || targets.isEmpty()) {
            return false;
        }
        if (level.isClientSide()) {
            return true;
        }
        MinecraftServer server = level.getServer();
        List<WirelessTarget> resolved = resolveTargets(server);
        for (WirelessTarget resolvedTarget : resolved) {
            if (resolvedTarget.level().isLoaded(resolvedTarget.pos())
                    && resolvedTarget.level().getBlockEntity(resolvedTarget.pos())
                            instanceof WirelessTransceiverBlockEntity) {
                return true;
            }
        }
        return false;
    }

    public Component getDisplayName() {
        return isDimensional()
                ? Component.translatable("block.simple_resource_network.dimensional_transceiver")
                : Component.translatable("block.simple_resource_network.wireless_transceiver");
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("NetworkActive", isNetworkActive());
        output.putInt("EnergyDrain", getEnergyDrain());
        output.putInt("ConnectionStatus", getConnectionStatus());
        output.putInt("TargetCount", targets.size());
        for (int i = 0; i < targets.size(); i++) {
            TargetLink target = targets.get(i);
            output.putString("TDim_" + i, target.dimension().identifier().toString());
            output.putInt("TX_" + i, target.pos().getX());
            output.putInt("TY_" + i, target.pos().getY());
            output.putInt("TZ_" + i, target.pos().getZ());
        }

        // Backwards compatibility fields for 1st target
        if (!targets.isEmpty()) {
            TargetLink first = targets.get(0);
            output.putString("TargetDim", first.dimension().identifier().toString());
            output.putInt("TargetX", first.pos().getX());
            output.putInt("TargetY", first.pos().getY());
            output.putInt("TargetZ", first.pos().getZ());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.clientNetworkActive = input.getBooleanOr("NetworkActive", false);
        this.clientEnergyDrain = input.getIntOr("EnergyDrain", 0);
        this.clientConnectionStatus = input.getIntOr("ConnectionStatus", 0);
        targets.clear();
        int count = input.getIntOr("TargetCount", -1);
        if (count >= 0) {
            for (int i = 0; i < count && i < MAX_CONNECTIONS; i++) {
                String dimStr = input.getStringOr("TDim_" + i, "");
                if (!dimStr.isEmpty()) {
                    Identifier loc = Identifier.tryParse(dimStr);
                    if (loc != null) {
                        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, loc);
                        BlockPos pos =
                                new BlockPos(
                                        input.getIntOr("TX_" + i, 0),
                                        input.getIntOr("TY_" + i, 0),
                                        input.getIntOr("TZ_" + i, 0));
                        targets.add(new TargetLink(key, pos));
                    }
                }
            }
        } else {
            // Legacy single target
            String tDim = input.getStringOr("TargetDim", "");
            if (!tDim.isEmpty()) {
                Identifier loc = Identifier.tryParse(tDim);
                if (loc != null) {
                    ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, loc);
                    BlockPos pos =
                            new BlockPos(
                                    input.getIntOr("TargetX", 0),
                                    input.getIntOr("TargetY", 0),
                                    input.getIntOr("TargetZ", 0));
                    targets.add(new TargetLink(key, pos));
                }
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
