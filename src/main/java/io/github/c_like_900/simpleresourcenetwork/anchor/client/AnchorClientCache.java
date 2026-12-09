package io.github.c_like_900.simpleresourcenetwork.anchor.client;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorOverlaySyncPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Client-side cache of chunk coordinates highlighted by Network Anchors for the player's current dimension. Cleared
 * automatically on disconnect and dimension transitions so stale boundaries never leak across worlds.
 */
public final class AnchorClientCache {
    private static final Object LOCK = new Object();
    private static final Map<AnchorKey, Set<ChunkPos>> ACTIVE_CHUNKS = new LinkedHashMap<>();
    private static @Nullable Identifier activeDimension;

    private AnchorClientCache() {}

    public static void handleSync(AnchorOverlaySyncPayload payload) {
        if (payload == null) {
            return;
        }
        Identifier currentDim = currentClientDimension();
        AnchorKey key = new AnchorKey(payload.anchorDimension(), payload.anchorPos().immutable());
        synchronized (LOCK) {
            if (currentDim != null) {
                resetIfDimensionChangedLocked(currentDim);
            }
            if (!payload.enabled() || payload.chunkPositions().isEmpty()) {
                ACTIVE_CHUNKS.remove(key);
                return;
            }
            Set<ChunkPos> chunks = new LinkedHashSet<>(payload.chunkPositions().size());
            for (long packed : payload.chunkPositions()) {
                chunks.add(ChunkPos.unpack(packed));
            }
            ACTIVE_CHUNKS.put(key, Set.copyOf(chunks));
        }
    }

    public static Set<ChunkPos> getHighlightedChunks(@Nullable Identifier currentDimension) {
        synchronized (LOCK) {
            if (currentDimension != null) {
                resetIfDimensionChangedLocked(currentDimension);
            }
            if (ACTIVE_CHUNKS.isEmpty()) {
                return Set.of();
            }
            Set<ChunkPos> merged = new LinkedHashSet<>();
            for (Set<ChunkPos> chunks : ACTIVE_CHUNKS.values()) {
                merged.addAll(chunks);
            }
            return Set.copyOf(merged);
        }
    }

    public static Set<ChunkPos> getHighlightedChunks() {
        return getHighlightedChunks(currentClientDimension());
    }

    public static boolean hasHighlights(@Nullable Identifier currentDimension) {
        synchronized (LOCK) {
            if (currentDimension != null) {
                resetIfDimensionChangedLocked(currentDimension);
            }
            return !ACTIVE_CHUNKS.isEmpty();
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            ACTIVE_CHUNKS.clear();
            activeDimension = null;
        }
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void resetIfDimensionChangedLocked(Identifier currentDimension) {
        if (activeDimension != null && !activeDimension.equals(currentDimension)) {
            ACTIVE_CHUNKS.clear();
        }
        activeDimension = currentDimension;
    }

    private static @Nullable Identifier currentClientDimension() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return null;
        }
        return minecraft.level.dimension().identifier();
    }

    private record AnchorKey(Identifier anchorDimension, BlockPos anchorPos) {}
}
