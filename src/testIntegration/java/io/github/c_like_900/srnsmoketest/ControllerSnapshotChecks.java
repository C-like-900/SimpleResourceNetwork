package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSnapshotPayload;
import io.netty.buffer.Unpooled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Maximum-size resource quotes round-trip without truncating the final resource or bypassing bounds. */
final class ControllerSnapshotChecks {
    private static final int RESOURCE_COUNT = 9;
    private static final int WIRE_BUDGET_BYTES = 32_768;
    private final ServerLevel level;
    private int checks;

    private ControllerSnapshotChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new ControllerSnapshotChecks(level);
        suite.controllerCodec();
        suite.terminalCodec();
        suite.rejectControllerCount(-1);
        suite.rejectControllerCount(10);
        suite.rejectTerminalCount(-1);
        suite.rejectTerminalCount(10);
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Upgrade snapshot: " + message);
        }
    }

    private RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
    }

    private List<DevelopmentView.Cost> controllerCosts() {
        List<DevelopmentView.Cost> costs = new ArrayList<>();
        for (int index = 0; index < RESOURCE_COUNT; index++) {
            costs.add(new DevelopmentView.Cost(new ItemStack(Items.IRON_INGOT), 100 + index, 200 + index));
        }
        return List.copyOf(costs);
    }

    private void controllerCodec() {
        List<DevelopmentView> views = new ArrayList<>();
        for (int index = 0; index < DevelopmentAttribute.COUNT; index++) {
            views.add(new DevelopmentView(0, 5, "Сейчас", "После", controllerCosts(), true, "Доступно"));
        }
        List<Integer> hubCounts = new ArrayList<>();
        for (int index = 0; index < UpgradeDeviceHub.COUNT; index++) {
            hubCounts.add(index == 0 ? 1 : index % 5);
        }
        var source = new ControllerSnapshotPayload(94, 1, 2, 3, 4, 1, views, hubCounts, "Тест");
        var buffer = buffer();
        try {
            ControllerSnapshotPayload.STREAM_CODEC.encode(buffer, source);
            check(buffer.readableBytes() < WIRE_BUDGET_BYTES, "all controller branches with nine costs fit 32 KiB");
            var restored = ControllerSnapshotPayload.STREAM_CODEC.decode(buffer);
            check(restored.attributes().size() == DevelopmentAttribute.COUNT, "every branch survives round-trip");
            check(restored.hubCounts().equals(hubCounts), "all device hub counts survive round-trip");
            for (var view : restored.attributes()) {
                check(view.costs().size() == RESOURCE_COUNT, "all nine controller costs survive round-trip");
                var last = view.costs().getLast();
                check(
                        last.required() == 108 && last.available() == 208 && last.item().is(Items.IRON_INGOT),
                        "ninth controller resource retains exact item and amounts");
            }
            check(!buffer.isReadable(), "controller decoder consumes the entire quote");
        } finally {
            buffer.release();
        }
    }

    private void terminalCodec() {
        List<TerminalSnapshotPayload.Quote> quotes = new ArrayList<>();
        var costs =
                controllerCosts().stream()
                        .map(cost -> new TerminalSnapshotPayload.Cost(cost.item(), cost.required(), cost.available()))
                        .toList();
        for (var upgrade : TerminalUpgrade.values()) {
            for (int stage = 1; stage <= upgrade.maxLevel(); stage++) {
                quotes.add(new TerminalSnapshotPayload.Quote(upgrade.ordinal(), stage, costs));
            }
        }
        var source =
                new TerminalSnapshotPayload(
                        95, 1, true, TerminalData.FRESH, true, true, true, quotes, "Тест", "Доступно");
        var buffer = buffer();
        try {
            TerminalSnapshotPayload.write(buffer, source);
            check(buffer.readableBytes() < WIRE_BUDGET_BYTES, "all six terminal quotes with nine costs fit 32 KiB");
            var restored = TerminalSnapshotPayload.read(buffer);
            check(
                    restored.freeUpgrades() && restored.quotes().size() == 6,
                    "creative mode preserves all six priced terminal stages");
            for (var quote : restored.quotes()) {
                check(
                        quote.costs().size() == RESOURCE_COUNT
                                && quote.costs().getLast().needed() == 108
                                && quote.costs().getLast().available() == 208,
                        "ninth terminal resource retains exact amounts");
            }
            check(!buffer.isReadable(), "terminal decoder consumes the entire quote");
        } finally {
            buffer.release();
        }
    }

    private void rejectControllerCount(int count) {
        var buffer = buffer();
        try {
            for (int value = 0; value < 6; value++) {
                buffer.writeVarInt(0);
            }
            buffer.writeVarInt(DevelopmentAttribute.COUNT);
            buffer.writeVarInt(0);
            buffer.writeVarInt(5);
            buffer.writeUtf("Сейчас");
            buffer.writeUtf("После");
            buffer.writeVarInt(count);
            try {
                ControllerSnapshotPayload.STREAM_CODEC.decode(buffer);
                throw new AssertionError("Controller accepted invalid resource count " + count);
            } catch (IllegalArgumentException expected) {
                check(true, "controller rejects out-of-bounds count before reading items");
            }
        } finally {
            buffer.release();
        }
    }

    private void rejectTerminalCount(int count) {
        var buffer = buffer();
        try {
            buffer.writeVarInt(95);
            buffer.writeVarInt(0);
            buffer.writeBoolean(true);
            TerminalData.STREAM_CODEC.encode(buffer, TerminalData.FRESH);
            buffer.writeBoolean(true);
            buffer.writeBoolean(true);
            buffer.writeBoolean(false);
            buffer.writeVarInt(1);
            buffer.writeVarInt(0);
            buffer.writeVarInt(1);
            buffer.writeVarInt(count);
            try {
                TerminalSnapshotPayload.read(buffer);
                throw new AssertionError("Terminal accepted invalid resource count " + count);
            } catch (IllegalArgumentException expected) {
                check(true, "terminal rejects out-of-bounds count before reading items");
            }
        } finally {
            buffer.release();
        }
    }
}
