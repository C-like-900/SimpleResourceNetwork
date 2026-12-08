package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client state snapshot for SoulPhylacteryMenu. */
public record SoulPhylacterySnapshotPayload(
        int containerId,
        long storedSouls,
        long capacity,
        long netRatePerTick,
        int mode,
        boolean harvestEnabled,
        int collectRadius,
        boolean hasNetwork,
        boolean soulsModLoaded)
        implements CustomPacketPayload {
    public static final Type<SoulPhylacterySnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "soul_phylactery_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SoulPhylacterySnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SoulPhylacterySnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    return new SoulPhylacterySnapshotPayload(
                            buffer.readVarInt(),
                            Math.max(0L, buffer.readVarLong()),
                            Math.max(1L, buffer.readVarLong()),
                            buffer.readVarLong(),
                            Math.clamp(buffer.readVarInt(), 0, EssenceTransferMode.values().length - 1),
                            buffer.readBoolean(),
                            Math.max(1, buffer.readVarInt()),
                            buffer.readBoolean(),
                            buffer.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, SoulPhylacterySnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarLong(payload.storedSouls);
                    buffer.writeVarLong(payload.capacity);
                    buffer.writeVarLong(payload.netRatePerTick);
                    buffer.writeVarInt(payload.mode);
                    buffer.writeBoolean(payload.harvestEnabled);
                    buffer.writeVarInt(payload.collectRadius);
                    buffer.writeBoolean(payload.hasNetwork);
                    buffer.writeBoolean(payload.soulsModLoaded);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
