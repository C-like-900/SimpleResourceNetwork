package io.github.c_like_900.simpleresourcenetwork.monitor;

public final class MonitorTextLayoutTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        int[] rows = {14, 22, 14, 14, 20, 14, 22, 14, 14, 14, 20, 22, 14, 14, 22, 14};
        for (int width = 1; width <= 8; width++) {
            for (int height = 1; height <= 8; height++) {
                var layout = MonitorTextLayout.measure(width, height, rows);
                check(Math.abs(layout.width() * MonitorTextLayout.SCALE - (width - .06f)) < .00001f, "physical width");
                check(
                        Math.abs(layout.height() * MonitorTextLayout.SCALE - (height - .06f)) < .00001f,
                        "physical height");
                check(layout.cells().size() + layout.hidden() == rows.length, "every row shown or counted");
                for (var cell : layout.cells()) {
                    check(cell.x() >= 0 && cell.x() + cell.width() <= layout.width(), "row inside horizontal bounds");
                    check(
                            cell.y() >= 18 && cell.y() + cell.height() <= layout.height() - 4,
                            "row inside vertical bounds");
                    for (var other : layout.cells()) {
                        if (other.row() != cell.row()) {
                            boolean overlaps =
                                    cell.x() < other.x() + other.width()
                                            && cell.x() + cell.width() > other.x()
                                            && cell.y() < other.y() + other.height()
                                            && cell.y() + cell.height() > other.y();
                            check(!overlaps, "rows never overlap");
                        }
                    }
                }
            }
        }
        check(
                MonitorTextLayout.measure(1, 1, new int[] {14, 22, 14, 14}).hidden() == 0,
                "default summary fits a single block");
        check(
                MonitorTextLayout.measure(4, 1, rows).cells().stream().map(MonitorTextLayout.Cell::x).distinct().count()
                        > 1,
                "wide short panels use columns");
        check(MonitorTextLayout.SCALE == 1f / 96f, "font scale is fixed, independent of size and content");
        System.out.println("Monitor fixed text layout: " + checks + " checks passed");
    }
}
