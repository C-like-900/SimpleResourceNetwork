package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side manager for chunked schematic uploads, SHA-256 deduplicated binding, world captures, and S2C hologram
 * downloads. Enforces size limits, path safety, and transfer timeouts.
 */
public final class SchematicTransferManager {
    private static final long UPLOAD_TIMEOUT_MS = 30_000L;
    private static final int MAX_CHUNKS =
            (SchematicLimits.MAX_FILE_BYTES + SchematicLimits.CHUNK_SIZE_BYTES - 1) / SchematicLimits.CHUNK_SIZE_BYTES;

    private static final class PendingUpload {
        final UUID owner;
        final String fileName;
        final String expectedHash;
        final int totalBytes;
        final int totalChunks;
        final byte[][] chunks;
        final boolean targetProjector;
        final BlockPos projectorPos;
        int receivedCount;
        long lastActivityMs;

        PendingUpload(
                UUID owner,
                String fileName,
                String expectedHash,
                int totalBytes,
                int totalChunks,
                boolean targetProjector,
                BlockPos projectorPos) {
            this.owner = owner;
            this.fileName = fileName;
            this.expectedHash = expectedHash;
            this.totalBytes = totalBytes;
            this.totalChunks = totalChunks;
            this.chunks = new byte[totalChunks][];
            this.targetProjector = targetProjector;
            this.projectorPos = projectorPos;
            this.lastActivityMs = System.currentTimeMillis();
        }
    }

    private static final Map<UUID, PendingUpload> PENDING_UPLOADS = new ConcurrentHashMap<>();

    private SchematicTransferManager() {}

    public static void handleCaptureRequest(
            ServerPlayer player, SchematicPayloads.ScannerCaptureRequestPayload payload) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ItemStack scanner = findHeldScanner(player);
        if (scanner.isEmpty()) {
            player.sendOverlayMessage(Component.literal("Возьмите Сканер чертежей в руку"));
            return;
        }
        ScannerSelectionData selection =
                scanner.getOrDefault(SchematicFeature.SCANNER_DATA.get(), ScannerSelectionData.EMPTY);
        if (!selection.isComplete()) {
            player.sendOverlayMessage(Component.literal("Сначала выделите обе точки области"));
            return;
        }
        String dimKey = serverLevel.dimension().identifier().toString();
        if (!selection.dimension().isEmpty() && !selection.dimension().equals(dimKey)) {
            player.sendOverlayMessage(Component.literal("Выделенная область находится в другом измерении"));
            return;
        }
        String safeName = SchematicNbtCodec.sanitizeFileName(payload.fileName());
        if (safeName.isEmpty()) {
            player.sendOverlayMessage(Component.literal("Укажите корректное имя файла чертежа"));
            return;
        }
        if (!selection.fitsCaptureLimits()) {
            player.sendOverlayMessage(
                    Component.literal(
                            "Область слишком велика (макс. "
                                    + SchematicLimits.MAX_CAPTURE_SIDE
                                    + " по оси / "
                                    + SchematicLimits.MAX_CAPTURE_VOLUME
                                    + " блоков)"));
            return;
        }

        try {
            SchematicContent captured =
                    SchematicNbtCodec.captureRegion(
                            serverLevel, selection.minPos(), selection.maxPos(), payload.captureFluids());
            if (captured.buildableBlockCount() <= 0) {
                player.sendOverlayMessage(Component.literal("В выделенной области нет строительных блоков"));
                return;
            }
            MinecraftServer server = serverLevel.getServer();
            SchematicStorage.saveServerSchematic(server, captured.compressedNbt(), serverLevel.registryAccess());

            if (payload.writeToBlankBlueprint()) {
                writeBlueprintToInventory(player, safeName, captured);
            }

            // Stream compressed .nbt back to client so it saves <gameDir>/schematics/<safeName>.nbt locally
            sendSchematicToPlayer(player, safeName, captured.sha256(), captured.compressedNbt(), true);
            player.sendOverlayMessage(
                    Component.literal(
                            "Чертёж «"
                                    + safeName
                                    + "» сохранён ("
                                    + captured.sizeX()
                                    + "×"
                                    + captured.sizeY()
                                    + "×"
                                    + captured.sizeZ()
                                    + ", "
                                    + captured.buildableBlockCount()
                                    + " бл.)"));
        } catch (Exception e) {
            player.sendOverlayMessage(Component.literal("Ошибка сохранения: " + e.getMessage()));
        }
    }

    public static void handleUploadChunk(ServerPlayer player, SchematicPayloads.SchematicUploadChunkPayload payload) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        pruneStaleUploads();
        MinecraftServer server = serverLevel.getServer();
        String safeName = SchematicNbtCodec.sanitizeFileName(payload.fileName());
        String hash = payload.sha256() == null ? "" : payload.sha256().trim().toLowerCase(java.util.Locale.ROOT);
        if (safeName.isEmpty() || !SchematicNbtCodec.isValidSha256(hash)) {
            sendAck(
                    player,
                    payload.transferId(),
                    hash,
                    SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                    "Некорректное имя или контрольная сумма файла");
            return;
        }

        // Fast-path hash check (totalChunks == 0): if server already caches this SHA-256, bind instantly!
        if (payload.totalChunks() == 0) {
            SchematicContent existing =
                    SchematicStorage.loadServerSchematic(server, hash, serverLevel.registryAccess());
            if (existing != null) {
                if (bindToTarget(player, safeName, existing, payload.targetProjector(), payload.projectorPos())) {
                    sendAck(
                            player,
                            payload.transferId(),
                            hash,
                            SchematicPayloads.SchematicUploadAckPayload.STATUS_BOUND,
                            "Чертёж «" + safeName + "» загружен");
                } else {
                    sendAck(
                            player,
                            payload.transferId(),
                            hash,
                            SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                            "Не найден слот чертежа для записи");
                }
            } else {
                sendAck(
                        player,
                        payload.transferId(),
                        hash,
                        SchematicPayloads.SchematicUploadAckPayload.STATUS_NEED_DATA,
                        "");
            }
            return;
        }

        if (payload.totalBytes() <= 0
                || payload.totalBytes() > SchematicLimits.MAX_FILE_BYTES
                || payload.totalChunks() < 1
                || payload.totalChunks() > MAX_CHUNKS
                || payload.chunkIndex() < 0
                || payload.chunkIndex() >= payload.totalChunks()) {
            sendAck(
                    player,
                    payload.transferId(),
                    hash,
                    SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                    "Недопустимый размер или индекс чанка чертежа");
            return;
        }

        PendingUpload upload =
                PENDING_UPLOADS.computeIfAbsent(
                        payload.transferId(),
                        id ->
                                new PendingUpload(
                                        player.getUUID(),
                                        safeName,
                                        hash,
                                        payload.totalBytes(),
                                        payload.totalChunks(),
                                        payload.targetProjector(),
                                        payload.projectorPos()));
        if (!upload.owner.equals(player.getUUID())
                || !upload.expectedHash.equals(hash)
                || upload.totalChunks != payload.totalChunks()) {
            sendAck(
                    player,
                    payload.transferId(),
                    hash,
                    SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                    "Конфликт сессии загрузки");
            return;
        }
        upload.lastActivityMs = System.currentTimeMillis();
        if (upload.chunks[payload.chunkIndex()] == null) {
            upload.chunks[payload.chunkIndex()] = payload.data();
            upload.receivedCount++;
        }

        if (upload.receivedCount < upload.totalChunks) {
            return;
        }
        PENDING_UPLOADS.remove(payload.transferId());

        ByteArrayOutputStream assembled = new ByteArrayOutputStream(upload.totalBytes);
        for (byte[] chunk : upload.chunks) {
            if (chunk == null) {
                sendAck(
                        player,
                        payload.transferId(),
                        hash,
                        SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                        "Пропущен фрагмент файла");
                return;
            }
            assembled.writeBytes(chunk);
        }
        byte[] allBytes = assembled.toByteArray();
        if (allBytes.length != upload.totalBytes
                || !SchematicNbtCodec.sha256Hex(allBytes).equals(upload.expectedHash)) {
            sendAck(
                    player,
                    payload.transferId(),
                    hash,
                    SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                    "Контрольная сумма SHA-256 не совпала");
            return;
        }

        try {
            SchematicContent parsed =
                    SchematicStorage.saveServerSchematic(server, allBytes, serverLevel.registryAccess());
            if (bindToTarget(player, upload.fileName, parsed, upload.targetProjector, upload.projectorPos)) {
                sendAck(
                        player,
                        payload.transferId(),
                        parsed.sha256(),
                        SchematicPayloads.SchematicUploadAckPayload.STATUS_BOUND,
                        "Чертёж «" + upload.fileName + "» записан");
            } else {
                sendAck(
                        player,
                        payload.transferId(),
                        parsed.sha256(),
                        SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                        "Не найден чертёж для записи");
            }
        } catch (Exception e) {
            sendAck(
                    player,
                    payload.transferId(),
                    hash,
                    SchematicPayloads.SchematicUploadAckPayload.STATUS_ERROR,
                    "Некорректный .nbt: " + e.getMessage());
        }
    }

    public static void handleRequestBytes(ServerPlayer player, SchematicPayloads.SchematicRequestBytesPayload payload) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        String hash = payload.sha256();
        if (!SchematicNbtCodec.isValidSha256(hash)) {
            return;
        }
        byte[] bytes = SchematicStorage.readServerSchematicBytes(serverLevel.getServer(), hash);
        if (bytes == null || bytes.length == 0) {
            return;
        }
        sendSchematicToPlayer(player, "", hash, bytes, false);
    }

    public static void sendSchematicToPlayer(
            ServerPlayer player, String fileName, String sha256, byte[] compressedBytes, boolean saveLocally) {
        int chunkSize = SchematicLimits.CHUNK_SIZE_BYTES;
        int totalChunks = Math.max(1, (compressedBytes.length + chunkSize - 1) / chunkSize);
        for (int i = 0; i < totalChunks; i++) {
            int from = i * chunkSize;
            int to = Math.min(compressedBytes.length, from + chunkSize);
            byte[] slice = Arrays.copyOfRange(compressedBytes, from, to);
            PacketDistributor.sendToPlayer(
                    player,
                    new SchematicPayloads.SchematicDownloadChunkPayload(
                            fileName, sha256, compressedBytes.length, i, totalChunks, slice, saveLocally));
        }
    }

    private static void sendAck(ServerPlayer player, UUID transferId, String hash, int status, String msg) {
        PacketDistributor.sendToPlayer(
                player, new SchematicPayloads.SchematicUploadAckPayload(transferId, hash, status, msg));
    }

    private static boolean bindToTarget(
            ServerPlayer player,
            String fileName,
            SchematicContent content,
            boolean targetProjector,
            BlockPos projectorPos) {
        BlueprintData newData =
                new BlueprintData(
                        fileName,
                        content.sha256(),
                        content.sizeX(),
                        content.sizeY(),
                        content.sizeZ(),
                        content.buildableBlockCount(),
                        false,
                        BlockPos.ZERO,
                        BlueprintTransform.IDENTITY,
                        -1);

        if (targetProjector && player.containerMenu instanceof MatterProjectorMenu projectorMenu) {
            return projectorMenu.bindBlueprintFile(player, newData);
        }

        // Bind onto held blank_blueprint or overwrite held blueprint
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(SchematicFeature.BLUEPRINT.get())) {
                BlueprintData prev = held.getOrDefault(SchematicFeature.BLUEPRINT_DATA.get(), BlueprintData.EMPTY);
                BlueprintData updated = prev.placed() ? newData.withPlacement(prev.anchorPos(), true) : newData;
                held.set(SchematicFeature.BLUEPRINT_DATA.get(), updated);
                return true;
            }
            if (held.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
                ItemStack written = new ItemStack(SchematicFeature.BLUEPRINT.get());
                written.set(SchematicFeature.BLUEPRINT_DATA.get(), newData);
                if (held.getCount() == 1) {
                    player.setItemInHand(hand, written);
                } else {
                    held.shrink(1);
                    if (!player.getInventory().add(written)) {
                        player.drop(written, false);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private static void writeBlueprintToInventory(ServerPlayer player, String fileName, SchematicContent content) {
        int blankSlot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
                blankSlot = i;
                break;
            }
        }
        if (blankSlot < 0) {
            return;
        }
        ItemStack blank = player.getInventory().getItem(blankSlot);
        ItemStack written = new ItemStack(SchematicFeature.BLUEPRINT.get());
        written.set(
                SchematicFeature.BLUEPRINT_DATA.get(),
                new BlueprintData(
                        fileName,
                        content.sha256(),
                        content.sizeX(),
                        content.sizeY(),
                        content.sizeZ(),
                        content.buildableBlockCount(),
                        false,
                        BlockPos.ZERO,
                        BlueprintTransform.IDENTITY,
                        -1));
        if (blank.getCount() == 1) {
            player.getInventory().setItem(blankSlot, written);
        } else {
            blank.shrink(1);
            if (!player.getInventory().add(written)) {
                player.drop(written, false);
            }
        }
    }

    private static ItemStack findHeldScanner(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (main.is(SchematicFeature.BLUEPRINT_SCANNER.get())) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.is(SchematicFeature.BLUEPRINT_SCANNER.get())) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    private static void pruneStaleUploads() {
        long cutoff = System.currentTimeMillis() - UPLOAD_TIMEOUT_MS;
        PENDING_UPLOADS.entrySet().removeIf(e -> e.getValue().lastActivityMs < cutoff);
    }
}
