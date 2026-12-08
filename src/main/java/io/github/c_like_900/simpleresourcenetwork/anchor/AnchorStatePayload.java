package io.github.c_like_900.simpleresourcenetwork.anchor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client state snapshot for an open Network Anchor menu. */
public record AnchorStatePayload(
        int containerId,
        BlockPos anchorPos,
        int statusCode,
        int loadedChunksTotal,
        int networkChunksTotal,
        int loadedChunksInDim,
        int loadedChunksOtherDims,
        int maxChunks,
        int anchorRawDrain,
        int anchorEffectiveDrain,
        int networkTotalDrain,
        boolean overlayEnabled)
        implements CustomPacketPayload {
    public static final Type<AnchorStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "anchor_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AnchorStatePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeBlockPos(payload.anchorPos());
                        buffer.writeVarInt(payload.statusCode());
                        buffer.writeVarInt(payload.loadedChunksTotal());
                        buffer.writeVarInt(payload.networkChunksTotal());
                        buffer.writeVarInt(payload.loadedChunksInDim());
                        buffer.writeVarInt(payload.loadedChunksOtherDims());
                        buffer.writeVarInt(payload.maxChunks());
                        buffer.writeVarInt(payload.anchorRawDrain());
                        buffer.writeVarInt(payload.anchorEffectiveDrain());
                        buffer.writeVarInt(payload.networkTotalDrain());
                        buffer.writeBoolean(payload.overlayEnabled());
                    },
                    buffer ->
                            new AnchorStatePayload(
                                    buffer.readVarInt(),
                                    buffer.readBlockPos(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
