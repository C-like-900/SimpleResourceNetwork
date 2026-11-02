package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The server derives the item and amount from the actual world; the client supplies only a position. */
public record PickNetworkBlockPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<PickNetworkBlockPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pick_network_block"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PickNetworkBlockPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> buffer.writeBlockPos(payload.pos()),
                    buffer -> new PickNetworkBlockPayload(buffer.readBlockPos()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
