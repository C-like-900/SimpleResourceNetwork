package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server packet requesting to open PipeEndpointMenu on Ctrl + RMB with the SRN Wrench. */
public record PipeOpenConfigPayload(BlockPos pos, int faceOrdinal) implements CustomPacketPayload {
    public static final Type<PipeOpenConfigPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pipe_open_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeOpenConfigPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PipeOpenConfigPayload decode(RegistryFriendlyByteBuf buf) {
                    return new PipeOpenConfigPayload(buf.readBlockPos(), buf.readByte());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PipeOpenConfigPayload value) {
                    buf.writeBlockPos(value.pos());
                    buf.writeByte(value.faceOrdinal());
                }
            };

    public Direction face() {
        Direction[] dirs = Direction.values();
        return dirs[Math.clamp(faceOrdinal, 0, dirs.length - 1)];
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
