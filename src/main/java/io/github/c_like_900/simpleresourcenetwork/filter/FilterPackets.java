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
    private static final int UUID_TEXT_LENGTH = 36;
    private static final int CONTROLLER_KEY_MAX_LENGTH = 192;
    private static final int MESSAGE_MAX_LENGTH = 256;

    private FilterPackets() {}

    public record Snapshot(
            int containerId, String controllerKey, int revision, List<TerminalFilter> filters, String message)
            implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "filter_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.containerId);
                            buffer.writeUtf(payload.controllerKey, CONTROLLER_KEY_MAX_LENGTH);
                            buffer.writeVarInt(payload.revision);
                            buffer.writeVarInt(payload.filters.size());
                            payload.filters.forEach(filter -> writeFilter(buffer, filter));
                            buffer.writeUtf(payload.message, MESSAGE_MAX_LENGTH);
                        },
                        buffer -> {
                            int menuId = buffer.readVarInt();
                            String controllerKey = buffer.readUtf(CONTROLLER_KEY_MAX_LENGTH);
                            int revision = buffer.readVarInt();
                            int count = boundedCount(buffer, TerminalFilter.MAX_FILTERS);
                            List<TerminalFilter> filters = new ArrayList<>(count);
                            for (int i = 0; i < count; i++) {
                                filters.add(readFilter(buffer));
                            }
                            return new Snapshot(
                                    menuId,
                                    controllerKey,
                                    revision,
                                    List.copyOf(filters),
                                    buffer.readUtf(MESSAGE_MAX_LENGTH));
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Edit(
            int containerId, int expectedRevision, int action, String id, TerminalFilter filter, int targetOrder)
            implements CustomPacketPayload {
        public static final int UPSERT = 0, DELETE = 1, MOVE = 2;
        public static final Type<Edit> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "edit_filter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Edit> STREAM_CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.containerId);
                            buffer.writeVarInt(payload.expectedRevision);
                            buffer.writeVarInt(payload.action);
                            buffer.writeUtf(payload.id, UUID_TEXT_LENGTH);
                            buffer.writeBoolean(payload.filter != null);
                            if (payload.filter != null) {
                                writeFilter(buffer, payload.filter);
                            }
                            buffer.writeVarInt(payload.targetOrder);
                        },
                        buffer -> {
                            int menuId = buffer.readVarInt(),
                                    revision = buffer.readVarInt(),
                                    action = buffer.readVarInt();
                            String id = buffer.readUtf(UUID_TEXT_LENGTH);
                            TerminalFilter filter = buffer.readBoolean() ? readFilter(buffer) : null;
                            return new Edit(menuId, revision, action, id, filter, buffer.readVarInt());
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static int boundedCount(RegistryFriendlyByteBuf buffer, int maximumCount) {
        int count = buffer.readVarInt();
        if (count < 0 || count > maximumCount) {
            throw new IllegalArgumentException("Terminal filter list exceeds limit");
        }
        return count;
    }

    private static void writeFilter(RegistryFriendlyByteBuf buffer, TerminalFilter filter) {
        buffer.writeUtf(filter.id(), UUID_TEXT_LENGTH);
        buffer.writeUtf(filter.name(), TerminalFilter.MAX_NAME);
        buffer.writeUtf(filter.icon(), TerminalFilter.MAX_IDENTIFIER);
        buffer.writeVarInt(filter.order());
        buffer.writeVarInt(filter.rules().size());
        for (TerminalFilter.Rule rule : filter.rules()) {
            writeRule(buffer, rule);
        }
        buffer.writeBoolean(filter.expression().isPresent());
        filter.expression().ifPresent(group -> writeGroup(buffer, group));
    }

    private static void writeRule(RegistryFriendlyByteBuf buffer, TerminalFilter.Rule rule) {
        buffer.writeVarInt(rule.type().ordinal());
        buffer.writeUtf(rule.value(), TerminalFilter.MAX_IDENTIFIER);
        buffer.writeBoolean(rule.exclude());
    }

    private static void writeGroup(RegistryFriendlyByteBuf buffer, TerminalFilter.FilterGroup group) {
        buffer.writeBoolean(group.matchAll());
        buffer.writeBoolean(group.exclude());
        buffer.writeVarInt(group.children().size());
        for (TerminalFilter.FilterNode node : group.children()) {
            switch (node) {
                case TerminalFilter.FilterNode.Condition condition -> {
                    buffer.writeByte(0);
                    writeRule(buffer, condition.rule());
                }
                case TerminalFilter.FilterNode.Group nested -> {
                    buffer.writeByte(1);
                    writeGroup(buffer, nested.group());
                }
            }
        }
    }

    private static TerminalFilter readFilter(RegistryFriendlyByteBuf buffer) {
        String id = buffer.readUtf(UUID_TEXT_LENGTH);
        String name = buffer.readUtf(TerminalFilter.MAX_NAME);
        String icon = buffer.readUtf(TerminalFilter.MAX_IDENTIFIER);
        int order = buffer.readVarInt();
        int count = boundedCount(buffer, TerminalFilter.MAX_RULES);
        List<TerminalFilter.Rule> rules = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            rules.add(readRule(buffer));
        }
        if (buffer.readBoolean()) {
            int[] remainingNodes = {TerminalFilter.MAX_RULES};
            TerminalFilter.FilterGroup group = readGroup(buffer, 1, remainingNodes);
            return new TerminalFilter(id, name, icon, order, rules, java.util.Optional.of(group));
        }
        return new TerminalFilter(id, name, icon, order, rules);
    }

    private static TerminalFilter.Rule readRule(RegistryFriendlyByteBuf buffer) {
        int type = boundedCount(buffer, TerminalFilter.RuleType.values().length - 1);
        return new TerminalFilter.Rule(
                TerminalFilter.RuleType.values()[type],
                buffer.readUtf(TerminalFilter.MAX_IDENTIFIER),
                buffer.readBoolean());
    }

    private static TerminalFilter.FilterGroup readGroup(
            RegistryFriendlyByteBuf buffer, int depth, int[] remainingNodes) {
        if (depth > TerminalFilter.MAX_GROUP_DEPTH) {
            throw new IllegalArgumentException("Terminal filter group nesting exceeds limit");
        }
        boolean matchAll = buffer.readBoolean();
        boolean exclude = buffer.readBoolean();
        int count = boundedCount(buffer, TerminalFilter.MAX_RULES);
        List<TerminalFilter.FilterNode> children = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            byte kind = buffer.readByte();
            if (kind == 0) {
                if (--remainingNodes[0] < 0) {
                    throw new IllegalArgumentException("Terminal filter expression exceeds rule limit");
                }
                children.add(new TerminalFilter.FilterNode.Condition(readRule(buffer)));
            } else if (kind == 1) {
                children.add(new TerminalFilter.FilterNode.Group(readGroup(buffer, depth + 1, remainingNodes)));
            } else {
                throw new IllegalArgumentException("Unknown terminal filter node kind: " + kind);
            }
        }
        return new TerminalFilter.FilterGroup(matchAll, exclude, children);
    }
}
