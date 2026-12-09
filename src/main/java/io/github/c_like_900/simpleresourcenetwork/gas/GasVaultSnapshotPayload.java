package io.github.c_like_900.simpleresourcenetwork.gas;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client snapshot of GasVault cells and controller-scaled limits. */
public record GasVaultSnapshotPayload(
        int containerId, int activeSlots, long cellCapacityMb, boolean hasNetwork, GasVaultData data)
        implements CustomPacketPayload {
    public static final Type<GasVaultSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "gas_vault_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasVaultSnapshotPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        buf.writeVarInt(payload.activeSlots());
                        buf.writeVarLong(payload.cellCapacityMb());
                        buf.writeBoolean(payload.hasNetwork());
                        GasVaultData.STREAM_CODEC.encode(buf, payload.data());
                    },
                    buf ->
                            new GasVaultSnapshotPayload(
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarLong(),
                                    buf.readBoolean(),
                                    GasVaultData.STREAM_CODEC.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
