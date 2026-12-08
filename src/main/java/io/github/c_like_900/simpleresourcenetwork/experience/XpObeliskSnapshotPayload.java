package io.github.c_like_900.simpleresourcenetwork.experience;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client state snapshot for XpObeliskMenu. */
public record XpObeliskSnapshotPayload(
        int containerId, long storedXp, long capacity, boolean magnetEnabled, int collectRadius, boolean hasNetwork)
        implements CustomPacketPayload {
    public static final Type<XpObeliskSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "xp_obelisk_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, XpObeliskSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public XpObeliskSnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    return new XpObeliskSnapshotPayload(
                            buffer.readVarInt(),
                            Math.max(0L, buffer.readVarLong()),
                            Math.max(1L, buffer.readVarLong()),
                            buffer.readBoolean(),
                            Math.max(1, buffer.readVarInt()),
                            buffer.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, XpObeliskSnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarLong(payload.storedXp);
                    buffer.writeVarLong(payload.capacity);
                    buffer.writeBoolean(payload.magnetEnabled);
                    buffer.writeVarInt(payload.collectRadius);
                    buffer.writeBoolean(payload.hasNetwork);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
