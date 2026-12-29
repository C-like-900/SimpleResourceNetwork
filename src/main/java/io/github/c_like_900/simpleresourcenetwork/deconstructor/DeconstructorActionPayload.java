package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server pause/resume toggle for an open Quantum Deconstructor. */
public record DeconstructorActionPayload(int containerId, BlockPos pos) implements CustomPacketPayload {
    public static final Type<DeconstructorActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "deconstructor_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DeconstructorActionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public DeconstructorActionPayload decode(RegistryFriendlyByteBuf buf) {
                    return new DeconstructorActionPayload(buf.readVarInt(), buf.readBlockPos());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, DeconstructorActionPayload payload) {
                    buf.writeVarInt(payload.containerId());
                    buf.writeBlockPos(payload.pos());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
