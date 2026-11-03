package io.github.c_like_900.simpleresourcenetwork.menu;

/** Pixel geometry shared by controller rendering and hit testing. Coordinates are menu-relative. */
public final class ControllerLayout {
    public static final int WIDTH = 414, HEIGHT = 238;
    public static final int NAV_X = 8, NAV_Y = 54, NAV_WIDTH = 100, NAV_STEP = 24, NAV_HEIGHT = 22;
    public static final int NAV_VISIBLE_ROWS = 7;
    public static final int NAV_VIEW_HEIGHT = (NAV_VISIBLE_ROWS - 1) * NAV_STEP + NAV_HEIGHT;
    public static final int NAV_ROW_WIDTH = NAV_WIDTH - 9;
    public static final int NAV_SCROLL_X = NAV_X + NAV_WIDTH - 5, NAV_SCROLL_WIDTH = 5;
    public static final int NAV_COUNTER_Y = 225;
    public static final int FILTER_BUTTON_WIDTH = 96, FILTER_BUTTON_HEIGHT = 14;
    public static final int FILTER_BUTTON_X = WIDTH - 8 - FILTER_BUTTON_WIDTH, FILTER_BUTTON_Y = 4;
    public static final int DETAIL_X = 116, DETAIL_Y = 52, DETAIL_WIDTH = 290;
    public static final int CONTENT_X = 124, CONTENT_WIDTH = 274;
    public static final int COST_Y = 123, COST_STEP = 20, COST_HEIGHT = 18;
    public static final int BUTTON_Y = 210, BUTTON_HEIGHT = 18;

    public static final int OUTER_PADDING = 8;
    public static final int HEADER_INSET = 3;
    public static final int HEADER_HEIGHT = 16;
    public static final int TITLE_Y = 7;
    public static final int ENERGY_BAR_Y = 45;
    public static final int ENERGY_BAR_HEIGHT = 3;
    public static final int STATUS_LABEL_Y = 25;
    public static final int STATUS_LABEL_WIDTH = 105;
    public static final int ENERGY_LABEL_Y = 24;
    public static final int NETWORK_DETAILS_Y = 36;
    public static final int NETWORK_TOOLTIP_Y = 21;
    public static final int NETWORK_TOOLTIP_HEIGHT = 23;
    public static final int DETAIL_HEIGHT = 180;
    public static final int DETAIL_HEADER_Y = 55;
    public static final int BACK_BUTTON_WIDTH = 54;
    public static final int BACK_BUTTON_HEIGHT = 16;
    public static final int BACK_BUTTON_GAP = 7;
    public static final int GROUP_HEADING_Y = 59;
    public static final int ATTRIBUTE_HEADING_Y = 60;
    public static final int ATTRIBUTE_HEADING_TOOLTIP_HEIGHT = 17;
    public static final int ATTRIBUTE_HEADING_TOOLTIP_GAP = 2;
    public static final int LOADING_LABEL_Y = 80;
    public static final int CURRENT_EFFECT_Y = 79;
    public static final int NEXT_EFFECT_Y = 94;
    public static final int EFFECT_CAPTION_WIDTH = 46;
    public static final int EFFECT_VALUE_OFFSET = 50;
    public static final int CURRENT_EFFECT_TOOLTIP_Y = 77;
    public static final int NEXT_EFFECT_TOOLTIP_Y = 92;
    public static final int EFFECT_TOOLTIP_HEIGHT = 12;
    public static final int EFFECT_DIVIDER_Y = 105;
    public static final int COST_HEADING_Y = 111;
    public static final int COST_COUNTER_HEADING_WIDTH = 98;
    public static final int COST_COUNTER_HEADING_RESERVED_WIDTH = 100;
    public static final int COST_NAME_RESERVED_WIDTH = 109;
    public static final int COST_NAME_INSET = 24;
    public static final int COST_COUNTER_WIDTH = 77;
    public static final int COST_COUNTER_RIGHT_PADDING = 5;
    public static final int COST_ICON_X_PADDING = 4;
    public static final int COST_ICON_Y_PADDING = 1;
    public static final int COST_TEXT_Y_PADDING = 5;
    public static final int MAX_COST_ROWS = 4;
    public static final int COST_VIEW_HEIGHT = (MAX_COST_ROWS - 1) * COST_STEP + COST_HEIGHT;
    public static final int COMPLETED_LABEL_Y = 126;
    public static final int PAYMENT_HINT_MIN_Y = 181;
    public static final int OVERVIEW_HINT_Y = 219;
    public static final int TRACK_TEXT_X_PADDING = 7;
    public static final int TRACK_NAME_Y_PADDING = 5;
    public static final int TRACK_EFFECT_Y_PADDING = 17;
    public static final int TRACK_NAME_RESERVED_WIDTH = 53;
    public static final int LEVEL_LINE_MARGIN = 22;
    public static final int LEVEL_FIRST_NODE_X_PADDING = 9;
    public static final int LEVEL_NODE_Y_PADDING = 32;
    public static final int LEVEL_NODE_SIZE = 5;
    public static final int LEVEL_CONNECTOR_X_PADDING = 4;
    public static final int LEVEL_CONNECTOR_Y_PADDING = 35;
    public static final int SELECTION_MARKER_WIDTH = 2;
    public static final int NAV_PROGRESS_X_PADDING = 4;
    public static final int NAV_PROGRESS_BOTTOM_PADDING = 2;
    public static final int TOOLTIP_MIN_WIDTH = 80;
    public static final int TOOLTIP_MAX_WIDTH = 300;
    public static final int TOOLTIP_SCREEN_PADDING = 24;

    public static int costY(int row) {
        return COST_Y + row * COST_STEP;
    }

    public static final int TRACK_Y = 74, TRACK_STEP = 47, TRACK_HEIGHT = 43;

    public static int trackY(int row) {
        return TRACK_Y + row * TRACK_STEP;
    }

    public record Track(int x, int y, int width, int height, boolean compact) {}

    public static Track track(int index, int count) {
        if (count > 3) {
            int width = (CONTENT_WIDTH - 8) / 2;
            return new Track(CONTENT_X + (index % 2) * (width + 8), TRACK_Y + (index / 2) * 67, width, 62, true);
        }
        return new Track(CONTENT_X, trackY(index), CONTENT_WIDTH, TRACK_HEIGHT, false);
    }

    private ControllerLayout() {}
}
