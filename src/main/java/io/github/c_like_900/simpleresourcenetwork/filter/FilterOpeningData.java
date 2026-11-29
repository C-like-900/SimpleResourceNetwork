package io.github.c_like_900.simpleresourcenetwork.filter;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** Initial authoritative categories travel with the menu, before its first client frame. */
public final class FilterOpeningData {
    private static final int INLINE_BUDGET = 24_000;
    private static final int UTF8_BYTES_PER_CODE_UNIT = 3;
    private static final int MENU_HEADER_BUDGET = 512;
    private static final int FILTER_HEADER_BUDGET = 64;
    private static final int RULE_HEADER_BUDGET = 16;

    private FilterOpeningData() {}

    public static boolean fitsInline(FilterPackets.Snapshot snapshot) {
        // UTF strings may use three bytes per UTF-16 code unit. Leave room for the menu's own data.
        int upperBound = MENU_HEADER_BUDGET + snapshot.controllerKey().length() * UTF8_BYTES_PER_CODE_UNIT;
        for (TerminalFilter filter : snapshot.filters()) {
            upperBound +=
                    FILTER_HEADER_BUDGET
                            + (filter.id().length() + filter.name().length() + filter.icon().length())
                                    * UTF8_BYTES_PER_CODE_UNIT;
            for (TerminalFilter.Rule rule : filter.rules()) {
                upperBound += RULE_HEADER_BUDGET + rule.value().length() * UTF8_BYTES_PER_CODE_UNIT;
            }
            if (filter.expression().isPresent()) {
                upperBound += groupByteUpperBound(filter.expression().get());
            }
        }
        return upperBound <= INLINE_BUDGET;
    }

    private static int groupByteUpperBound(TerminalFilter.FilterGroup group) {
        int bytes = RULE_HEADER_BUDGET;
        for (TerminalFilter.FilterNode node : group.children()) {
            bytes +=
                    switch (node) {
                        case TerminalFilter.FilterNode.Condition condition ->
                                RULE_HEADER_BUDGET + condition.rule().value().length() * UTF8_BYTES_PER_CODE_UNIT;
                        case TerminalFilter.FilterNode.Group nested -> groupByteUpperBound(nested.group());
                    };
        }
        return bytes;
    }

    public static void write(RegistryFriendlyByteBuf buffer, FilterPackets.Snapshot snapshot) {
        boolean inline = fitsInline(snapshot);
        buffer.writeBoolean(inline);
        if (inline) {
            FilterPackets.Snapshot.STREAM_CODEC.encode(buffer, snapshot);
        }
    }

    public static void read(RegistryFriendlyByteBuf buffer, TerminalFilterState state) {
        if (buffer.readableBytes() > 0 && buffer.readBoolean()) {
            FilterPackets.Snapshot snapshot = FilterPackets.Snapshot.STREAM_CODEC.decode(buffer);
            state.update(snapshot.controllerKey(), snapshot.revision(), snapshot.filters(), snapshot.message());
        }
    }
}
