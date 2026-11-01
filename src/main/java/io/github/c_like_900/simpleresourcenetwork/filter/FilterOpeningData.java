package io.github.c_like_900.simpleresourcenetwork.filter;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** Initial authoritative categories travel with the menu, before its first client frame. */
public final class FilterOpeningData {
    private static final int INLINE_BUDGET = 24_000;
    private FilterOpeningData() {}

    public static boolean fitsInline(FilterPackets.Snapshot snapshot) {
        // UTF strings may use three bytes per UTF-16 code unit. Leave room for the menu's own data.
        int upperBound = 512 + snapshot.controllerKey().length() * 3;
        for (TerminalFilter filter : snapshot.filters()) {
            upperBound += 64 + (filter.id().length() + filter.name().length() + filter.icon().length()) * 3;
            for (TerminalFilter.Rule rule : filter.rules()) upperBound += 16 + rule.value().length() * 3;
        }
        return upperBound <= INLINE_BUDGET;
    }

    public static void write(RegistryFriendlyByteBuf buffer, FilterPackets.Snapshot snapshot) {
        boolean inline = fitsInline(snapshot);
        buffer.writeBoolean(inline);
        if (inline) FilterPackets.Snapshot.STREAM_CODEC.encode(buffer, snapshot);
    }

    public static void read(RegistryFriendlyByteBuf buffer, TerminalFilterState state) {
        if (buffer.readableBytes() > 0 && buffer.readBoolean()) {
            FilterPackets.Snapshot snapshot = FilterPackets.Snapshot.STREAM_CODEC.decode(buffer);
            state.update(snapshot.controllerKey(), snapshot.revision(), snapshot.filters(), snapshot.message());
        }
    }
}
