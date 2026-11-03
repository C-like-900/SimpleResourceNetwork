package io.github.c_like_900.simpleresourcenetwork.terminal.menu;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Bounded server quotes expose every branch stage and a readable reason when quantum exchange cannot run. */
public record TerminalSnapshotPayload(
        int containerId,
        int request,
        boolean accepted,
        TerminalData data,
        boolean bound,
        boolean accessible,
        boolean freeUpgrades,
        List<Quote> quotes,
        String message,
        String quantumStatus)
        implements CustomPacketPayload {
    public record Cost(ItemStack item, int needed, int available) {}

    public record Quote(int upgrade, int nextLevel, List<Cost> costs) {
        public Quote {
            boundedCount(costs.size(), TerminalConfig.MAX_UPGRADE_COST_ENTRIES);
            costs = List.copyOf(costs);
        }
    }

    public static final Type<TerminalSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "terminal_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalSnapshotPayload> STREAM_CODEC =
            StreamCodec.of(TerminalSnapshotPayload::write, TerminalSnapshotPayload::read);

    public static void write(RegistryFriendlyByteBuf buffer, TerminalSnapshotPayload payload) {
        buffer.writeVarInt(payload.containerId());
        buffer.writeVarInt(payload.request());
        buffer.writeBoolean(payload.accepted());
        TerminalData.STREAM_CODEC.encode(buffer, payload.data());
        buffer.writeBoolean(payload.bound());
        buffer.writeBoolean(payload.accessible());
        buffer.writeBoolean(payload.freeUpgrades());
        buffer.writeVarInt(payload.quotes().size());
        for (Quote quote : payload.quotes()) {
            buffer.writeVarInt(quote.upgrade());
            buffer.writeVarInt(quote.nextLevel());
            buffer.writeVarInt(quote.costs().size());
            for (Cost cost : quote.costs()) {
                ItemStack.STREAM_CODEC.encode(buffer, cost.item());
                buffer.writeVarInt(cost.needed());
                buffer.writeVarInt(cost.available());
            }
        }
        buffer.writeUtf(payload.message(), 256);
        buffer.writeUtf(payload.quantumStatus(), 256);
    }

    public static TerminalSnapshotPayload read(RegistryFriendlyByteBuf buffer) {
        int id = buffer.readVarInt();
        int request = buffer.readVarInt();
        boolean accepted = buffer.readBoolean();
        TerminalData data = TerminalData.STREAM_CODEC.decode(buffer);
        boolean bound = buffer.readBoolean();
        boolean accessible = buffer.readBoolean();
        boolean freeUpgrades = buffer.readBoolean();
        int quoteCount = boundedCount(buffer.readVarInt(), 6);
        List<Quote> quotes = new ArrayList<>();
        for (int i = 0; i < quoteCount; i++) {
            int upgrade = boundedCount(buffer.readVarInt(), 3);
            int nextLevel = boundedCount(buffer.readVarInt(), 3);
            int costCount = boundedCount(buffer.readVarInt(), TerminalConfig.MAX_UPGRADE_COST_ENTRIES);
            List<Cost> costs = new ArrayList<>();
            for (int j = 0; j < costCount; j++) {
                ItemStack item = ItemStack.STREAM_CODEC.decode(buffer);
                int needed = boundedCount(buffer.readVarInt(), 1_000_000);
                int available = boundedCount(buffer.readVarInt(), Integer.MAX_VALUE);
                costs.add(new Cost(item, needed, available));
            }
            quotes.add(new Quote(upgrade, nextLevel, List.copyOf(costs)));
        }
        return new TerminalSnapshotPayload(
                id,
                request,
                accepted,
                data,
                bound,
                accessible,
                freeUpgrades,
                List.copyOf(quotes),
                buffer.readUtf(256),
                buffer.readUtf(256));
    }

    private static int boundedCount(int value, int maximum) {
        if (value < 0 || value > maximum) {
            throw new IllegalArgumentException("Invalid terminal snapshot count");
        }
        return value;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
