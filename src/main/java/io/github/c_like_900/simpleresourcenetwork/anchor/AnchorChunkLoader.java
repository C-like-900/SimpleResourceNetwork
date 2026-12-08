package io.github.c_like_900.simpleresourcenetwork.anchor;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages NeoForge chunk-loading tickets for Network Anchors across same-dimension and cross-dimension chunks, plus
 * deferred orphan cleanup after world load so active anchors survive server restarts without dropping chunks.
 */
public final class AnchorChunkLoader {
    private static final int ORPHAN_VALIDATION_DELAY_TICKS = 20;

    private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
    private static final Map<UUID, AnchorOwnerLocation> LIVE_ANCHORS = new ConcurrentHashMap<>();
    private static final List<PendingBlockTickets> PENDING_BLOCK_TICKETS = new ArrayList<>();
    private static final List<PendingUuidTickets> PENDING_UUID_TICKETS = new ArrayList<>();
    private static int pendingValidationTicks;

    public record ForcedChunkRef(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        public ChunkPos chunkPos() {
            return new ChunkPos(chunkX, chunkZ);
        }

        public long pack() {
            return ChunkPos.pack(chunkX, chunkZ);
        }
    }

    private record AnchorOwnerLocation(ResourceKey<Level> dimension, BlockPos pos) {}

    private record PendingBlockTickets(
            ResourceKey<Level> dimension, BlockPos ownerPos, long[] normalChunks, long[] tickingChunks) {}

    private record PendingUuidTickets(
            ResourceKey<Level> dimension, UUID ownerUuid, long[] normalChunks, long[] tickingChunks) {}

    private AnchorChunkLoader() {}

    /** Registers server lifecycle and tick listeners for deferred orphaned-ticket cleanup. */
    public static void registerEvents() {
        if (EVENTS_REGISTERED.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener(AnchorChunkLoader::onServerTickPost);
            NeoForge.EVENT_BUS.addListener(AnchorChunkLoader::onServerStopped);
        }
    }

    /** Records a loaded anchor so cross-dimension UUID tickets can be validated against live owners. */
    public static void registerLiveAnchor(UUID anchorId, ResourceKey<Level> dimension, BlockPos pos) {
        if (anchorId != null && dimension != null && pos != null) {
            LIVE_ANCHORS.put(anchorId, new AnchorOwnerLocation(dimension, pos.immutable()));
        }
    }

    /** Removes a permanently broken anchor from the live owner registry. */
    public static void unregisterLiveAnchor(UUID anchorId, BlockPos pos) {
        if (anchorId == null || pos == null) {
            return;
        }
        LIVE_ANCHORS.computeIfPresent(anchorId, (id, existing) -> existing.pos().equals(pos) ? null : existing);
    }

    /**
     * Forces or unforces a single chunk on behalf of an anchor. Same-dimension chunks are owned by the anchor's block
     * position; cross-dimension chunks are owned by the anchor's persistent UUID. Both use {@code ticking = true}.
     */
    public static boolean forceChunk(
            ServerLevel anchorLevel,
            BlockPos anchorPos,
            UUID anchorUuid,
            ServerLevel targetLevel,
            int chunkX,
            int chunkZ,
            boolean add) {
        if (anchorLevel == null || targetLevel == null || anchorPos == null || anchorUuid == null) {
            return false;
        }
        if (targetLevel == anchorLevel || targetLevel.dimension().equals(anchorLevel.dimension())) {
            return AnchorFeature.TICKET_CONTROLLER.forceChunk(anchorLevel, anchorPos, chunkX, chunkZ, add, true);
        }
        return AnchorFeature.TICKET_CONTROLLER.forceChunk(targetLevel, anchorUuid, chunkX, chunkZ, add, true);
    }

    /**
     * NeoForge {@code LoadingValidationCallback}: preserves loaded tickets during startup so active anchors keep their
     * chunks across server restarts, while recording owners for deferred orphan cleanup on server ticks.
     */
    public static void validateTickets(ServerLevel level, TicketHelper helper) {
        if (level == null || helper == null) {
            return;
        }
        ResourceKey<Level> dimension = level.dimension();
        for (Map.Entry<BlockPos, TicketSet> entry : helper.getBlockTickets().entrySet()) {
            TicketSet set = entry.getValue();
            if (set != null && !set.isEmpty()) {
                PENDING_BLOCK_TICKETS.add(
                        new PendingBlockTickets(
                                dimension,
                                entry.getKey().immutable(),
                                set.normal().toLongArray(),
                                set.naturalSpawning().toLongArray()));
            }
        }
        for (Map.Entry<UUID, TicketSet> entry : helper.getEntityTickets().entrySet()) {
            TicketSet set = entry.getValue();
            if (set != null && !set.isEmpty()) {
                PENDING_UUID_TICKETS.add(
                        new PendingUuidTickets(
                                dimension,
                                entry.getKey(),
                                set.normal().toLongArray(),
                                set.naturalSpawning().toLongArray()));
            }
        }
        pendingValidationTicks = 0;
    }

    private static void onServerTickPost(ServerTickEvent.Post event) {
        if (PENDING_BLOCK_TICKETS.isEmpty() && PENDING_UUID_TICKETS.isEmpty()) {
            return;
        }
        if (++pendingValidationTicks < ORPHAN_VALIDATION_DELAY_TICKS) {
            return;
        }
        MinecraftServer server = event.getServer();
        List<PendingBlockTickets> blockTickets = List.copyOf(PENDING_BLOCK_TICKETS);
        List<PendingUuidTickets> uuidTickets = List.copyOf(PENDING_UUID_TICKETS);
        PENDING_BLOCK_TICKETS.clear();
        PENDING_UUID_TICKETS.clear();

        for (PendingBlockTickets pending : blockTickets) {
            ServerLevel level = server.getLevel(pending.dimension());
            if (level == null) {
                continue;
            }
            boolean validOwner =
                    level.isLoaded(pending.ownerPos())
                            && level.getBlockEntity(pending.ownerPos()) instanceof NetworkAnchorBlockEntity anchor
                            && !anchor.isRemoved();
            if (!validOwner) {
                releaseBlockTickets(level, pending.ownerPos(), pending.normalChunks(), false);
                releaseBlockTickets(level, pending.ownerPos(), pending.tickingChunks(), true);
            }
        }

        for (PendingUuidTickets pending : uuidTickets) {
            ServerLevel targetLevel = server.getLevel(pending.dimension());
            if (targetLevel == null) {
                continue;
            }
            if (!isLiveAnchorOwner(server, pending.ownerUuid())) {
                releaseUuidTickets(targetLevel, pending.ownerUuid(), pending.normalChunks(), false);
                releaseUuidTickets(targetLevel, pending.ownerUuid(), pending.tickingChunks(), true);
            }
        }
    }

    private static boolean isLiveAnchorOwner(MinecraftServer server, UUID anchorId) {
        AnchorOwnerLocation owner = LIVE_ANCHORS.get(anchorId);
        if (owner == null) {
            return false;
        }
        ServerLevel ownerLevel = server.getLevel(owner.dimension());
        return ownerLevel != null
                && ownerLevel.isLoaded(owner.pos())
                && ownerLevel.getBlockEntity(owner.pos()) instanceof NetworkAnchorBlockEntity anchor
                && !anchor.isRemoved()
                && anchorId.equals(anchor.getAnchorId());
    }

    private static void releaseBlockTickets(ServerLevel level, BlockPos ownerPos, long[] chunks, boolean ticking) {
        for (long packed : chunks) {
            AnchorFeature.TICKET_CONTROLLER.forceChunk(
                    level, ownerPos, ChunkPos.getX(packed), ChunkPos.getZ(packed), false, ticking);
        }
    }

    private static void releaseUuidTickets(ServerLevel level, UUID ownerUuid, long[] chunks, boolean ticking) {
        for (long packed : chunks) {
            AnchorFeature.TICKET_CONTROLLER.forceChunk(
                    level, ownerUuid, ChunkPos.getX(packed), ChunkPos.getZ(packed), false, ticking);
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        PENDING_BLOCK_TICKETS.clear();
        PENDING_UUID_TICKETS.clear();
        LIVE_ANCHORS.clear();
        pendingValidationTicks = 0;
    }
}
