package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server packet toggling a logistic pipe face/seam disconnection on Ctrl + RMB with the SRN Wrench. */
public record PipeToggleSeamPayload(BlockPos pos, int faceOrdinal) implements CustomPacketPayload {
    public static final Type<PipeToggleSeamPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pipe_toggle_seam"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeToggleSeamPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PipeToggleSeamPayload decode(RegistryFriendlyByteBuf buf) {
                    return new PipeToggleSeamPayload(buf.readBlockPos(), buf.readByte());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PipeToggleSeamPayload value) {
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
