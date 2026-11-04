package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Payload sent to server to cancel a crafting job group or specific crafter. */
public record CancelCraftPayload(int containerId, int jobId, BlockPos crafterPos) implements CustomPacketPayload {
    public static final Type<CancelCraftPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "cancel_craft"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CancelCraftPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        buf.writeVarInt(payload.jobId());
                        buf.writeBlockPos(payload.crafterPos());
                    },
                    buf -> new CancelCraftPayload(buf.readVarInt(), buf.readVarInt(), buf.readBlockPos()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
