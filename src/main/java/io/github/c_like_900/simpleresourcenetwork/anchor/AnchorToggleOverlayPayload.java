package io.github.c_like_900.simpleresourcenetwork.anchor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server request to toggle chunk boundary highlighting for an open Network Anchor. */
public record AnchorToggleOverlayPayload(int containerId, BlockPos anchorPos) implements CustomPacketPayload {
    public static final Type<AnchorToggleOverlayPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "anchor_toggle_overlay"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AnchorToggleOverlayPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeBlockPos(payload.anchorPos());
                    },
                    buffer -> new AnchorToggleOverlayPayload(buffer.readVarInt(), buffer.readBlockPos()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
