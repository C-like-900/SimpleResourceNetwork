package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server command to save Redstone Beacon configuration or trigger a manual signal test. */
public record RedstoneBeaconActionPayload(
        int containerId, BlockPos pos, int action, String channel, int modeId, int strength)
        implements CustomPacketPayload {
    public static final int ACTION_SAVE = 0;
    public static final int ACTION_TOGGLE = 1;

    public static final Type<RedstoneBeaconActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "redstone_beacon_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneBeaconActionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public RedstoneBeaconActionPayload decode(RegistryFriendlyByteBuf buf) {
                    return new RedstoneBeaconActionPayload(
                            buf.readVarInt(),
                            buf.readBlockPos(),
                            buf.readVarInt(),
                            buf.readUtf(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH),
                            buf.readVarInt(),
                            buf.readVarInt());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, RedstoneBeaconActionPayload payload) {
                    buf.writeVarInt(payload.containerId());
                    buf.writeBlockPos(payload.pos());
                    buf.writeVarInt(payload.action());
                    buf.writeUtf(payload.channel(), RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
                    buf.writeVarInt(payload.modeId());
                    buf.writeVarInt(payload.strength());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
