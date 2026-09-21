package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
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
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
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
 * Block Entity for Wireless &amp; Dimensional Network Transceivers.
 * Supports up to MAX_CONNECTIONS (4) simultaneous links per transceiver.
 * Tier 1 (Wireless): Range &lt;= 16 blocks in same dimension.
 * Tier 2 (Dimensional): Infinite range and cross-dimensional.
 */
public class WirelessTransceiverBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {

    public static final int MAX_CONNECTIONS = 1;

    public record TargetLink(ResourceKey<Level> dimension, BlockPos pos) {}

    private ResourceNetwork network;
    private final List<TargetLink> targets = new ArrayList<>(MAX_CONNECTIONS);
    private boolean clientNetworkActive = false;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> getConnectionCount();
                case 1 -> MAX_CONNECTIONS;
                case 2 -> getEnergyDrain();
                case 3 -> getConnectionStatus();
                case 4 -> isDimensional() ? 1 : 0;
                case 5 -> !targets.isEmpty() ? targets.get(0).pos().getX() : 0;
                case 6 -> !targets.isEmpty() ? targets.get(0).pos().getY() : 0;
                case 7 -> !targets.isEmpty() ? targets.get(0).pos().getZ() : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 8;
        }
    };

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
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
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

    public boolean hasTarget(ResourceKey<Level> dim, BlockPos pos) {
        for (TargetLink t : targets) {
            if (t.dimension().equals(dim) && t.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public boolean addConnection(ResourceKey<Level> dim, BlockPos pos) {
        if (hasTarget(dim, pos)) {
            return true;
        }
        if (!targets.isEmpty()) {
            unlinkAll();
        }
        targets.add(new TargetLink(dim, pos));
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
        return true;
    }

    public boolean removeConnection(ResourceKey<Level> dim, BlockPos pos) {
        boolean removed = removeConnectionInternal(dim, pos);
        if (removed) {
            setChanged();
            if (level != null && !level.isClientSide()) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
                NetworkGraph.findControllerAndRebuild(level, worldPosition);

                // Reciprocal removal on target transceiver
                MinecraftServer server = level.getServer();
                Level targetLevel = dim.equals(level.dimension())
                        ? level
                        : (server != null ? server.getLevel(dim) : null);
                if (targetLevel != null && targetLevel.isLoaded(pos)) {
                    BlockEntity be = targetLevel.getBlockEntity(pos);
                    if (be instanceof WirelessTransceiverBlockEntity other) {
                        if (other.removeConnectionInternal(level.dimension(), worldPosition)) {
                            other.setChanged();
                            targetLevel.sendBlockUpdated(other.getBlockPos(), other.getBlockState(), other.getBlockState(), 3);
                            NetworkGraph.findControllerAndRebuild(targetLevel, other.getBlockPos());
                        }
                    }
                }
            }
        }
        return removed;
    }

    private boolean removeConnectionInternal(ResourceKey<Level> dim, BlockPos pos) {
        return targets.removeIf(t -> t.dimension().equals(dim) && t.pos().equals(pos));
    }

    public void unlinkAll() {
        if (level != null && !level.isClientSide()) {
            MinecraftServer server = level.getServer();
            List<TargetLink> oldTargets = new ArrayList<>(targets);
            targets.clear();
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);

            for (TargetLink target : oldTargets) {
                Level targetLevel = target.dimension().equals(level.dimension())
                        ? level
                        : (server != null ? server.getLevel(target.dimension()) : null);
                if (targetLevel != null && targetLevel.isLoaded(target.pos())) {
                    BlockEntity be = targetLevel.getBlockEntity(target.pos());
                    if (be instanceof WirelessTransceiverBlockEntity other) {
                        if (other.removeConnectionInternal(level.dimension(), worldPosition)) {
                            other.setChanged();
                            targetLevel.sendBlockUpdated(other.getBlockPos(), other.getBlockState(), other.getBlockState(), 3);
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
    public void linkTo(ResourceKey<Level> dim, BlockPos pos) {
        addConnection(dim, pos);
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
        if (level == null || targets.isEmpty()) return Collections.emptyList();

        List<WirelessTarget> resolved = new ArrayList<>();
        for (TargetLink target : targets) {
            boolean sameDim = level.dimension().equals(target.dimension());
            if (!sameDim && !isDimensional()) {
                continue; // Tier 1 cannot cross dimensions
            }

            if (!isDimensional() && worldPosition.distSqr(target.pos()) > 16.0 * 16.0) {
                continue; // Tier 1 cannot exceed 16 blocks
            }

            Level targetLevel = sameDim ? level : (server != null ? server.getLevel(target.dimension()) : null);
            if (targetLevel == null) continue;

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
            return 1000;
        }
        int dist = getDistance(target);
        if (dist < 0) return 0;
        return 50 + (dist / 2);
    }

    public int getEnergyDrain() {
        if (!isLinkedAndActive()) return 0;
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
        if (targets.isEmpty()) return 0; // Not linked
        if (level == null) return 0;

        MinecraftServer server = level.getServer();
        List<WirelessTarget> resolved = resolveTargets(server);
        if (resolved.isEmpty()) {
            return isDimensional() ? 4 : 3;
        }

        for (WirelessTarget rt : resolved) {
            if (rt.level().isLoaded(rt.pos()) && rt.level().getBlockEntity(rt.pos()) instanceof WirelessTransceiverBlockEntity) {
                return 1; // Connected
            }
        }
        return 4; // Target unloaded or missing
    }

    public boolean isLinkedAndActive() {
        if (level == null || targets.isEmpty()) return false;
        if (level.isClientSide()) {
            return true;
        }
        MinecraftServer server = level.getServer();
        List<WirelessTarget> resolved = resolveTargets(server);
        for (WirelessTarget rt : resolved) {
            if (rt.level().isLoaded(rt.pos()) && rt.level().getBlockEntity(rt.pos()) instanceof WirelessTransceiverBlockEntity) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Component getDisplayName() {
        return isDimensional()
                ? Component.translatable("block.simple_resource_network.dimensional_transceiver")
                : Component.translatable("block.simple_resource_network.wireless_transceiver");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WirelessTransceiverMenu(containerId, playerInventory, this, dataAccess);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("NetworkActive", isNetworkActive());
        output.putInt("TargetCount", targets.size());
        for (int i = 0; i < targets.size(); i++) {
            TargetLink t = targets.get(i);
            output.putString("TDim_" + i, t.dimension().identifier().toString());
            output.putInt("TX_" + i, t.pos().getX());
            output.putInt("TY_" + i, t.pos().getY());
            output.putInt("TZ_" + i, t.pos().getZ());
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
        targets.clear();
        int count = input.getIntOr("TargetCount", -1);
        if (count >= 0) {
            for (int i = 0; i < count && i < MAX_CONNECTIONS; i++) {
                String dimStr = input.getStringOr("TDim_" + i, "");
                if (!dimStr.isEmpty()) {
                    Identifier loc = Identifier.tryParse(dimStr);
                    if (loc != null) {
                        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, loc);
                        BlockPos pos = new BlockPos(
                                input.getIntOr("TX_" + i, 0),
                                input.getIntOr("TY_" + i, 0),
                                input.getIntOr("TZ_" + i, 0)
                        );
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
                    BlockPos pos = new BlockPos(
                            input.getIntOr("TargetX", 0),
                            input.getIntOr("TargetY", 0),
                            input.getIntOr("TargetZ", 0)
                    );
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
