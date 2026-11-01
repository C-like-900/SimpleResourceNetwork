package io.github.c_like_900.simpleresourcenetwork.menu;

/** Fixed management panel fits a 427x240 GUI-scaled window. No upgrade slots are exposed. */
public final class ControllerLayout {
    public static final int WIDTH=414, HEIGHT=238;
    public static final int NAV_X=8, NAV_Y=54, NAV_WIDTH=100, NAV_STEP=21, NAV_HEIGHT=19;
    public static final int DETAIL_X=116, DETAIL_Y=52, DETAIL_WIDTH=290;
    public static final int CONTENT_X=124, CONTENT_WIDTH=274;
    public static final int COST_Y=123, COST_STEP=20, COST_HEIGHT=18;
    public static final int BUTTON_Y=210, BUTTON_HEIGHT=18;
    public static int costY(int row) { return COST_Y+row*COST_STEP; }
    public static final int TRACK_Y=74, TRACK_STEP=47, TRACK_HEIGHT=43;
    public static int trackY(int row) {return TRACK_Y+row*TRACK_STEP;}
    private ControllerLayout() {}
}
