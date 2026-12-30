package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client live state sync for an open Logic Beacon configuration menu. */
public record RedstoneBeaconStatePayload(
        int containerId,
        BlockPos pos,
        LogicBeaconConfig config,
        boolean active,
        int effectiveSignal,
        boolean networkActive,
        String liveReading)
        implements CustomPacketPayload {
    public static final int MAX_READING_LENGTH = 96;

    public static final Type<RedstoneBeaconStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "redstone_beacon_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneBeaconStatePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public RedstoneBeaconStatePayload decode(RegistryFriendlyByteBuf buf) {
                    return new RedstoneBeaconStatePayload(
                            buf.readVarInt(),
                            buf.readBlockPos(),
                            LogicBeaconConfig.read(buf),
                            buf.readBoolean(),
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readUtf(MAX_READING_LENGTH));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, RedstoneBeaconStatePayload payload) {
                    buf.writeVarInt(payload.containerId());
                    buf.writeBlockPos(payload.pos());
                    payload.config().write(buf);
                    buf.writeBoolean(payload.active());
                    buf.writeVarInt(payload.effectiveSignal());
                    buf.writeBoolean(payload.networkActive());
                    buf.writeUtf(payload.liveReading() == null ? "" : payload.liveReading(), MAX_READING_LENGTH);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
