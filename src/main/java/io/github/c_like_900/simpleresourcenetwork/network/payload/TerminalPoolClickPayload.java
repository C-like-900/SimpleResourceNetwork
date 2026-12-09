package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server click on a pooled resource icon (XP bottle exchange or FE item charge/discharge) in GridScreen. */
public record TerminalPoolClickPayload(int containerId, NetworkPoolType poolType, int button, boolean shift)
        implements CustomPacketPayload {
    public static final Type<TerminalPoolClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "terminal_pool_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalPoolClickPayload> STREAM_CODEC =
            StreamCodec.of(TerminalPoolClickPayload::write, TerminalPoolClickPayload::read);

    public TerminalPoolClickPayload {
        poolType = poolType == null ? NetworkPoolType.ENERGY : poolType;
    }

    private static void write(RegistryFriendlyByteBuf buf, TerminalPoolClickPayload payload) {
        buf.writeVarInt(payload.containerId());
        buf.writeVarInt(payload.poolType().ordinal());
        buf.writeVarInt(payload.button());
        buf.writeBoolean(payload.shift());
    }

    private static TerminalPoolClickPayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int ordinal = buf.readVarInt();
        NetworkPoolType[] types = NetworkPoolType.values();
        NetworkPoolType type = ordinal >= 0 && ordinal < types.length ? types[ordinal] : NetworkPoolType.ENERGY;
        int button = buf.readVarInt();
        boolean shift = buf.readBoolean();
        return new TerminalPoolClickPayload(containerId, type, button, shift);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
