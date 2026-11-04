package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannelSource;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.NetworkDevelopment;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayMenu;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayProgression;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Wireless and dimensional links between network nodes. Per-block development allows one, two, four or eight links.
 * Wireless range comes from controller development. Dimensional links ignore range and can cross dimensions.
 */
public class WirelessTransceiverBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int DEFAULT_WIRELESS_RANGE_BLOCKS = 16;
    private static final int DIMENSIONAL_LINK_ENERGY_DRAIN = 1000;
    private static final int WIRELESS_LINK_BASE_ENERGY_DRAIN = 50;
    private static final int BLOCKS_PER_DISTANCE_ENERGY = 2;
    private static final int STATUS_UNLINKED = 0;
    private static final int STATUS_CONNECTED = 1;
    private static final int STATUS_OUT_OF_RANGE = 3;
    private static final int STATUS_TARGET_UNAVAILABLE = 4;

    public static final int MAX_CONNECTIONS = RelayProgression.MAX_CONNECTIONS;

    public record TargetLink(ResourceKey<Level> dimension, BlockPos pos) {}

    private ResourceNetwork network;
    private int upgradeLevel;
    private int clientLinkCapacity = 1;
    private RelayChannel boundChannel = RelayChannel.NETWORK;

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        unlinkAll();
        super.preRemoveSideEffects(pos, state);
    }

    public int getUpgradeLevel() {
        return upgradeLevel;
    }

    public int getLinkCapacity() {
        if (level != null && level.isClientSide()) {
            return clientLinkCapacity;
        }
        ResourceNetwork developmentNetwork = getDevelopmentNetwork();
        ControllerBlockEntity controller = NetworkDevelopment.controller(developmentNetwork);
        return controller == null
                ? RelayProgression.capacity(upgradeLevel)
                : NetworkDevelopment.effect(developmentNetwork, DevelopmentAttribute.RELAY_CONNECTIONS);
    }

    /** Data relays inherit progression through their source or a loaded reciprocal peer, never a forced chunk. */
    public ResourceNetwork getDevelopmentNetwork() {
        Set<TargetLink> visited = new HashSet<>();
        var queue = new ArrayDeque<WirelessTransceiverBlockEntity>();
        queue.add(this);
        while (!queue.isEmpty() && visited.size() < 512) {
            var current = queue.removeFirst();
            if (current.level == null
                    || current.isRemoved()
                    || !visited.add(new TargetLink(current.level.dimension(), current.worldPosition))) {
                continue;
            }
            if (NetworkDevelopment.controller(current.network) != null) {
                return current.network;
            }
            boolean networkChannel = current.getRelayChannel() == RelayChannel.NETWORK;
            for (Direction direction : Direction.values()) {
                BlockPos sourcePos = current.worldPosition.relative(direction);
                if (!current.level.isLoaded(sourcePos)) {
                    continue;
                }
                BlockEntity source = current.level.getBlockEntity(sourcePos);
                boolean front =
                        source instanceof PatternStorageBlockEntity
                                && source.getBlockState().getValue(PatternStorageBlock.FACING)
                                        == direction.getOpposite();
                front |=
                        source instanceof RelayChannelSource provider
                                && provider.relayOutputDirection() == direction.getOpposite();
                // Freshly loaded network relays can resolve an adjacent controller before the graph's next tick.
                // Data-channel relays still inherit exclusively through their designated front output.
                if (source instanceof INetworkNode node
                        && (front || (networkChannel && node.canConnectOnSide(direction.getOpposite())))
                        && NetworkDevelopment.controller(node.getNetwork()) != null) {
                    return node.getNetwork();
                }
            }
            for (TargetLink link : current.targets) {
                var peer = current.loadedPeer(link);
                if (peer != null && peer.hasTarget(current.level.dimension(), current.worldPosition)) {
                    queue.add(peer);
                }
            }
        }
        return null;
    }

    private void migrateLegacyProgression() {
        if (upgradeLevel == 0
                || level == null
                || level.isClientSide()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return;
        }
        var controller = NetworkDevelopment.controller(getDevelopmentNetwork());
        if (controller != null) {
            controller.migrateLegacyRelayDevelopment(upgradeLevel);
            if (controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) >= upgradeLevel) {
                // Consume the legacy entitlement once: moving this block must not upgrade a second controller.
                upgradeLevel = 0;
                setChanged();
            }
        }
    }

    public void setUpgradeLevel(int level) {
        upgradeLevel = RelayProgression.clampLevel(level);
        setChanged();
    }

    /** A direct front output assigns the role; side/back adjacency never does. */
    public RelayChannel getLocalRelayChannel() {
        if (level == null) {
            return RelayChannel.NETWORK;
        }
        for (Direction direction : Direction.values()) {
            BlockPos sourcePos = worldPosition.relative(direction);
            if (!level.isLoaded(sourcePos)) {
                continue;
            }
            BlockEntity source = level.getBlockEntity(sourcePos);
            if (source instanceof PatternStorageBlockEntity
                    && source.getBlockState().getValue(PatternStorageBlock.FACING) == direction.getOpposite()) {
                return RelayChannel.CRAFTING;
            }
            if (source instanceof RelayChannelSource channelSource
                    && channelSource.relayOutputDirection() == direction.getOpposite()) {
                return channelSource.relayChannel();
            }
        }
        return RelayChannel.NETWORK;
    }

    /** Reads raw loaded peers without recursively querying their effective channels. */
    public RelayChannel getRelayChannel() {
        if (level == null) {
            return boundChannel;
        }
        RelayChannel direct = getLocalRelayChannel();
        if (direct != RelayChannel.NETWORK) {
            return direct;
        }
        Set<TargetLink> visited = new HashSet<>();
        var queue = new ArrayDeque<WirelessTransceiverBlockEntity>();
        queue.add(this);
        while (!queue.isEmpty() && visited.size() < 4096) {
            var current = queue.removeFirst();
            if (current.level == null
                    || !visited.add(new TargetLink(current.level.dimension(), current.worldPosition))) {
                continue;
            }
            RelayChannel local = current.getLocalRelayChannel();
            if (local != RelayChannel.NETWORK) {
                return local;
            }
            for (TargetLink link : current.targets) {
                var peer = current.loadedPeer(link);
                if (peer != null && peer.hasTarget(current.level.dimension(), current.worldPosition)) {
                    queue.add(peer);
                }
            }
        }
        return boundChannel;
    }

    @Nullable
    private WirelessTransceiverBlockEntity loadedPeer(TargetLink link) {
        if (level == null) {
            return null;
        }
        MinecraftServer server = level.getServer();
        Level peerLevel =
                link.dimension().equals(level.dimension())
                        ? level
                        : server == null ? null : server.getLevel(link.dimension());
        return peerLevel != null
                        && peerLevel.isLoaded(link.pos())
                        && peerLevel.getBlockEntity(link.pos()) instanceof WirelessTransceiverBlockEntity peer
                ? peer
                : null;
    }

    /** A fresh unbound receiver inherits the data channel of its first peer. */
    public static boolean channelsCompatible(
            WirelessTransceiverBlockEntity first, WirelessTransceiverBlockEntity second) {
        RelayChannel a = first.getRelayChannel(), b = second.getRelayChannel();
        return a == b
                || (a == RelayChannel.NETWORK
                        && first.targets.isEmpty()
                        && first.network == null
                        && first.getLocalRelayChannel() == RelayChannel.NETWORK)
                || (b == RelayChannel.NETWORK
                        && second.targets.isEmpty()
                        && second.network == null
                        && second.getLocalRelayChannel() == RelayChannel.NETWORK);
    }

    /** Both capacities and roles are checked before either endpoint changes. Server thread only. */
    public static boolean linkBidirectional(
            WirelessTransceiverBlockEntity first, WirelessTransceiverBlockEntity second) {
        if (first == second
                || first.level == null
                || second.level == null
                || first.level.isClientSide()
                || second.level.isClientSide()
                || !first.level.getServer().isSameThread()
                || first.isRemoved()
                || second.isRemoved()
                || !first.canAddConnection()
                || !second.canAddConnection()
                || !channelsCompatible(first, second)) {
            return false;
        }
        boolean sameDimension = first.level.dimension().equals(second.level.dimension());
        boolean dimensional = first.isDimensional() && second.isDimensional();
        int range = Math.max(first.getLinkRange(), second.getLinkRange());
        if ((!sameDimension && !dimensional)
                || (!dimensional && first.worldPosition.distSqr(second.worldPosition) > (double) range * range)) {
            return false;
        }
        RelayChannel a = first.getRelayChannel(), b = second.getRelayChannel();
        RelayChannel channel = a != RelayChannel.NETWORK ? a : b;
        TargetLink toSecond = new TargetLink(second.level.dimension(), second.worldPosition.immutable());
        TargetLink toFirst = new TargetLink(first.level.dimension(), first.worldPosition.immutable());
        if (first.targets.contains(toSecond) || second.targets.contains(toFirst)) {
            return false;
        }
        first.targets.add(toSecond);
        second.targets.add(toFirst);
        first.boundChannel = channel;
        second.boundChannel = channel;
        first.linksChanged();
        second.linksChanged();
        return true;
    }

    /** Loaded broken ends release capacity; unloaded dimensions/chunks remain recorded without loading them. */
    public void reconcileLinks() {
        migrateLegacyProgression();
        if (level == null || level.isClientSide()) {
            return;
        }
        boolean changed =
                targets.removeIf(
                        target -> {
                            MinecraftServer server = level.getServer();
                            Level targetLevel =
                                    target.dimension().equals(level.dimension())
                                            ? level
                                            : server == null ? null : server.getLevel(target.dimension());
                            if (targetLevel == null || !targetLevel.isLoaded(target.pos())) {
                                return false;
                            }
                            var entity = targetLevel.getBlockEntity(target.pos());
                            return !(entity instanceof WirelessTransceiverBlockEntity peer)
                                    || !peer.hasTarget(level.dimension(), worldPosition);
                        });
        RelayChannel channel = getRelayChannel();
        boolean active = isNetworkActive();
        int status = getConnectionStatus();
        int energy = getEnergyDrain();
        int range = getLinkRange();
        boolean statusChanged =
                active != clientNetworkActive
                        || status != clientConnectionStatus
                        || energy != clientEnergyDrain
                        || range != clientLinkRange;
        clientNetworkActive = active;
        clientConnectionStatus = status;
        clientEnergyDrain = energy;
        clientLinkRange = range;
        var channelProperty = io.github.c_like_900.simpleresourcenetwork.block.WirelessTransceiverBlock.CHANNEL;
        int capacity = getLinkCapacity();
        statusChanged |= capacity != clientLinkCapacity;
        clientLinkCapacity = capacity;
        boolean modelChanged =
                getBlockState().hasProperty(channelProperty) && getBlockState().getValue(channelProperty) != channel;
        if (changed || channel != boundChannel || statusChanged || modelChanged) {
            boundChannel = targets.isEmpty() ? getLocalRelayChannel() : channel;
            linksChanged();
        }
    }

    public void notifyUpgradeChanged() {
        linksChanged();
    }

    private void linksChanged() {
        setChanged();
        if (level != null
                && !level.isClientSide()
                && !isRemoved()
                && level.getBlockEntity(worldPosition) == this
                && level.getBlockState(worldPosition).is(getBlockState().getBlock())) {
            var property = io.github.c_like_900.simpleresourcenetwork.block.WirelessTransceiverBlock.CHANNEL;
            if (getBlockState().hasProperty(property) && getBlockState().getValue(property) != getRelayChannel()) {
                level.setBlock(
                        worldPosition,
                        getBlockState().setValue(property, getRelayChannel()),
                        net.minecraft.world.level.block.Block.UPDATE_ALL);
            }
            level.sendBlockUpdated(
                    worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public boolean canConnectOnSide(Direction side) {
        return getRelayChannel() == RelayChannel.NETWORK;
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RelayMenu(id, inventory, this);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(RelayFeature.LEVEL.get(), upgradeLevel);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        setUpgradeLevel(components.getOrDefault(RelayFeature.LEVEL.get(), 0));
    }

    private final List<TargetLink> targets = new ArrayList<>(MAX_CONNECTIONS);
    private boolean clientNetworkActive = false;
    private int clientEnergyDrain = 0;
    private int clientConnectionStatus = 0;
    private int clientLinkRange = DEFAULT_WIRELESS_RANGE_BLOCKS;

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
        migrateLegacyProgression();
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
        return getRelayChannel() == RelayChannel.NETWORK
                ? network != null && network.isActive() && !targets.isEmpty()
                : isLinkedAndActive();
    }

    public List<TargetLink> getTargets() {
        return Collections.unmodifiableList(targets);
    }

    public int getConnectionCount() {
        return targets.size();
    }

    public boolean canAddConnection() {
        return targets.size() < getLinkCapacity();
    }

    public boolean hasTarget(ResourceKey<Level> dimension, BlockPos pos) {
        for (TargetLink target : targets) {
            if (target.dimension().equals(dimension) && target.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    /** Low-level compatibility entry point: never replaces another connection. */
    public boolean addConnection(ResourceKey<Level> dimension, BlockPos pos) {
        if (hasTarget(dimension, pos)) {
            return true;
        }
        if (!canAddConnection()) {
            return false;
        }
        targets.add(new TargetLink(dimension, pos.immutable()));
        linksChanged();
        return true;
    }

    public boolean removeConnection(ResourceKey<Level> dimension, BlockPos pos) {
        TargetLink link = new TargetLink(dimension, pos);
        var peer = loadedPeer(link);
        if (!removeConnectionInternal(dimension, pos)) {
            return false;
        }
        if (peer != null
                && level != null
                && !level.isClientSide()
                && peer.removeConnectionInternal(level.dimension(), worldPosition)) {
            peer.linksChanged();
        }
        linksChanged();
        return true;
    }

    private boolean removeConnectionInternal(ResourceKey<Level> dimension, BlockPos pos) {
        boolean removed = targets.removeIf(target -> target.dimension().equals(dimension) && target.pos().equals(pos));
        if (removed && targets.isEmpty()) {
            boundChannel = getLocalRelayChannel();
        }
        return removed;
    }

    public void unlinkAll() {
        List<TargetLink> oldTargets = new ArrayList<>(targets);
        targets.clear();
        boundChannel = getLocalRelayChannel();
        if (level != null && !level.isClientSide()) {
            for (TargetLink target : oldTargets) {
                var peer = loadedPeer(target);
                if (peer != null && peer.removeConnectionInternal(level.dimension(), worldPosition)) {
                    peer.linksChanged();
                }
            }
        }
        linksChanged();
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
        if (level != null && level.isClientSide()) {
            return clientLinkRange;
        }
        return network != null && network.getController() != null
                ? network.getController().getWirelessRange()
                : DEFAULT_WIRELESS_RANGE_BLOCKS;
    }

    public List<WirelessTarget> resolveTargets(MinecraftServer server, int range) {
        if (level == null || targets.isEmpty()) {
            return Collections.emptyList();
        }
        List<WirelessTarget> resolved = new ArrayList<>();
        RelayChannel channel = getRelayChannel();
        for (TargetLink target : targets) {
            var peer = loadedPeer(target);
            if (peer == null
                    || !peer.hasTarget(level.dimension(), worldPosition)
                    || peer.getRelayChannel() != channel) {
                continue;
            }
            boolean sameDim = level.dimension().equals(target.dimension());
            boolean dimensional = isDimensional() && peer.isDimensional();
            int effectiveRange = Math.max(range, peer.getLinkRange());
            if ((!sameDim && !dimensional)
                    || (!dimensional
                            && worldPosition.distSqr(target.pos()) > (double) effectiveRange * effectiveRange)) {
                continue;
            }
            resolved.add(new WirelessTarget(peer.level, target.pos(), sameDim));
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
        for (WirelessTarget target : resolveTargets(level.getServer())) {
            total += getDrainForLink(new TargetLink(target.level().dimension(), target.pos()));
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
            for (TargetLink link : targets) {
                var peer = loadedPeer(link);
                if (peer != null
                        && peer.hasTarget(level.dimension(), worldPosition)
                        && peer.getRelayChannel() == getRelayChannel()) {
                    int range = Math.max(getLinkRange(), peer.getLinkRange());
                    if (!(isDimensional() && peer.isDimensional())
                            && level.dimension().equals(link.dimension())
                            && worldPosition.distSqr(link.pos()) > (double) range * range) {
                        return STATUS_OUT_OF_RANGE;
                    }
                }
            }
            return STATUS_TARGET_UNAVAILABLE;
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
        output.putInt("ResolvedLinkCapacity", getLinkCapacity());
        output.putInt("LinkRange", getLinkRange());
        output.putInt("RelayLevel", upgradeLevel);
        output.putInt("RelayChannel", getRelayChannel().ordinal());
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
        clientLinkCapacity = Math.clamp(input.getIntOr("ResolvedLinkCapacity", 1), 1, 8);
        clientLinkRange = Math.max(1, input.getIntOr("LinkRange", DEFAULT_WIRELESS_RANGE_BLOCKS));
        upgradeLevel = RelayProgression.clampLevel(input.getIntOr("RelayLevel", 0));
        boundChannel = RelayChannel.fromId(input.getIntOr("RelayChannel", 0));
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
                        if (!hasTarget(key, pos)) {
                            targets.add(new TargetLink(key, pos));
                        }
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
        upgradeLevel = Math.max(upgradeLevel, RelayProgression.levelForConnections(targets.size()));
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
