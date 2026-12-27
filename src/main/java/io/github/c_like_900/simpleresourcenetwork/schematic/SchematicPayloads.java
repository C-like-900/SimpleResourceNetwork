package io.github.c_like_900.simpleresourcenetwork.schematic;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.UUID;

/** Network payloads for Blueprint Scanner capture, Blueprint editing, and chunked `.nbt` schematic synchronization. */
public final class SchematicPayloads {
    private SchematicPayloads() {}

    /** C2S quick edits to the held Blueprint Scanner selection (corners, face nudge, clear, fluid toggle). */
    public record ScannerActionPayload(int action, BlockPos pos, int faceOrdinal, int delta, boolean flag)
            implements CustomPacketPayload {
        public static final int ACTION_SET_POS1 = 0;
        public static final int ACTION_SET_POS2 = 1;
        public static final int ACTION_NUDGE_FACE = 2;
        public static final int ACTION_CLEAR = 3;
        public static final int ACTION_TOGGLE_FLUIDS = 4;

        public static final Type<ScannerActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_scanner_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ScannerActionPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.action());
                            buf.writeBlockPos(p.pos());
                            buf.writeByte(p.faceOrdinal());
                            buf.writeVarInt(p.delta());
                            buf.writeBoolean(p.flag());
                        },
                        buf ->
                                new ScannerActionPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        buf.readByte(),
                                        buf.readVarInt(),
                                        buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** C2S request to capture the scanner's selected world region, cache on server, and stream `.nbt` to client. */
    public record ScannerCaptureRequestPayload(String fileName, boolean captureFluids, boolean writeToBlankBlueprint)
            implements CustomPacketPayload {
        public static final Type<ScannerCaptureRequestPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_capture_request"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ScannerCaptureRequestPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUtf(p.fileName() == null ? "" : p.fileName(), 64);
                            buf.writeBoolean(p.captureFluids());
                            buf.writeBoolean(p.writeToBlankBlueprint());
                        },
                        buf -> new ScannerCaptureRequestPayload(buf.readUtf(64), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * C2S chunked upload (or 0-chunk SHA-256 fast-bind probe) of a local `.nbt` schematic onto the held Blueprint or an
     * open Matter Projector.
     */
    public record SchematicUploadChunkPayload(
            UUID transferId,
            String fileName,
            String sha256,
            int totalBytes,
            int chunkIndex,
            int totalChunks,
            byte[] data,
            boolean targetProjector,
            BlockPos projectorPos)
            implements CustomPacketPayload {
        public static final Type<SchematicUploadChunkPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_upload_chunk"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SchematicUploadChunkPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUUID(p.transferId());
                            buf.writeUtf(p.fileName() == null ? "" : p.fileName(), 64);
                            buf.writeUtf(p.sha256() == null ? "" : p.sha256(), 64);
                            buf.writeVarInt(p.totalBytes());
                            buf.writeVarInt(p.chunkIndex());
                            buf.writeVarInt(p.totalChunks());
                            byte[] bytes = p.data() == null ? new byte[0] : p.data();
                            buf.writeByteArray(bytes);
                            buf.writeBoolean(p.targetProjector());
                            buf.writeBlockPos(p.projectorPos() == null ? BlockPos.ZERO : p.projectorPos());
                        },
                        buf ->
                                new SchematicUploadChunkPayload(
                                        buf.readUUID(),
                                        buf.readUtf(64),
                                        buf.readUtf(64),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readByteArray(SchematicLimits.CHUNK_SIZE_BYTES + 64),
                                        buf.readBoolean(),
                                        buf.readBlockPos()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** S2C response to a hash-probe or chunked upload. */
    public record SchematicUploadAckPayload(UUID transferId, String sha256, int status, String message)
            implements CustomPacketPayload {
        public static final int STATUS_NEED_DATA = 0;
        public static final int STATUS_BOUND = 1;
        public static final int STATUS_ERROR = 2;

        public static final Type<SchematicUploadAckPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_upload_ack"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SchematicUploadAckPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUUID(p.transferId());
                            buf.writeUtf(p.sha256() == null ? "" : p.sha256(), 64);
                            buf.writeVarInt(p.status());
                            buf.writeUtf(p.message() == null ? "" : p.message(), 160);
                        },
                        buf ->
                                new SchematicUploadAckPayload(
                                        buf.readUUID(), buf.readUtf(64), buf.readVarInt(), buf.readUtf(160)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** C2S request for raw `.nbt` bytes of a schematic hash needed to render a 3D hologram on the client. */
    public record SchematicRequestBytesPayload(String sha256) implements CustomPacketPayload {
        public static final Type<SchematicRequestBytesPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_request_bytes"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SchematicRequestBytesPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> buf.writeUtf(p.sha256() == null ? "" : p.sha256(), 64),
                        buf -> new SchematicRequestBytesPayload(buf.readUtf(64)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** S2C chunked transfer of compressed `.nbt` bytes (for hologram sync or saving a captured file locally). */
    public record SchematicDownloadChunkPayload(
            String fileName,
            String sha256,
            int totalBytes,
            int chunkIndex,
            int totalChunks,
            byte[] data,
            boolean saveLocally)
            implements CustomPacketPayload {
        public static final Type<SchematicDownloadChunkPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "schematic_download_chunk"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SchematicDownloadChunkPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUtf(p.fileName() == null ? "" : p.fileName(), 64);
                            buf.writeUtf(p.sha256() == null ? "" : p.sha256(), 64);
                            buf.writeVarInt(p.totalBytes());
                            buf.writeVarInt(p.chunkIndex());
                            buf.writeVarInt(p.totalChunks());
                            byte[] bytes = p.data() == null ? new byte[0] : p.data();
                            buf.writeByteArray(bytes);
                            buf.writeBoolean(p.saveLocally());
                        },
                        buf ->
                                new SchematicDownloadChunkPayload(
                                        buf.readUtf(64),
                                        buf.readUtf(64),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readByteArray(SchematicLimits.CHUNK_SIZE_BYTES + 64),
                                        buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** C2S update to the held written Blueprint's placement, orientation, 3D tiling, or Y-slice. */
    public record BlueprintUpdatePayload(BlueprintData data) implements CustomPacketPayload {
        public static final Type<BlueprintUpdatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "blueprint_update"));

        public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintUpdatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> BlueprintData.STREAM_CODEC.encode(buf, p.data()),
                        buf -> new BlueprintUpdatePayload(BlueprintData.STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
