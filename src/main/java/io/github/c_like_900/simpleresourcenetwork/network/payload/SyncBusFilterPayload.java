package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server -> Client snapshot synchronizing all 9 universal resource filter slots of an open bus menu. */
public record SyncBusFilterPayload(int containerId, List<BusFilterEntry> entries) implements CustomPacketPayload {
    public static final Type<SyncBusFilterPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_bus_filter"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncBusFilterPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SyncBusFilterPayload decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    int count = Math.clamp(buf.readVarInt(), 0, UniversalBusFilter.SLOTS);
                    List<BusFilterEntry> list = new ArrayList<>(UniversalBusFilter.SLOTS);
                    for (int i = 0; i < count; i++) {
                        list.add(BusFilterEntry.STREAM_CODEC.decode(buf));
                    }
                    while (list.size() < UniversalBusFilter.SLOTS) {
                        list.add(BusFilterEntry.EMPTY);
                    }
                    return new SyncBusFilterPayload(containerId, List.copyOf(list));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, SyncBusFilterPayload value) {
                    buf.writeVarInt(value.containerId());
                    int count = Math.min(UniversalBusFilter.SLOTS, value.entries().size());
                    buf.writeVarInt(count);
                    for (int i = 0; i < count; i++) {
                        BusFilterEntry.STREAM_CODEC.encode(buf, value.entries().get(i));
                    }
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
