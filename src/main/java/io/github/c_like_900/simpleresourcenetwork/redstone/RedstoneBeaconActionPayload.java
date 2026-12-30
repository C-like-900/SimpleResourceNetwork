package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server command to save Logic Beacon configuration, toggle manual test, or pick target from held item. */
public record RedstoneBeaconActionPayload(int containerId, BlockPos pos, int action, LogicBeaconConfig config)
        implements CustomPacketPayload {
    public static final int ACTION_SAVE = 0;
    public static final int ACTION_TOGGLE = 1;
    public static final int ACTION_PICK_FROM_HAND = 2;

    public static final Type<RedstoneBeaconActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "redstone_beacon_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneBeaconActionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public RedstoneBeaconActionPayload decode(RegistryFriendlyByteBuf buf) {
                    return new RedstoneBeaconActionPayload(
                            buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(), LogicBeaconConfig.read(buf));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, RedstoneBeaconActionPayload payload) {
                    buf.writeVarInt(payload.containerId());
                    buf.writeBlockPos(payload.pos());
                    buf.writeVarInt(payload.action());
                    payload.config().write(buf);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
