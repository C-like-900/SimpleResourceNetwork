package io.github.c_like_900.simpleresourcenetwork.client.gui;

/** Compact category panel: empty space belongs to the world, not to a full-height sidebar. */
public record TerminalFilterPanelLayout(int rows, boolean paged, int activeY, int searchY, int height) {
    public static final int ROW_HEIGHT = 18;
    public static final int LIST_Y = 19;
    private static final int MAX_VISIBLE_ROWS = 8;
    private static final int LIST_BOTTOM_GAP = 3;
    private static final int PAGE_CONTROLS_HEIGHT = 14;
    private static final int ACTIVE_LABEL_HEIGHT = 10;
    private static final int BOTTOM_PADDING = 5;
    private static final int SEARCH_RESERVED_HEIGHT = 22;
    private static final int SEARCH_LABEL_GAP = 14;
    private static final int SEARCH_BOX_HEIGHT = 16;

    public static TerminalFilterPanelLayout measure(int categoryCount, int maxHeight, boolean withSearch) {
        // The first row always represents "all items", including networks with no categories.
        int totalRows = Math.max(1, categoryCount + 1);
        // Reserve pagination before measuring capacity so page controls never displace a row.
        int reservedHeight =
                LIST_Y
                        + LIST_BOTTOM_GAP
                        + PAGE_CONTROLS_HEIGHT
                        + ACTIVE_LABEL_HEIGHT
                        + BOTTOM_PADDING
                        + (withSearch ? SEARCH_RESERVED_HEIGHT : 0);
        int capacity = Math.max(1, Math.min(MAX_VISIBLE_ROWS, (maxHeight - reservedHeight) / ROW_HEIGHT));
        int visibleRows = Math.min(totalRows, capacity);
        boolean paged = visibleRows < totalRows;
        int activeY = LIST_Y + visibleRows * ROW_HEIGHT + LIST_BOTTOM_GAP + (paged ? PAGE_CONTROLS_HEIGHT : 0);
        int searchY = withSearch ? activeY + SEARCH_LABEL_GAP : -1;
        int height =
                withSearch
                        ? searchY + SEARCH_BOX_HEIGHT + BOTTOM_PADDING
                        : activeY + ACTIVE_LABEL_HEIGHT + BOTTOM_PADDING;
        return new TerminalFilterPanelLayout(visibleRows, paged, activeY, searchY, height);
    }
}
