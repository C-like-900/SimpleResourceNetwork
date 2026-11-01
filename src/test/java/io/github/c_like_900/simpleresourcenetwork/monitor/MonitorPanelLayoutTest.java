package io.github.c_like_900.simpleresourcenetwork.monitor;

import java.util.HashSet;
import java.util.Set;

/** Executable geometry regressions, independent of a running Minecraft client. */
public final class MonitorPanelLayoutTest {
    public static void main(String[] args) {
        var single = MonitorPanelLayout.measure(Set.of(new MonitorPanelLayout.Cell(-2, 20)));
        check(single.rectangular() && single.width() == 1 && single.height() == 1, "single monitor");
        Set<MonitorPanelLayout.Cell> cells = new HashSet<>();
        for (int column = -3; column < 1; column++) {
            for (int row = 5; row < 8; row++) {
                cells.add(new MonitorPanelLayout.Cell(column, row));
            }
        }
        var rectangle = MonitorPanelLayout.measure(cells);
        check(
                rectangle.rectangular()
                        && rectangle.width() == 4
                        && rectangle.height() == 3
                        && rectangle.anchor().equals(new MonitorPanelLayout.Cell(-3, 7)),
                "4x3 orientation and anchor");
        cells.remove(new MonitorPanelLayout.Cell(-1, 6));
        check(!MonitorPanelLayout.measure(cells).rectangular(), "hole must not create a repeated screen");
        cells.remove(new MonitorPanelLayout.Cell(-3, 7));
        check(
                cells.contains(MonitorPanelLayout.measure(cells).anchor()),
                "irregular panel anchor is an existing block");
        Set<MonitorPanelLayout.Cell> strip = new HashSet<>();
        for (int column = 0; column < 9; column++) {
            strip.add(new MonitorPanelLayout.Cell(column, 0));
        }
        check(!MonitorPanelLayout.measure(strip).rectangular(), "oversize panel is bounded");
        for (int column = 0; column < 8; column++) {
            for (int row = 0; row < 8; row++) {
                strip.add(new MonitorPanelLayout.Cell(column, row));
            }
        }
        strip.remove(new MonitorPanelLayout.Cell(8, 0));
        check(MonitorPanelLayout.measure(strip).rectangular(), "maximum 8x8 panel");
        System.out.println("Monitor geometry: single, rectangle, hole, irregular anchor, limit and maximum passed.");
    }

    private static void check(boolean value, String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }
}
