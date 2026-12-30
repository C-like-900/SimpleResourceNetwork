package io.github.c_like_900.simpleresourcenetwork.monitor;

import java.util.ArrayList;
import java.util.List;

/** Fixed physical text size: added blocks add canvas space, never enlarge glyphs. */
public final class MonitorTextLayout {
    public static final float PIXELS_PER_BLOCK = 96f;
    public static final float SCALE = 1f / PIXELS_PER_BLOCK;
    private static final float HEADER = 18f, BORDER = 4f, COLUMN_GAP = 6f;
    private static final float MIN_COLUMN_WIDTH = 160f;

    public record Cell(int row, float x, float y, float width, float height) {}

    public record Layout(float width, float height, List<Cell> cells, int hidden, float footerX, float footerWidth) {
        public Layout {
            cells = List.copyOf(cells);
        }
    }

    private MonitorTextLayout() {}

    public static Layout measure(int blocksWide, int blocksHigh, int[] rowHeights) {
        return measure(blocksWide, blocksHigh, rowHeights, 100);
    }

    public static float scale(int percent) {
        if (percent < 50 || percent > 300) {
            throw new IllegalArgumentException("Invalid text scale");
        }
        return SCALE * percent / 100f;
    }

    public static int rowHeight(int style) {
        return switch (style) {
            case MonitorSettings.GRAPH -> 32;
            case MonitorSettings.BAR -> 22;
            case MonitorSettings.ICON -> 20;
            default -> 14;
        };
    }

    public static int rowHeight(int style, boolean interactiveButton) {
        return interactiveButton ? 20 : rowHeight(style);
    }

    public static Layout measure(int blocksWide, int blocksHigh, int[] rowHeights, int percent) {
        if (blocksWide < 1 || blocksWide > 8 || blocksHigh < 1 || blocksHigh > 8) {
            throw new IllegalArgumentException("Monitor dimensions must be 1..8");
        }
        float width = (blocksWide - .06f) / scale(percent);
        float height = (blocksHigh - .06f) / scale(percent);
        float bodyHeight = height - HEADER - BORDER;
        int totalHeight = 0;
        for (int rowHeight : rowHeights) {
            if (rowHeight < 1 || rowHeight > 64) {
                throw new IllegalArgumentException("Invalid monitor row height");
            }
            totalHeight += rowHeight;
        }
        int possibleColumns = Math.max(1, (int) ((width - BORDER * 2 + COLUMN_GAP) / (MIN_COLUMN_WIDTH + COLUMN_GAP)));
        int columns = Math.min(possibleColumns, Math.max(1, (int) Math.ceil(totalHeight / bodyHeight)));
        float columnWidth = (width - BORDER * 2 - (columns - 1) * COLUMN_GAP) / columns;
        List<Cell> cells = new ArrayList<>();
        int column = 0;
        float y = HEADER;
        for (int index = 0; index < rowHeights.length; index++) {
            if (y + rowHeights[index] > height - BORDER) {
                column++;
                y = HEADER;
            }
            if (column >= columns) {
                break;
            }
            cells.add(new Cell(index, BORDER + column * (columnWidth + COLUMN_GAP), y, columnWidth, rowHeights[index]));
            y += rowHeights[index];
        }
        if (cells.size() < rowHeights.length) {
            // Leave a real footer rather than silently drawing beyond a short panel.
            while (!cells.isEmpty() && cells.getLast().y() + cells.getLast().height() > height - 16f) {
                cells.removeLast();
            }
        }
        return new Layout(
                width,
                height,
                cells,
                rowHeights.length - cells.size(),
                BORDER + (columns - 1) * (columnWidth + COLUMN_GAP),
                columnWidth);
    }
}
