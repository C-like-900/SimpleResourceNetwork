package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Dist-safe client callback hooks installed by {@code SchematicClient}. Keeps common items and payloads completely
 * decoupled from client-only {@code Screen} classes on the dedicated server.
 */
public final class SchematicClientBridge {
    private static Consumer<ScannerSelectionData> openScannerSave = data -> {};
    private static BiConsumer<Boolean, BlockPos> openFilePicker = (targetProjector, projectorPos) -> {};
    private static Consumer<BlueprintData> openBlueprintConfig = data -> {};
    private static Consumer<SchematicPayloads.SchematicUploadAckPayload> handleUploadAck = payload -> {};
    private static Consumer<SchematicPayloads.SchematicDownloadChunkPayload> handleDownloadChunk = payload -> {};

    private SchematicClientBridge() {}

    public static void install(
            Consumer<ScannerSelectionData> scannerSave,
            BiConsumer<Boolean, BlockPos> filePicker,
            Consumer<BlueprintData> blueprintConfig,
            Consumer<SchematicPayloads.SchematicUploadAckPayload> uploadAck,
            Consumer<SchematicPayloads.SchematicDownloadChunkPayload> downloadChunk) {
        openScannerSave = scannerSave;
        openFilePicker = filePicker;
        openBlueprintConfig = blueprintConfig;
        handleUploadAck = uploadAck;
        handleDownloadChunk = downloadChunk;
    }

    public static void openScannerSaveScreen(ScannerSelectionData data) {
        openScannerSave.accept(data);
    }

    public static void openFilePickerScreen(boolean targetProjector, BlockPos projectorPos) {
        openFilePicker.accept(targetProjector, projectorPos);
    }

    public static void openBlueprintConfigScreen(BlueprintData data) {
        openBlueprintConfig.accept(data);
    }

    public static void onUploadAck(SchematicPayloads.SchematicUploadAckPayload payload) {
        handleUploadAck.accept(payload);
    }

    public static void onDownloadChunk(SchematicPayloads.SchematicDownloadChunkPayload payload) {
        handleDownloadChunk.accept(payload);
    }
}
