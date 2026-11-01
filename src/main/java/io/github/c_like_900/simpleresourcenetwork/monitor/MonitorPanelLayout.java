package io.github.c_like_900.simpleresourcenetwork.monitor;

import java.util.Collection;
import java.util.Comparator;

/** Pure geometry: U grows to the viewer's right and V grows upwards. */
public final class MonitorPanelLayout {
    public static final int MAX_SIDE = 8;
    public static final int MAX_BLOCKS = MAX_SIDE * MAX_SIDE;

    public record Cell(int u, int v) {}

    public record Rectangle(Cell anchor, int width, int height, boolean rectangular) {}

    private MonitorPanelLayout() {}

    public static Rectangle measure(Collection<Cell> cells) {
        if (cells.isEmpty()) {
            throw new IllegalArgumentException("A monitor panel cannot be empty");
        }
        int minU = cells.stream().mapToInt(Cell::u).min().orElseThrow();
        int maxU = cells.stream().mapToInt(Cell::u).max().orElseThrow();
        int minV = cells.stream().mapToInt(Cell::v).min().orElseThrow();
        int maxV = cells.stream().mapToInt(Cell::v).max().orElseThrow();
        int width = maxU - minU + 1;
        int height = maxV - minV + 1;
        boolean full =
                width <= MAX_SIDE && height <= MAX_SIDE && cells.stream().distinct().count() == (long) width * height;
        Cell anchor =
                full
                        ? new Cell(minU, maxV)
                        : cells.stream()
                                .min(Comparator.comparingInt(Cell::v).reversed().thenComparingInt(Cell::u))
                                .orElseThrow();
        return new Rectangle(anchor, full ? width : 1, full ? height : 1, full);
    }
}
