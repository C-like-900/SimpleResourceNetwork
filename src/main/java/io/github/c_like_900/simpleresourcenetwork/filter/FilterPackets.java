package io.github.c_like_900.simpleresourcenetwork.filter;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** The edit packet carries one category, so even maximum rule sets stay below the C2S size limit. */
public final class FilterPackets {
    private FilterPackets() {}

    public record Snapshot(int containerId, String controllerKey, int revision,
                           List<TerminalFilter> filters, String message) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "filter_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.containerId);
                    buf.writeUtf(p.controllerKey, 192);
                    buf.writeVarInt(p.revision);
                    buf.writeVarInt(p.filters.size());
                    p.filters.forEach(f -> writeFilter(buf, f));
                    buf.writeUtf(p.message, 256);
                }, buf -> {
                    int menu = buf.readVarInt();
                    String key = buf.readUtf(192);
                    int revision = buf.readVarInt();
                    int count = boundedCount(buf, TerminalFilter.MAX_FILTERS);
                    List<TerminalFilter> filters = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) filters.add(readFilter(buf));
                    return new Snapshot(menu, key, revision, List.copyOf(filters), buf.readUtf(256));
                });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Edit(int containerId, int expectedRevision, int action, String id,
                       TerminalFilter filter, int targetOrder) implements CustomPacketPayload {
        public static final int UPSERT = 0, DELETE = 1, MOVE = 2;
        public static final Type<Edit> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "edit_filter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Edit> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.containerId);
                    buf.writeVarInt(p.expectedRevision);
                    buf.writeVarInt(p.action);
                    buf.writeUtf(p.id, 36);
                    buf.writeBoolean(p.filter != null);
                    if (p.filter != null) writeFilter(buf, p.filter);
                    buf.writeVarInt(p.targetOrder);
                }, buf -> {
                    int menu = buf.readVarInt(), revision = buf.readVarInt(), action = buf.readVarInt();
                    String id = buf.readUtf(36);
                    TerminalFilter filter = buf.readBoolean() ? readFilter(buf) : null;
                    return new Edit(menu, revision, action, id, filter, buf.readVarInt());
                });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static int boundedCount(RegistryFriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) throw new IllegalArgumentException("Terminal filter list exceeds limit");
        return count;
    }

    private static void writeFilter(RegistryFriendlyByteBuf buf, TerminalFilter filter) {
        buf.writeUtf(filter.id(), 36);
        buf.writeUtf(filter.name(), TerminalFilter.MAX_NAME);
        buf.writeUtf(filter.icon(), TerminalFilter.MAX_IDENTIFIER);
        buf.writeVarInt(filter.order());
        buf.writeVarInt(filter.rules().size());
        for (TerminalFilter.Rule rule : filter.rules()) {
            buf.writeVarInt(rule.type().ordinal());
            buf.writeUtf(rule.value(), TerminalFilter.MAX_IDENTIFIER);
            buf.writeBoolean(rule.exclude());
        }
    }

    private static TerminalFilter readFilter(RegistryFriendlyByteBuf buf) {
        String id = buf.readUtf(36);
        String name = buf.readUtf(TerminalFilter.MAX_NAME);
        String icon = buf.readUtf(TerminalFilter.MAX_IDENTIFIER);
        int order = buf.readVarInt();
        int count = boundedCount(buf, TerminalFilter.MAX_RULES);
        List<TerminalFilter.Rule> rules = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int type = boundedCount(buf, TerminalFilter.RuleType.values().length - 1);
            rules.add(new TerminalFilter.Rule(TerminalFilter.RuleType.values()[type], buf.readUtf(TerminalFilter.MAX_IDENTIFIER), buf.readBoolean()));
        }
        return new TerminalFilter(id, name, icon, order, rules);
    }
}
