package io.github.c_like_900.simpleresourcenetwork.menu;

/**
 * Responsive geometry shared by controller tree rendering and hit testing. Window width/height expand automatically on
 * larger monitors while preserving a clean compact baseline on smaller viewports.
 */
public final class ControllerLayout {
    public static final int MIN_WIDTH = 414, MIN_HEIGHT = 238;
    public static final int MAX_WIDTH = 860, MAX_HEIGHT = 500;
    // Compatibility defaults for small screens and fixed-size assertions
    public static final int WIDTH = MIN_WIDTH, HEIGHT = MIN_HEIGHT;

    public static final int OUTER_PADDING = 8;
    public static final int HEADER_INSET = 3;
    public static final int HEADER_HEIGHT = 16;
    public static final int TITLE_Y = 7;

    public static final int FILTER_BUTTON_WIDTH = 86, FILTER_BUTTON_HEIGHT = 14;
    public static final int FILTER_BUTTON_Y = 4;
    public static final int CENTER_BUTTON_WIDTH = 46, CENTER_BUTTON_HEIGHT = 14;
    public static final int CENTER_BUTTON_Y = 4;
    public static final int MAP_BUTTON_WIDTH = 68, MAP_BUTTON_HEIGHT = 14;
    public static final int MAP_BUTTON_Y = 4;
    public static final int TELEMETRY_BUTTON_WIDTH = 54, TELEMETRY_BUTTON_HEIGHT = 14;
    public static final int TELEMETRY_BUTTON_Y = 4;

    public static final int STATUS_LABEL_Y = 23;
    public static final int STATUS_LABEL_WIDTH = 94;
    public static final int ENERGY_LABEL_X = 104;
    public static final int ENERGY_LABEL_Y = 23;
    public static final int NETWORK_DETAILS_Y = 33;
    public static final int NETWORK_TOOLTIP_Y = 21;
    public static final int NETWORK_TOOLTIP_HEIGHT = 21;
    public static final int ENERGY_BAR_Y = 43;
    public static final int ENERGY_BAR_HEIGHT = 3;

    public static final int TREE_X = OUTER_PADDING;
    public static final int TREE_Y = 48;

    public static final int MINIMAP_WIDTH = 62;
    public static final int MINIMAP_HEIGHT = 48;
    public static final int MINIMAP_MARGIN = 5;

    // Right-side Inspector Panel (fixed clean width so extra screen space goes directly to the tree map!)
    public static final int DETAIL_Y = TREE_Y;
    public static final int DETAIL_WIDTH = 204;
    public static final int DETAIL_GAP = 4;
    public static final int CLOSE_BUTTON_SIZE = 14;
    public static final int CLOSE_BUTTON_Y = DETAIL_Y + 4;
    public static final int INSPECTOR_ICON_Y = DETAIL_Y + 6;
    public static final int ATTRIBUTE_HEADING_Y = DETAIL_Y + 6;
    public static final int ATTRIBUTE_LEVEL_Y = DETAIL_Y + 16;
    public static final int CURRENT_EFFECT_Y = DETAIL_Y + 30;
    public static final int CURRENT_EFFECT_TOOLTIP_Y = CURRENT_EFFECT_Y - 2;
    public static final int NEXT_EFFECT_Y = DETAIL_Y + 42;
    public static final int NEXT_EFFECT_TOOLTIP_Y = NEXT_EFFECT_Y - 2;
    public static final int EFFECT_DIVIDER_Y = DETAIL_Y + 55;
    public static final int COST_HEADING_Y = DETAIL_Y + 60;
    public static final int COMPLETED_LABEL_Y = DETAIL_Y + 76;
    public static final int LOADING_LABEL_Y = TREE_Y + 12;

    public static final int EFFECT_CAPTION_WIDTH = 40;
    public static final int EFFECT_VALUE_OFFSET = 43;
    public static final int EFFECT_TOOLTIP_HEIGHT = 12;
    public static final int ATTRIBUTE_HEADING_TOOLTIP_HEIGHT = 20;

    public static final int COST_COUNTER_HEADING_WIDTH = 78;
    public static final int COST_COUNTER_HEADING_RESERVED_WIDTH = 80;
    public static final int COST_Y = DETAIL_Y + 72;
    public static final int COST_STEP = 20;
    public static final int COST_HEIGHT = 18;
    public static final int MAX_COST_ROWS = 4;
    public static final int MAX_RESPONSIVE_COST_ROWS = 6;
    public static final int COST_VIEW_HEIGHT = (MAX_COST_ROWS - 1) * COST_STEP + COST_HEIGHT;
    public static final int COST_ICON_X_PADDING = 3;
    public static final int COST_ICON_Y_PADDING = 1;
    public static final int COST_NAME_INSET = 22;
    public static final int COST_COUNTER_WIDTH = 56;
    public static final int COST_COUNTER_RIGHT_PADDING = 4;
    public static final int COST_NAME_RESERVED_WIDTH = COST_NAME_INSET + COST_COUNTER_WIDTH + 6;
    public static final int COST_TEXT_Y_PADDING = 5;
    public static final int PAYMENT_HINT_MIN_Y = DETAIL_Y + 114;

    public static final int HUB_UPGRADE_LIST_Y = DETAIL_Y + 66;
    public static final int HUB_UPGRADE_ROW_STEP = 24;
    public static final int HUB_UPGRADE_ROW_HEIGHT = 21;

    public static final int BUTTON_HEIGHT = 18;
    public static final int SELECTION_MARKER_WIDTH = 2;
    public static final int TOOLTIP_MIN_WIDTH = 80;
    public static final int TOOLTIP_MAX_WIDTH = 300;
    public static final int TOOLTIP_SCREEN_PADDING = 24;

    // Baseline static coordinates (for 414x238 reference)
    public static final int CONTENT_X = detailX(WIDTH) + 6;
    public static final int BUTTON_Y = buttonY(HEIGHT);

    public static int windowWidth(int screenWidth, boolean wireless) {
        int horizontalMargin = wireless ? 46 : 20;
        int available = Math.max(MIN_WIDTH, screenWidth - horizontalMargin);
        return Math.clamp(available, MIN_WIDTH, MAX_WIDTH);
    }

    public static int windowHeight(int screenHeight) {
        int available = Math.max(MIN_HEIGHT, screenHeight - 20);
        return Math.clamp(available, MIN_HEIGHT, MAX_HEIGHT);
    }

    public static int filterButtonX(int windowWidth) {
        return windowWidth - OUTER_PADDING - FILTER_BUTTON_WIDTH;
    }

    public static int centerButtonX(int windowWidth) {
        return filterButtonX(windowWidth) - 4 - CENTER_BUTTON_WIDTH;
    }

    public static int mapButtonX(int windowWidth) {
        return centerButtonX(windowWidth) - 4 - MAP_BUTTON_WIDTH;
    }

    public static int telemetryButtonX(int windowWidth) {
        return mapButtonX(windowWidth) - 4 - TELEMETRY_BUTTON_WIDTH;
    }

    public static int treeHeight(int windowHeight) {
        return windowHeight - TREE_Y - OUTER_PADDING;
    }

    public static int treeWidth(int windowWidth, boolean inspectorOpen) {
        int full = windowWidth - 2 * OUTER_PADDING;
        return inspectorOpen ? Math.max(180, full - DETAIL_WIDTH - DETAIL_GAP) : full;
    }

    public static int detailX(int windowWidth) {
        return windowWidth - OUTER_PADDING - DETAIL_WIDTH;
    }

    public static int contentX(int windowWidth) {
        return detailX(windowWidth) + 6;
    }

    public static int contentWidth() {
        return DETAIL_WIDTH - 12;
    }

    public static int inspectorIconX(int windowWidth) {
        return contentX(windowWidth);
    }

    public static int attributeHeadingX(int windowWidth) {
        return contentX(windowWidth) + 22;
    }

    public static int closeButtonX(int windowWidth) {
        return detailX(windowWidth) + DETAIL_WIDTH - 4 - CLOSE_BUTTON_SIZE;
    }

    public static int closeButtonY() {
        return CLOSE_BUTTON_Y;
    }

    public static int buttonY(int windowHeight) {
        return windowHeight - OUTER_PADDING - BUTTON_HEIGHT - 4;
    }

    public static int visibleCostRows(int windowHeight) {
        int available = Math.max(COST_HEIGHT, buttonY(windowHeight) - COST_Y - 6);
        return Math.clamp(available / COST_STEP, MAX_COST_ROWS, MAX_RESPONSIVE_COST_ROWS);
    }

    public static int costViewHeight(int windowHeight) {
        int rows = visibleCostRows(windowHeight);
        return (rows - 1) * COST_STEP + COST_HEIGHT;
    }

    public static int costY(int row) {
        return COST_Y + row * COST_STEP;
    }

    public static int hubUpgradeRowY(int index) {
        return HUB_UPGRADE_LIST_Y + index * HUB_UPGRADE_ROW_STEP;
    }

    private ControllerLayout() {}
}
