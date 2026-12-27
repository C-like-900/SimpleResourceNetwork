package io.github.c_like_900.simpleresourcenetwork.schematic;

import java.util.function.Consumer;

/**
 * Dist-safe client callback hooks installed by {@code SchematicClient}. Keeps common items and payloads completely
 * decoupled from client-only {@code Screen} classes on the dedicated server.
 */
public final class SchematicClientBridge {
    private static Consumer<ScannerSelectionData> openBlankBlueprint = data -> {};
    private static Consumer<BlueprintData> openBlueprintConfig = data -> {};
    private static Consumer<SchematicPayloads.SchematicUploadAckPayload> handleUploadAck = payload -> {};
    private static Consumer<SchematicPayloads.SchematicDownloadChunkPayload> handleDownloadChunk = payload -> {};

    private SchematicClientBridge() {}

    public static void install(
            Consumer<ScannerSelectionData> blankBlueprint,
            Consumer<BlueprintData> blueprintConfig,
            Consumer<SchematicPayloads.SchematicUploadAckPayload> uploadAck,
            Consumer<SchematicPayloads.SchematicDownloadChunkPayload> downloadChunk) {
        openBlankBlueprint = blankBlueprint;
        openBlueprintConfig = blueprintConfig;
        handleUploadAck = uploadAck;
        handleDownloadChunk = downloadChunk;
    }

    public static void openBlankBlueprintScreen(ScannerSelectionData selection) {
        openBlankBlueprint.accept(selection == null ? ScannerSelectionData.EMPTY : selection);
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
