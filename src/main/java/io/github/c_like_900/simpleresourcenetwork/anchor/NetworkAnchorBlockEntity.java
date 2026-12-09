package io.github.c_like_900.simpleresourcenetwork.anchor;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tile entity for the Network Anchor. Keeps all chunks of its connected resource network force-loaded while powered,
 * enforces one active primary anchor per network, and synchronizes GUI telemetry and chunk-border overlays.
 */
public class NetworkAnchorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int MENU_SYNC_INTERVAL_TICKS = 10;
    private static final int OVERLAY_REFRESH_INTERVAL_TICKS = 40;
    private static final int CONFLICT_RECHECK_INTERVAL_TICKS = 20;

    private static final Comparator<AnchorChunkLoader.ForcedChunkRef> CHUNK_REF_ORDER =
            Comparator.comparing((AnchorChunkLoader.ForcedChunkRef ref) -> ref.dimension().identifier().toString())
                    .thenComparingInt(AnchorChunkLoader.ForcedChunkRef::chunkX)
                    .thenComparingInt(AnchorChunkLoader.ForcedChunkRef::chunkZ);

    private @Nullable ResourceNetwork network;
    private UUID anchorId = UUID.randomUUID();
    private boolean overlayEnabled;
    private boolean conflictDetected;
    private final Set<AnchorChunkLoader.ForcedChunkRef> forcedChunks = new LinkedHashSet<>();
    private final Set<ResourceKey<Level>> overlayBroadcastDimensions = new HashSet<>();
    private AnchorStatus lastStatus = AnchorStatus.NO_NETWORK;
    private int tickCount;
    private boolean overlayDirty;

    public NetworkAnchorBlockEntity(BlockPos pos, BlockState state) {
        super(AnchorFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public UUID getAnchorId() {
        return anchorId;
    }

    public boolean isOverlayEnabled() {
        return overlayEnabled;
    }

    public void setOverlayEnabled(boolean enabled) {
        if (this.overlayEnabled == enabled) {
            return;
        }
        this.overlayEnabled = enabled;
        this.overlayDirty = true;
        setChanged();
        if (level != null && !level.isClientSide()) {
            syncOverlayToPlayers(true);
            syncOpenMenus();
        }
    }

    public void toggleOverlay() {
        setOverlayEnabled(!overlayEnabled);
    }

    public Set<AnchorChunkLoader.ForcedChunkRef> getForcedChunks() {
        return Set.copyOf(forcedChunks);
    }

    public boolean isPrimaryAnchor() {
        return network != null && network.getPrimaryAnchor() == this;
    }

    /** Called by {@link NetworkGraph} when multiple controllers conflict on this anchor's graph. */
    public void onConflictDetected() {
        conflictDetected = true;
        onNetworkDeactivated();
    }

    /**
     * Releases all forced chunks immediately when the network loses power, conflicts, or loses its controller during
     * normal server operation. Skipped during server shutdown so persisted tickets survive restarts.
     */
    public void onNetworkDeactivated() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        MinecraftServer server = serverLevel.getServer();
        if (server != null && !server.isRunning()) {
            return;
        }
        releaseAllTickets();
        updateLitState(false);
        broadcastOverlayClear();
        syncOpenMenus();
    }

    public AnchorStatus computeStatus() {
        if (network == null) {
            return conflictDetected ? AnchorStatus.CONFLICT : AnchorStatus.NO_NETWORK;
        }
        ControllerBlockEntity controller = network.getController();
        if (controller != null && controller.hasConflict()) {
            return AnchorStatus.CONFLICT;
        }
        if (!network.isActive()) {
            return AnchorStatus.NO_POWER;
        }
        if (!isPrimaryAnchor()) {
            return AnchorStatus.DUPLICATE;
        }
        return AnchorStatus.ACTIVE;
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        tickCount++;
        AnchorChunkLoader.registerLiveAnchor(anchorId, serverLevel.dimension(), worldPosition);

        if (network == null && conflictDetected && tickCount % CONFLICT_RECHECK_INTERVAL_TICKS == 0) {
            ControllerBlockEntity found = NetworkGraph.findController(serverLevel, worldPosition);
            if (found == null || !found.hasConflict()) {
                conflictDetected = false;
            }
        }

        AnchorStatus status = computeStatus();
        boolean statusChanged = status != lastStatus;
        lastStatus = status;

        boolean chunksChanged = false;
        if (status == AnchorStatus.ACTIVE) {
            Set<AnchorChunkLoader.ForcedChunkRef> desired = collectDesiredChunks(serverLevel);
            chunksChanged = reconcileTickets(serverLevel, desired);
            updateLitState(true);
        } else {
            if (!forcedChunks.isEmpty()) {
                releaseAllTickets();
                chunksChanged = true;
            }
            updateLitState(false);
        }

        if (statusChanged || chunksChanged || overlayDirty) {
            syncOverlayToPlayers(true);
            overlayDirty = false;
        } else if (overlayEnabled && status == AnchorStatus.ACTIVE && tickCount % OVERLAY_REFRESH_INTERVAL_TICKS == 0) {
            syncOverlayToPlayers(false);
        }

        if (statusChanged || chunksChanged || tickCount % MENU_SYNC_INTERVAL_TICKS == 0) {
            syncOpenMenus();
        }
    }

    private Set<AnchorChunkLoader.ForcedChunkRef> collectDesiredChunks(ServerLevel anchorLevel) {
        int maxChunks = AnchorConfig.maxChunksPerAnchor();
        Set<AnchorChunkLoader.ForcedChunkRef> desired = new LinkedHashSet<>();

        // Always prioritize the anchor's own chunk first so restart validation always finds this block entity loaded.
        ChunkPos anchorChunk = ChunkPos.containing(worldPosition);
        desired.add(new AnchorChunkLoader.ForcedChunkRef(anchorLevel.dimension(), anchorChunk.x(), anchorChunk.z()));

        if (network != null && desired.size() < maxChunks && network.getLevel() != null) {
            ChunkPos controllerChunk = ChunkPos.containing(network.getControllerPos());
            desired.add(
                    new AnchorChunkLoader.ForcedChunkRef(
                            network.getLevel().dimension(), controllerChunk.x(), controllerChunk.z()));
        }

        if (network != null && desired.size() < maxChunks) {
            List<AnchorChunkLoader.ForcedChunkRef> candidates = new ArrayList<>();
            for (Map.Entry<ResourceKey<Level>, Set<ChunkPos>> entry : network.getNetworkChunks().entrySet()) {
                ResourceKey<Level> dimension = entry.getKey();
                for (ChunkPos chunk : entry.getValue()) {
                    candidates.add(new AnchorChunkLoader.ForcedChunkRef(dimension, chunk.x(), chunk.z()));
                }
            }
            candidates.sort(CHUNK_REF_ORDER);
            for (AnchorChunkLoader.ForcedChunkRef candidate : candidates) {
                if (desired.size() >= maxChunks) {
                    break;
                }
                desired.add(candidate);
            }
        }
        return desired;
    }

    private boolean reconcileTickets(ServerLevel anchorLevel, Set<AnchorChunkLoader.ForcedChunkRef> desired) {
        MinecraftServer server = anchorLevel.getServer();
        if (server == null) {
            return false;
        }
        List<AnchorChunkLoader.ForcedChunkRef> toAdd = new ArrayList<>();
        for (AnchorChunkLoader.ForcedChunkRef ref : desired) {
            if (!forcedChunks.contains(ref)) {
                toAdd.add(ref);
            }
        }
        List<AnchorChunkLoader.ForcedChunkRef> toRemove = new ArrayList<>();
        for (AnchorChunkLoader.ForcedChunkRef ref : forcedChunks) {
            if (!desired.contains(ref)) {
                toRemove.add(ref);
            }
        }
        if (toAdd.isEmpty() && toRemove.isEmpty()) {
            return false;
        }

        for (AnchorChunkLoader.ForcedChunkRef ref : toAdd) {
            ServerLevel targetLevel = server.getLevel(ref.dimension());
            if (targetLevel != null) {
                AnchorChunkLoader.forceChunk(
                        anchorLevel, worldPosition, anchorId, targetLevel, ref.chunkX(), ref.chunkZ(), true);
                forcedChunks.add(ref);
            }
        }
        for (AnchorChunkLoader.ForcedChunkRef ref : toRemove) {
            ServerLevel targetLevel = server.getLevel(ref.dimension());
            if (targetLevel != null) {
                AnchorChunkLoader.forceChunk(
                        anchorLevel, worldPosition, anchorId, targetLevel, ref.chunkX(), ref.chunkZ(), false);
            }
            forcedChunks.remove(ref);
        }
        setChanged();
        return true;
    }

    public void releaseAllTickets() {
        if (forcedChunks.isEmpty()) {
            return;
        }
        List<AnchorChunkLoader.ForcedChunkRef> snapshot = List.copyOf(forcedChunks);
        forcedChunks.clear();
        if (level instanceof ServerLevel anchorLevel) {
            MinecraftServer server = anchorLevel.getServer();
            if (server != null) {
                for (AnchorChunkLoader.ForcedChunkRef ref : snapshot) {
                    ServerLevel targetLevel = server.getLevel(ref.dimension());
                    if (targetLevel != null) {
                        AnchorChunkLoader.forceChunk(
                                anchorLevel, worldPosition, anchorId, targetLevel, ref.chunkX(), ref.chunkZ(), false);
                    }
                }
            }
        }
        setChanged();
    }

    private void updateLitState(boolean lit) {
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(NetworkAnchorBlock.LIT) && state.getValue(NetworkAnchorBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(NetworkAnchorBlock.LIT, lit), Block.UPDATE_ALL);
            setChanged();
        }
    }

    private void syncOverlayToPlayers(boolean sendClearWhenInactive) {
        if (!(level instanceof ServerLevel anchorLevel)) {
            return;
        }
        MinecraftServer server = anchorLevel.getServer();
        if (server == null) {
            return;
        }
        AnchorStatus status = computeStatus();
        if (!overlayEnabled || status != AnchorStatus.ACTIVE || forcedChunks.isEmpty()) {
            if (sendClearWhenInactive || !overlayBroadcastDimensions.isEmpty()) {
                broadcastOverlayClear();
            }
            return;
        }

        Identifier anchorDimensionId = anchorLevel.dimension().identifier();
        Map<ResourceKey<Level>, List<Long>> byDimension = new LinkedHashMap<>();
        for (AnchorChunkLoader.ForcedChunkRef ref : forcedChunks) {
            byDimension.computeIfAbsent(ref.dimension(), ignored -> new ArrayList<>()).add(ref.pack());
        }

        for (Map.Entry<ResourceKey<Level>, List<Long>> entry : byDimension.entrySet()) {
            ServerLevel targetLevel = server.getLevel(entry.getKey());
            if (targetLevel != null) {
                PacketDistributor.sendToPlayersInDimension(
                        targetLevel,
                        new AnchorOverlaySyncPayload(anchorDimensionId, worldPosition, true, entry.getValue()));
            }
        }

        Set<ResourceKey<Level>> staleDimensions = new HashSet<>(overlayBroadcastDimensions);
        staleDimensions.removeAll(byDimension.keySet());
        for (ResourceKey<Level> stale : staleDimensions) {
            ServerLevel targetLevel = server.getLevel(stale);
            if (targetLevel != null) {
                PacketDistributor.sendToPlayersInDimension(
                        targetLevel, new AnchorOverlaySyncPayload(anchorDimensionId, worldPosition, false, List.of()));
            }
        }
        overlayBroadcastDimensions.clear();
        overlayBroadcastDimensions.addAll(byDimension.keySet());
    }

    private void broadcastOverlayClear() {
        if (!(level instanceof ServerLevel anchorLevel)) {
            return;
        }
        MinecraftServer server = anchorLevel.getServer();
        if (server != null && server.getPlayerList() != null) {
            PacketDistributor.sendToAllPlayers(
                    new AnchorOverlaySyncPayload(
                            anchorLevel.dimension().identifier(), worldPosition, false, List.of()));
        }
        overlayBroadcastDimensions.clear();
    }

    public AnchorStatePayload createStatePayload(int containerId) {
        AnchorStatus status = computeStatus();
        int loadedTotal = status == AnchorStatus.ACTIVE ? forcedChunks.size() : 0;
        int loadedInDim = 0;
        if (status == AnchorStatus.ACTIVE && level != null) {
            ResourceKey<Level> ownDim = level.dimension();
            for (AnchorChunkLoader.ForcedChunkRef ref : forcedChunks) {
                if (ref.dimension().equals(ownDim)) {
                    loadedInDim++;
                }
            }
        }
        int loadedOtherDims = Math.max(0, loadedTotal - loadedInDim);
        int networkChunksTotal = network != null ? network.getNetworkChunkCount() : 0;
        int maxChunks = AnchorConfig.maxChunksPerAnchor();

        ControllerBlockEntity controller = network != null ? network.getController() : null;
        int anchorRawDrain = 0;
        if (status == AnchorStatus.ACTIVE) {
            anchorRawDrain = AnchorEnergyCalculator.calculateDrain(loadedTotal);
        } else if (status == AnchorStatus.NO_POWER && isPrimaryAnchor() && network != null) {
            anchorRawDrain = network.getAnchorDrain();
        }
        double discount = controller != null ? controller.getEnergyDiscount() : 0.0;
        int anchorEffectiveDrain = AnchorEnergyCalculator.applyDiscount(anchorRawDrain, discount);
        int networkTotalDrain =
                (network != null && controller != null && !controller.hasConflict()) ? controller.getLastDrain() : 0;

        return new AnchorStatePayload(
                containerId,
                worldPosition,
                status.code(),
                loadedTotal,
                networkChunksTotal,
                loadedInDim,
                loadedOtherDims,
                maxChunks,
                anchorRawDrain,
                anchorEffectiveDrain,
                networkTotalDrain,
                overlayEnabled);
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buffer) {
        // Ensure active anchors have up-to-date forcedChunks even if opened on the tick they were placed.
        if (level instanceof ServerLevel serverLevel
                && computeStatus() == AnchorStatus.ACTIVE
                && forcedChunks.isEmpty()) {
            reconcileTickets(serverLevel, collectDesiredChunks(serverLevel));
        }
        AnchorStatePayload state = createStatePayload(0);
        buffer.writeBlockPos(state.anchorPos());
        buffer.writeVarInt(state.statusCode());
        buffer.writeVarInt(state.loadedChunksTotal());
        buffer.writeVarInt(state.networkChunksTotal());
        buffer.writeVarInt(state.loadedChunksInDim());
        buffer.writeVarInt(state.loadedChunksOtherDims());
        buffer.writeVarInt(state.maxChunks());
        buffer.writeVarInt(state.anchorRawDrain());
        buffer.writeVarInt(state.anchorEffectiveDrain());
        buffer.writeVarInt(state.networkTotalDrain());
        buffer.writeBoolean(state.overlayEnabled());
    }

    public void syncOpenMenus() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        MinecraftServer server = serverLevel.getServer();
        if (server == null || server.getPlayerList() == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.connection != null
                    && player.containerMenu instanceof NetworkAnchorMenu menu
                    && player.level() == serverLevel
                    && menu.getAnchorPos().equals(worldPosition)) {
                PacketDistributor.sendToPlayer(player, createStatePayload(menu.containerId));
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            AnchorChunkLoader.registerLiveAnchor(anchorId, level.dimension(), worldPosition);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        releaseAllTickets();
        broadcastOverlayClear();
        AnchorChunkLoader.unregisterLiveAnchor(anchorId, worldPosition);
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("AnchorId", anchorId.toString());
        output.putBoolean("OverlayEnabled", overlayEnabled);
        output.putInt("ForcedChunkCount", forcedChunks.size());
        int index = 0;
        for (AnchorChunkLoader.ForcedChunkRef ref : forcedChunks) {
            output.putString("ForcedDim_" + index, ref.dimension().identifier().toString());
            output.putInt("ForcedX_" + index, ref.chunkX());
            output.putInt("ForcedZ_" + index, ref.chunkZ());
            index++;
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String savedId = input.getStringOr("AnchorId", "");
        if (!savedId.isEmpty()) {
            try {
                anchorId = UUID.fromString(savedId);
            } catch (IllegalArgumentException invalidUuid) {
                anchorId = UUID.randomUUID();
            }
        } else {
            anchorId = UUID.randomUUID();
        }
        overlayEnabled = input.getBooleanOr("OverlayEnabled", false);
        forcedChunks.clear();
        int count = Math.clamp(input.getIntOr("ForcedChunkCount", 0), 0, AnchorConfig.MAX_CHUNKS_LIMIT);
        for (int i = 0; i < count; i++) {
            Identifier dimId = Identifier.tryParse(input.getStringOr("ForcedDim_" + i, ""));
            if (dimId != null) {
                ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimId);
                int chunkX = input.getIntOr("ForcedX_" + i, 0);
                int chunkZ = input.getIntOr("ForcedZ_" + i, 0);
                forcedChunks.add(new AnchorChunkLoader.ForcedChunkRef(dimension, chunkX, chunkZ));
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.network_anchor");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new NetworkAnchorMenu(containerId, playerInventory, this);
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
        if (network != null) {
            this.conflictDetected = false;
        }
    }
}
