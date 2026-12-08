package io.github.c_like_900.simpleresourcenetwork.fluid;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client snapshot for FluidVaultMenu with full 32-bit millibucket counts and fluid components. */
public record FluidVaultSnapshotPayload(
        int containerId, int activeSlots, int cellCapacityMb, boolean hasNetwork, FluidVaultData data)
        implements CustomPacketPayload {
    public static final Type<FluidVaultSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "fluid_vault_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidVaultSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public FluidVaultSnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    int id = buffer.readVarInt();
                    int slots = Math.clamp(buffer.readVarInt(), 1, FluidVaultData.MAX_CELLS);
                    int capacity = Math.clamp(buffer.readVarInt(), 1, FluidVaultData.MAX_CELL_CAPACITY_MB);
                    boolean network = buffer.readBoolean();
                    FluidVaultData vaultData = FluidVaultData.STREAM_CODEC.decode(buffer);
                    return new FluidVaultSnapshotPayload(id, slots, capacity, network, vaultData);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, FluidVaultSnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarInt(payload.activeSlots);
                    buffer.writeVarInt(payload.cellCapacityMb);
                    buffer.writeBoolean(payload.hasNetwork);
                    FluidVaultData.STREAM_CODEC.encode(buffer, payload.data);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
