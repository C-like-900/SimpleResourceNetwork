package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server action mutating a universal filter slot on an open Import Bus, Export Bus, or Storage Bus menu. */
public record BusFilterClickPayload(int containerId, int slotIndex, int action, BusFilterEntry explicitEntry)
        implements CustomPacketPayload {
    public static final int ACTION_LEFT_CLICK = 0;
    public static final int ACTION_RIGHT_CLICK = 1;
    public static final int ACTION_TOGGLE_ESSENCE = 2;
    public static final int ACTION_CLEAR_SLOT = 3;
    public static final int ACTION_SET_EXACT = 4;

    public static final Type<BusFilterClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "bus_filter_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BusFilterClickPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BusFilterClickPayload decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    int slotIndex = buf.readByte();
                    int action = buf.readByte();
                    BusFilterEntry entry = BusFilterEntry.STREAM_CODEC.decode(buf);
                    return new BusFilterClickPayload(containerId, slotIndex, action, entry);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BusFilterClickPayload value) {
                    buf.writeVarInt(value.containerId());
                    buf.writeByte(value.slotIndex());
                    buf.writeByte(value.action());
                    BusFilterEntry.STREAM_CODEC.encode(
                            buf, value.explicitEntry() == null ? BusFilterEntry.EMPTY : value.explicitEntry());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
