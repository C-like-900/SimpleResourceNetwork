package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepEntryView;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** S2C snapshot syncing the Auto Stock-Keeping page state and all craftable item entries. */
public record SyncStockKeepPayload(
        int containerId, boolean unlocked, boolean hasCrafter, List<StockKeepEntryView> entries)
        implements CustomPacketPayload {
    public static final int MAX_SYNC_ENTRIES = 512;

    public static final Type<SyncStockKeepPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_stock_keep"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncStockKeepPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        buf.writeBoolean(payload.unlocked());
                        buf.writeBoolean(payload.hasCrafter());
                        List<StockKeepEntryView> list = payload.entries();
                        int count = Math.min(list.size(), MAX_SYNC_ENTRIES);
                        buf.writeVarInt(count);
                        for (int i = 0; i < count; i++) {
                            StockKeepEntryView.STREAM_CODEC.encode(buf, list.get(i));
                        }
                    },
                    buf -> {
                        int containerId = buf.readVarInt();
                        boolean unlocked = buf.readBoolean();
                        boolean hasCrafter = buf.readBoolean();
                        int count = Math.clamp(buf.readVarInt(), 0, MAX_SYNC_ENTRIES);
                        List<StockKeepEntryView> entries = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            entries.add(StockKeepEntryView.STREAM_CODEC.decode(buf));
                        }
                        return new SyncStockKeepPayload(containerId, unlocked, hasCrafter, List.copyOf(entries));
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
