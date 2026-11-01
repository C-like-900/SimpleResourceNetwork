package io.github.c_like_900.simpleresourcenetwork.client.gui;

/** Compact category panel: empty space belongs to the world, not to a full-height sidebar. */
public record TerminalFilterPanelLayout(int rows, boolean paged, int activeY, int searchY, int height) {
    public static TerminalFilterPanelLayout measure(int categoryCount, int maxHeight, boolean search) {
        int total = Math.max(1, categoryCount + 1);
        int reserved = 19 + 3 + 14 + 10 + 5 + (search ? 22 : 0);
        int capacity = Math.max(1, Math.min(8, (maxHeight - reserved) / 18));
        int rows = Math.min(total, capacity);
        boolean paged = rows < total;
        int activeY = 19 + rows * 18 + 3 + (paged ? 14 : 0);
        int searchY = search ? activeY + 14 : -1;
        int height = search ? searchY + 16 + 5 : activeY + 10 + 5;
        return new TerminalFilterPanelLayout(rows, paged, activeY, searchY, height);
    }
}
