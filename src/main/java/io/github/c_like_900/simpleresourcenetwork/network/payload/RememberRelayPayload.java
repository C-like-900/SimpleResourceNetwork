package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent when the player presses Ctrl+RMB with the Network Linker on a wireless/dimensional transceiver to remember it.
 */
public record RememberRelayPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<RememberRelayPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "remember_relay"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RememberRelayPayload> STREAM_CODEC =
            StreamCodec.of((buf, p) -> buf.writeBlockPos(p.pos()), buf -> new RememberRelayPayload(buf.readBlockPos()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
