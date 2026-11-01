package io.github.c_like_900.simpleresourcenetwork.monitor;

/** Page transitions shared by the screen and its regression checks. */
public final class MonitorNavigation {
    public enum Page {
        OVERVIEW,
        EDITOR,
        SOURCE,
        STYLE,
        ITEM,
        PREVIEW
    }

    private MonitorNavigation() {}

    public static Page resolve(Page requested, boolean hasDraft) {
        return switch (requested) {
            case EDITOR, SOURCE, STYLE, ITEM -> hasDraft ? requested : Page.OVERVIEW;
            case OVERVIEW, PREVIEW -> requested;
        };
    }

    public static Page back(Page current, boolean hasDraft) {
        return switch (current) {
            case SOURCE, STYLE, ITEM -> resolve(Page.EDITOR, hasDraft);
            case OVERVIEW, EDITOR, PREVIEW -> Page.OVERVIEW;
        };
    }
}
