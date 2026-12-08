package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client state snapshot for SourceVesselMenu. */
public record SourceVesselSnapshotPayload(
        int containerId,
        long storedSource,
        long capacity,
        long netRatePerTick,
        int mode,
        int collectRadius,
        int upgradeLevel,
        boolean hasNetwork,
        boolean arsLoaded)
        implements CustomPacketPayload {
    public static final Type<SourceVesselSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "source_vessel_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SourceVesselSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SourceVesselSnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    return new SourceVesselSnapshotPayload(
                            buffer.readVarInt(),
                            Math.max(0L, buffer.readVarLong()),
                            Math.max(1L, buffer.readVarLong()),
                            buffer.readVarLong(),
                            Math.clamp(buffer.readVarInt(), 0, EssenceTransferMode.values().length - 1),
                            Math.max(1, buffer.readVarInt()),
                            Math.clamp(buffer.readVarInt(), 0, 5),
                            buffer.readBoolean(),
                            buffer.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, SourceVesselSnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarLong(payload.storedSource);
                    buffer.writeVarLong(payload.capacity);
                    buffer.writeVarLong(payload.netRatePerTick);
                    buffer.writeVarInt(payload.mode);
                    buffer.writeVarInt(payload.collectRadius);
                    buffer.writeVarInt(payload.upgradeLevel);
                    buffer.writeBoolean(payload.hasNetwork);
                    buffer.writeBoolean(payload.arsLoaded);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
