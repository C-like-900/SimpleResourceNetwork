package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client state sync for an open Redstone Beacon configuration menu. */
public record RedstoneBeaconStatePayload(
        int containerId, BlockPos pos, String channel, int modeId, int strength, boolean active, boolean networkActive)
        implements CustomPacketPayload {
    public static final Type<RedstoneBeaconStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "redstone_beacon_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneBeaconStatePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public RedstoneBeaconStatePayload decode(RegistryFriendlyByteBuf buf) {
                    return new RedstoneBeaconStatePayload(
                            buf.readVarInt(),
                            buf.readBlockPos(),
                            buf.readUtf(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, RedstoneBeaconStatePayload payload) {
                    buf.writeVarInt(payload.containerId());
                    buf.writeBlockPos(payload.pos());
                    buf.writeUtf(payload.channel(), RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
                    buf.writeVarInt(payload.modeId());
                    buf.writeVarInt(payload.strength());
                    buf.writeBoolean(payload.active());
                    buf.writeBoolean(payload.networkActive());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
