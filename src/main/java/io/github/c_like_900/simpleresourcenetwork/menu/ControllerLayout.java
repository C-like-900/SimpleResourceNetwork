package io.github.c_like_900.simpleresourcenetwork.menu;

/** Pixel geometry shared by controller tree rendering and hit testing. Coordinates are menu-relative. */
public final class ControllerLayout {
    public static final int WIDTH = 414, HEIGHT = 238;
    public static final int OUTER_PADDING = 8;
    public static final int HEADER_INSET = 3;
    public static final int HEADER_HEIGHT = 16;
    public static final int TITLE_Y = 7;

    public static final int FILTER_BUTTON_WIDTH = 86, FILTER_BUTTON_HEIGHT = 14;
    public static final int FILTER_BUTTON_X = WIDTH - OUTER_PADDING - FILTER_BUTTON_WIDTH;
    public static final int FILTER_BUTTON_Y = 4;
    public static final int CENTER_BUTTON_WIDTH = 46, CENTER_BUTTON_HEIGHT = 14;
    public static final int CENTER_BUTTON_X = FILTER_BUTTON_X - 4 - CENTER_BUTTON_WIDTH;
    public static final int CENTER_BUTTON_Y = 4;

    public static final int STATUS_LABEL_Y = 23;
    public static final int STATUS_LABEL_WIDTH = 94;
    public static final int ENERGY_LABEL_X = 104;
    public static final int ENERGY_LABEL_Y = 23;
    public static final int ENERGY_LABEL_WIDTH = 200;
    public static final int NETWORK_DETAILS_Y = 33;
    public static final int NETWORK_TOOLTIP_Y = 21;
    public static final int NETWORK_TOOLTIP_HEIGHT = 21;
    public static final int ENERGY_BAR_Y = 43;
    public static final int ENERGY_BAR_HEIGHT = 3;

    // Unified pannable upgrade tree viewport
    public static final int TREE_X = OUTER_PADDING;
    public static final int TREE_Y = 48;
    public static final int TREE_FULL_WIDTH = WIDTH - 2 * OUTER_PADDING;
    public static final int TREE_SPLIT_WIDTH = 198;
    public static final int TREE_HEIGHT = 182;

    // Minimap inside the bottom-left corner of the tree viewport
    public static final int MINIMAP_WIDTH = 54;
    public static final int MINIMAP_HEIGHT = 40;
    public static final int MINIMAP_MARGIN = 5;

    // Right-side Upgrade Inspector panel (shown when a tree node is selected)
    public static final int DETAIL_X = TREE_X + TREE_SPLIT_WIDTH + 4;
    public static final int DETAIL_Y = TREE_Y;
    public static final int DETAIL_WIDTH = WIDTH - OUTER_PADDING - DETAIL_X;
    public static final int DETAIL_HEIGHT = TREE_HEIGHT;
    public static final int CONTENT_X = DETAIL_X + 6;
    public static final int CONTENT_WIDTH = DETAIL_WIDTH - 12;

    public static final int CLOSE_BUTTON_SIZE = 14;
    public static final int CLOSE_BUTTON_X = DETAIL_X + DETAIL_WIDTH - 4 - CLOSE_BUTTON_SIZE;
    public static final int CLOSE_BUTTON_Y = DETAIL_Y + 4;

    public static final int INSPECTOR_ICON_X = CONTENT_X;
    public static final int INSPECTOR_ICON_Y = DETAIL_Y + 4;
    public static final int ATTRIBUTE_HEADING_X = CONTENT_X + 20;
    public static final int ATTRIBUTE_HEADING_Y = DETAIL_Y + 5;
    public static final int ATTRIBUTE_LEVEL_Y = DETAIL_Y + 14;
    public static final int ATTRIBUTE_HEADING_TOOLTIP_HEIGHT = 20;

    public static final int CURRENT_EFFECT_Y = 75;
    public static final int NEXT_EFFECT_Y = 89;
    public static final int EFFECT_CAPTION_WIDTH = 40;
    public static final int EFFECT_VALUE_OFFSET = 43;
    public static final int CURRENT_EFFECT_TOOLTIP_Y = 73;
    public static final int NEXT_EFFECT_TOOLTIP_Y = 87;
    public static final int EFFECT_TOOLTIP_HEIGHT = 12;
    public static final int EFFECT_DIVIDER_Y = 102;

    public static final int COST_HEADING_Y = 108;
    public static final int COST_COUNTER_HEADING_WIDTH = 78;
    public static final int COST_COUNTER_HEADING_RESERVED_WIDTH = 80;
    public static final int COST_Y = 120;
    public static final int COST_STEP = 20;
    public static final int COST_HEIGHT = 18;
    public static final int MAX_COST_ROWS = 4;
    public static final int COST_VIEW_HEIGHT = (MAX_COST_ROWS - 1) * COST_STEP + COST_HEIGHT;
    public static final int COST_ICON_X_PADDING = 3;
    public static final int COST_ICON_Y_PADDING = 1;
    public static final int COST_NAME_INSET = 22;
    public static final int COST_COUNTER_WIDTH = 56;
    public static final int COST_COUNTER_RIGHT_PADDING = 4;
    public static final int COST_NAME_RESERVED_WIDTH = COST_NAME_INSET + COST_COUNTER_WIDTH + 6;
    public static final int COST_TEXT_Y_PADDING = 5;
    public static final int COMPLETED_LABEL_Y = 124;
    public static final int PAYMENT_HINT_MIN_Y = 182;

    public static final int BUTTON_Y = 208;
    public static final int BUTTON_HEIGHT = 18;
    public static final int SELECTION_MARKER_WIDTH = 2;
    public static final int LOADING_LABEL_Y = 128;

    public static final int TOOLTIP_MIN_WIDTH = 80;
    public static final int TOOLTIP_MAX_WIDTH = 300;
    public static final int TOOLTIP_SCREEN_PADDING = 24;

    public static int costY(int row) {
        return COST_Y + row * COST_STEP;
    }

    public static int treeWidth(boolean inspectorOpen) {
        return inspectorOpen ? TREE_SPLIT_WIDTH : TREE_FULL_WIDTH;
    }

    private ControllerLayout() {}
}
