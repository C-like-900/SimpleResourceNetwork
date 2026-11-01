package io.github.c_like_900.simpleresourcenetwork.client.gui;

/** Keeps a terminal's visible rows valid after a category, stock or search update. */
public final class GridViewport {
    private GridViewport() {}

    public static int clampOffset(int requested, int itemCount, int columns, int visibleRows) {
        if (columns < 1 || visibleRows < 1) {
            throw new IllegalArgumentException("Invalid terminal geometry");
        }
        int count = Math.max(0, itemCount);
        int totalRows = count / columns + (count % columns == 0 ? 0 : 1);
        return Math.clamp(requested, 0, Math.max(0, totalRows - visibleRows));
    }
}
