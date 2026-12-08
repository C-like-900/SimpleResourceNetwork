package io.github.c_like_900.simpleresourcenetwork.energycell;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server-to-client telemetry snapshot for EnergyCellMenu. */
public record EnergyCellSnapshotPayload(
        int containerId,
        long stored,
        long capacity,
        int maxTransfer,
        long netRatePerTick,
        List<Integer> sideModes,
        int redstoneMode,
        boolean hasNetwork)
        implements CustomPacketPayload {
    public static final Type<EnergyCellSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "energy_cell_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EnergyCellSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public EnergyCellSnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    int id = buffer.readVarInt();
                    long stored = Math.max(0L, buffer.readVarLong());
                    long capacity = Math.max(1L, buffer.readVarLong());
                    int maxTransfer = Math.max(1, buffer.readVarInt());
                    long netRate = buffer.readVarLong();
                    List<Integer> sides = new ArrayList<>(EnergyCellData.SIDE_COUNT);
                    for (int i = 0; i < EnergyCellData.SIDE_COUNT; i++) {
                        sides.add(Math.clamp(buffer.readVarInt(), 0, EnergySideMode.values().length - 1));
                    }
                    int redstone = Math.clamp(buffer.readVarInt(), 0, EnergyCellData.REDSTONE_LOW);
                    boolean network = buffer.readBoolean();
                    return new EnergyCellSnapshotPayload(
                            id, stored, capacity, maxTransfer, netRate, List.copyOf(sides), redstone, network);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, EnergyCellSnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarLong(payload.stored);
                    buffer.writeVarLong(payload.capacity);
                    buffer.writeVarInt(payload.maxTransfer);
                    buffer.writeVarLong(payload.netRatePerTick);
                    for (int i = 0; i < EnergyCellData.SIDE_COUNT; i++) {
                        buffer.writeVarInt(i < payload.sideModes.size() ? payload.sideModes.get(i) : 0);
                    }
                    buffer.writeVarInt(payload.redstoneMode);
                    buffer.writeBoolean(payload.hasNetwork);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
