package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicContent;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicNbtCodec;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Client-side chunked `.nbt` schematic uploader, downloader, and on-demand hologram cache loader. Uses SHA-256 probes
 * first so already-cached schematics bind instantaneously with zero data re-upload.
 */
public final class SchematicClientSync {
    private static final long REQUEST_COOLDOWN_MS = 5_000L;

    private record OutgoingUpload(
            UUID transferId,
            String fileName,
            String sha256,
            byte[] bytes,
            boolean targetProjector,
            BlockPos projectorPos,
            @Nullable Consumer<String> statusCallback) {}

    private static final class IncomingDownload {
        final String fileName;
        final String sha256;
        final int totalBytes;
        final int totalChunks;
        final boolean saveLocally;
        final byte[][] chunks;
        int received;

        IncomingDownload(String fileName, String sha256, int totalBytes, int totalChunks, boolean saveLocally) {
            this.fileName = fileName;
            this.sha256 = sha256;
            this.totalBytes = totalBytes;
            this.totalChunks = totalChunks;
            this.saveLocally = saveLocally;
            this.chunks = new byte[totalChunks][];
        }
    }

    private static final Map<UUID, OutgoingUpload> OUTGOING = new ConcurrentHashMap<>();
    private static final Map<String, IncomingDownload> INCOMING = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_REQUEST_MS = new ConcurrentHashMap<>();

    private SchematicClientSync() {}

    /** Initiates a SHA-256 probe (and chunked upload if needed) for a local `.nbt` file. */
    public static void beginLocalUpload(
            String fileName,
            boolean targetProjector,
            BlockPos projectorPos,
            @Nullable Consumer<String> statusCallback) {
        try {
            byte[] bytes = SchematicStorage.readLocalSchematic(fileName);
            if (bytes == null || bytes.length == 0) {
                notifyStatus(statusCallback, "Файл не найден или пуст");
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                // Validate locally before uploading & warm the client hologram cache immediately!
                SchematicContent parsed = SchematicNbtCodec.parse(bytes, mc.level.registryAccess());
                SchematicStorage.putClientCached(parsed);
            }
            String hash = SchematicNbtCodec.sha256Hex(bytes);
            UUID transferId = UUID.randomUUID();
            OutgoingUpload upload =
                    new OutgoingUpload(
                            transferId, fileName, hash, bytes, targetProjector, projectorPos, statusCallback);
            OUTGOING.put(transferId, upload);
            notifyStatus(statusCallback, "Проверка кэша сервера...");
            ClientPacketDistributor.sendToServer(
                    new SchematicPayloads.SchematicUploadChunkPayload(
                            transferId,
                            fileName,
                            hash,
                            bytes.length,
                            0,
                            0,
                            new byte[0],
                            targetProjector,
                            projectorPos));
        } catch (Exception e) {
            notifyStatus(statusCallback, "Ошибка чтения .nbt: " + e.getMessage());
        }
    }

    public static void handleUploadAck(SchematicPayloads.SchematicUploadAckPayload payload) {
        OutgoingUpload upload = OUTGOING.get(payload.transferId());
        if (upload == null) {
            return;
        }
        switch (payload.status()) {
            case SchematicPayloads.SchematicUploadAckPayload.STATUS_NEED_DATA -> {
                notifyStatus(upload.statusCallback(), "Отправка чертежа на сервер...");
                int chunkSize = SchematicLimits.CHUNK_SIZE_BYTES;
                int totalChunks = Math.max(1, (upload.bytes().length + chunkSize - 1) / chunkSize);
                for (int i = 0; i < totalChunks; i++) {
                    int from = i * chunkSize;
                    int to = Math.min(upload.bytes().length, from + chunkSize);
                    byte[] slice = Arrays.copyOfRange(upload.bytes(), from, to);
                    ClientPacketDistributor.sendToServer(
                            new SchematicPayloads.SchematicUploadChunkPayload(
                                    upload.transferId(),
                                    upload.fileName(),
                                    upload.sha256(),
                                    upload.bytes().length,
                                    i,
                                    totalChunks,
                                    slice,
                                    upload.targetProjector(),
                                    upload.projectorPos()));
                }
            }
            case SchematicPayloads.SchematicUploadAckPayload.STATUS_BOUND -> {
                OUTGOING.remove(payload.transferId());
                notifyStatus(upload.statusCallback(), "OK:" + payload.message());
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && !payload.message().isEmpty()) {
                    mc.player.sendOverlayMessage(Component.literal(payload.message()));
                }
            }
            default -> {
                OUTGOING.remove(payload.transferId());
                notifyStatus(upload.statusCallback(), "ERR:" + payload.message());
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && !payload.message().isEmpty()) {
                    mc.player.sendOverlayMessage(Component.literal(payload.message()));
                }
            }
        }
    }

    public static void handleDownloadChunk(SchematicPayloads.SchematicDownloadChunkPayload payload) {
        String hash = payload.sha256();
        if (!SchematicNbtCodec.isValidSha256(hash)
                || payload.totalChunks() < 1
                || payload.chunkIndex() < 0
                || payload.chunkIndex() >= payload.totalChunks()) {
            return;
        }
        String key = hash + "|" + payload.saveLocally();
        IncomingDownload dl =
                INCOMING.computeIfAbsent(
                        key,
                        ignored ->
                                new IncomingDownload(
                                        payload.fileName(),
                                        hash,
                                        payload.totalBytes(),
                                        payload.totalChunks(),
                                        payload.saveLocally()));
        if (dl.chunks[payload.chunkIndex()] == null) {
            dl.chunks[payload.chunkIndex()] = payload.data();
            dl.received++;
        }
        if (dl.received < dl.totalChunks) {
            return;
        }
        INCOMING.remove(key);

        ByteArrayOutputStream assembled = new ByteArrayOutputStream(dl.totalBytes);
        for (byte[] chunk : dl.chunks) {
            if (chunk == null) {
                return;
            }
            assembled.writeBytes(chunk);
        }
        byte[] allBytes = assembled.toByteArray();
        if (!SchematicNbtCodec.sha256Hex(allBytes).equals(hash)) {
            SimpleResourceNetwork.LOGGER.warn("Downloaded schematic SHA-256 mismatch for {}", hash);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            try {
                SchematicContent parsed = SchematicNbtCodec.parse(allBytes, mc.level.registryAccess());
                SchematicStorage.putClientCached(parsed);
            } catch (Exception e) {
                SimpleResourceNetwork.LOGGER.warn("Failed to parse downloaded schematic {}: {}", hash, e.getMessage());
            }
        }

        if (dl.saveLocally && !dl.fileName.isEmpty()) {
            try {
                SchematicStorage.saveLocalSchematic(dl.fileName, allBytes);
            } catch (IOException e) {
                SimpleResourceNetwork.LOGGER.warn("Failed to save local schematic {}: {}", dl.fileName, e.getMessage());
                if (mc.player != null) {
                    mc.player.sendOverlayMessage(
                            Component.literal("Ошибка записи локального файла: " + e.getMessage()));
                }
            }
        }
    }

    /** Ensures {@code sha256} is parsed in {@link SchematicStorage}'s client cache for 3D hologram rendering. */
    public static @Nullable SchematicContent ensureClientLoaded(String sha256) {
        if (!SchematicNbtCodec.isValidSha256(sha256)) {
            return null;
        }
        SchematicContent cached = SchematicStorage.getClientCached(sha256);
        if (cached != null) {
            return cached;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_REQUEST_MS.get(sha256);
        if (last != null && now - last < REQUEST_COOLDOWN_MS) {
            return null;
        }
        LAST_REQUEST_MS.put(sha256, now);
        ClientPacketDistributor.sendToServer(new SchematicPayloads.SchematicRequestBytesPayload(sha256));
        return null;
    }

    private static void notifyStatus(@Nullable Consumer<String> callback, String text) {
        if (callback != null) {
            callback.accept(text);
        }
    }
}
