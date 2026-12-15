package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S action editing one fluid or gas slot in the Pattern Terminal (Processing mode). */
public record PatternResourceEditPayload(
        int containerId, boolean isOutput, int slot, int action, String kind, String resourceId, long amount)
        implements CustomPacketPayload {
    public static final int ACTION_FROM_CURSOR = 0;
    public static final int ACTION_CLEAR = 1;
    public static final int ACTION_SET_EXACT = 2;

    public static final Type<PatternResourceEditPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pattern_resource_edit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternResourceEditPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        buf.writeBoolean(payload.isOutput());
                        buf.writeVarInt(payload.slot());
                        buf.writeVarInt(payload.action());
                        buf.writeUtf(payload.kind() == null ? "" : payload.kind(), 32);
                        buf.writeUtf(payload.resourceId() == null ? "" : payload.resourceId(), 128);
                        buf.writeVarLong(payload.amount());
                    },
                    buf ->
                            new PatternResourceEditPayload(
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readUtf(32),
                                    buf.readUtf(128),
                                    buf.readVarLong()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
