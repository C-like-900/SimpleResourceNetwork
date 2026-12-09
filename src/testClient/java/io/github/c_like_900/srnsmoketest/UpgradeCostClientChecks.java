package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.client.ControllerScreen;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.client.TerminalSettingsScreen;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSnapshotPayload;
import io.netty.buffer.Unpooled;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Exercises viewport input without adding screen transitions or changing the screenshot sequence. */
final class UpgradeCostClientChecks {
    private static final int RESOURCE_COUNT = 9;
    private int checks;

    static int run(ControllerScreen screen) {
        var suite = new UpgradeCostClientChecks();
        suite.controller(screen);
        suite.terminal();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Upgrade cost viewport: " + message);
        }
    }

    private Object field(Object target, String name) {
        try {
            var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private void field(Object target, String name, Object value) {
        try {
            var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private List<DevelopmentView.Cost> costs() {
        List<DevelopmentView.Cost> costs = new ArrayList<>();
        for (int index = 0; index < RESOURCE_COUNT; index++) {
            costs.add(new DevelopmentView.Cost(new ItemStack(Items.DIAMOND), index + 1, 0));
        }
        return List.copyOf(costs);
    }

    private ControllerSnapshotPayload snapshot(ControllerSnapshotPayload original, int level, int count) {
        List<DevelopmentView> views = new ArrayList<>(original.attributes());
        int index = DevelopmentAttribute.CRAFTING_SPEED.ordinal();
        var view = views.get(index);
        views.set(
                index,
                new DevelopmentView(
                        level, 5, view.currentEffect(), view.nextEffect(), costs().subList(0, count), true, "Тест"));
        return new ControllerSnapshotPayload(
                original.containerId(),
                original.energy(),
                original.capacity(),
                original.drain(),
                original.nodes(),
                original.status(),
                views,
                original.hubCounts(),
                original.message());
    }

    private void controller(ControllerScreen screen) {
        var original = screen.getMenu().getSnapshot();
        var selection = field(screen, "selected");
        int winW = screen.getImageWidth();
        int winH = screen.getImageHeight();
        int visibleRows = ControllerLayout.visibleCostRows(winH);
        int maxOffset = RESOURCE_COUNT - visibleRows;
        double left = screen.getLeftPos();
        double top = screen.getTopPos();
        double x = left + ControllerLayout.contentX(winW) + 8;
        double y = top + ControllerLayout.COST_Y + 8;
        try {
            field(screen, "selected", DevelopmentAttribute.CRAFTING_SPEED);
            screen.getMenu().applySnapshot(snapshot(original, 0, RESOURCE_COUNT));
            for (int index = 0; index < 20; index++) {
                screen.mouseScrolled(x, y, 0, -1);
            }
            check(
                    (int) field(screen, "costOffset") == maxOffset,
                    "controller reaches ninth resource and clamps at last visible rows");
            screen.mouseScrolled(x, top + ControllerLayout.buttonY(winH) + 4, 0, 1);
            check((int) field(screen, "costOffset") == maxOffset, "wheel over purchase button preserves cost position");
            screen.mouseScrolled(x, y, 0, 1);
            check(
                    (int) field(screen, "costOffset") == maxOffset - 1,
                    "reversing wheel direction returns toward first resource");
            var updated = screen.getMenu().getSnapshot();
            var views = new ArrayList<>(updated.attributes());
            var view = views.get(DevelopmentAttribute.CRAFTING_SPEED.ordinal());
            views.set(
                    DevelopmentAttribute.CRAFTING_SPEED.ordinal(),
                    new DevelopmentView(
                            view.level(),
                            view.maximum(),
                            view.currentEffect(),
                            view.nextEffect(),
                            view.costs().stream()
                                    .map(cost -> new DevelopmentView.Cost(cost.item(), cost.required(), 99))
                                    .toList(),
                            view.affordable(),
                            view.availability()));
            screen.getMenu()
                    .applySnapshot(
                            new ControllerSnapshotPayload(
                                    updated.containerId(),
                                    updated.energy(),
                                    updated.capacity(),
                                    updated.drain(),
                                    updated.nodes(),
                                    updated.status(),
                                    views,
                                    updated.hubCounts(),
                                    updated.message()));
            screen.mouseScrolled(x, y, 0, 0);
            check(
                    (int) field(screen, "costOffset") == maxOffset - 1,
                    "inventory count updates preserve controller scroll position");
            field(screen, "selected", DevelopmentAttribute.PATTERN_CAPACITY);
            screen.mouseScrolled(x, y, 0, 0);
            check((int) field(screen, "costOffset") == 0, "selecting another branch resets controller costs");
            field(screen, "selected", DevelopmentAttribute.CRAFTING_SPEED);
            screen.mouseScrolled(x, y, 0, -1);
            screen.getMenu().applySnapshot(snapshot(original, 1, RESOURCE_COUNT));
            screen.mouseScrolled(x, y, 0, 0);
            check((int) field(screen, "costOffset") == 0, "purchased level resets controller costs");
            screen.mouseScrolled(x, y, 0, -1);
            screen.getMenu().applySnapshot(snapshot(original, 1, 3));
            screen.mouseScrolled(x, y, 0, 0);
            check((int) field(screen, "costOffset") == 0, "shrinking server quote resets controller costs");
            check(
                    ControllerLayout.COST_Y + ControllerLayout.costViewHeight(winH) <= ControllerLayout.buttonY(winH),
                    "controller resource viewport ends before purchase button");
        } finally {
            screen.getMenu().applySnapshot(original);
            field(screen, "selected", selection);
            screen.mouseScrolled(x, y, 0, 0);
        }
    }

    private TerminalSnapshotPayload terminalSnapshot(int revision) {
        return terminalSnapshot(revision, 0);
    }

    private TerminalSnapshotPayload terminalSnapshot(int revision, int available) {
        var costs =
                costs().stream()
                        .map(cost -> new TerminalSnapshotPayload.Cost(cost.item(), cost.required(), available))
                        .toList();
        return new TerminalSnapshotPayload(
                198,
                0,
                true,
                new TerminalData(0, 0, 0, 0, revision, false, List.of()),
                false,
                false,
                true,
                List.of(new TerminalSnapshotPayload.Quote(TerminalUpgrade.QUANTUM.ordinal(), 3, costs)),
                "",
                "");
    }

    private void terminal() {
        var minecraft = Minecraft.getInstance();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), minecraft.level.registryAccess());
        try {
            buffer.writeBoolean(false);
            buffer.writeBoolean(false);
            TerminalSnapshotPayload.write(buffer, terminalSnapshot(0));
            var menu = new TerminalSettingsMenu(198, minecraft.player.getInventory(), buffer);
            var screen = new TerminalSettingsScreen(menu, minecraft.player.getInventory(), Component.empty());
            field(screen, "selectedUpgrade", TerminalUpgrade.QUANTUM);
            field(screen, "selectedLevel", 3);
            // Before init the menu origin is zero, so the actual wheel hit test is still exercised.
            for (int index = 0; index < 20; index++) {
                screen.mouseScrolled(140, 180, 0, -1);
            }
            check(
                    (int) field(screen, "costOffset") == 7,
                    "creative terminal reaches eighth and ninth priced resources");
            screen.mouseScrolled(280, 185, 0, 1);
            check((int) field(screen, "costOffset") == 7, "terminal wheel outside price leaves viewport unchanged");
            screen.mouseScrolled(140, 180, 0, 1);
            check((int) field(screen, "costOffset") == 6, "terminal wheel reverses direction");
            menu.receive(terminalSnapshot(0, 99));
            screen.mouseScrolled(140, 180, 0, 1);
            check((int) field(screen, "costOffset") == 5, "inventory count updates preserve terminal scroll position");
            field(screen, "selectedLevel", 2);
            screen.mouseScrolled(140, 180, 0, 1);
            check((int) field(screen, "costOffset") == 0, "selecting terminal stage resets price viewport");
            field(screen, "selectedLevel", 3);
            for (int index = 0; index < 4; index++) {
                screen.mouseScrolled(140, 180, 0, -1);
            }
            menu.receive(terminalSnapshot(1));
            screen.mouseScrolled(140, 180, 0, 1);
            check((int) field(screen, "costOffset") == 0, "terminal state revision resets price viewport");
            for (int index = 0; index < 20; index++) {
                screen.mouseScrolled(140, 180, 0, 1);
            }
            check((int) field(screen, "costOffset") == 0, "terminal scrolling clamps before first resource");
        } finally {
            buffer.release();
        }
    }
}
