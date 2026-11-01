package io.github.c_like_900.simpleresourcenetwork.monitor;

import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.EDITOR;
import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.ITEM;
import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.OVERVIEW;
import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.PREVIEW;
import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.SOURCE;
import static io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page.STYLE;

public final class MonitorNavigationTest {
    private static int checks;

    public static void main(String[] args) {
        check(MonitorNavigation.back(PREVIEW, false) == OVERVIEW, "Esc from preview without an editor draft");
        check(MonitorNavigation.back(PREVIEW, true) == OVERVIEW, "Preview never opens the editor");
        for (var page : MonitorNavigation.Page.values()) {
            boolean requiresDraft = page != OVERVIEW && page != PREVIEW;
            check(
                    MonitorNavigation.resolve(page, false) == (requiresDraft ? OVERVIEW : page),
                    "Missing draft: " + page);
            check(MonitorNavigation.resolve(page, true) == page, "Existing draft: " + page);
            for (boolean draft : new boolean[] {false, true}) {
                var next = MonitorNavigation.back(page, draft);
                check(next == MonitorNavigation.resolve(next, draft), "Back cannot enter an invalid page: " + page);
                check(
                        MonitorNavigation.back(next, draft) == OVERVIEW,
                        "Back reaches overview in at most two steps: " + page);
            }
        }
        for (var selector : new MonitorNavigation.Page[] {SOURCE, STYLE, ITEM}) {
            check(MonitorNavigation.back(selector, true) == EDITOR, "Selector preserves draft on back");
            check(
                    MonitorNavigation.back(selector, false) == OVERVIEW,
                    "Server update invalidates selector draft safely");
        }
        System.out.println("MonitorNavigationTest: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
